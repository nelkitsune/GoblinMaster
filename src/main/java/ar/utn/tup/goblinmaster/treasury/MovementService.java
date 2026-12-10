package ar.utn.tup.goblinmaster.treasury;

import ar.utn.tup.goblinmaster.common.exception.BadRequestException;
import ar.utn.tup.goblinmaster.common.exception.ConflictException;
import ar.utn.tup.goblinmaster.common.exception.ForbiddenException;
import ar.utn.tup.goblinmaster.common.exception.NotFoundException;
import ar.utn.tup.goblinmaster.common.i18n.Messages;
import ar.utn.tup.goblinmaster.treasury.TreasuryAccess.Ctx;
import ar.utn.tup.goblinmaster.treasury.dto.*;
import ar.utn.tup.goblinmaster.treasury.money.*;
import ar.utn.tup.goblinmaster.treasury.stream.TreasuryChanged;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.*;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Ingresos, retiros, transferencias, cambios, ajustes, robos y correcciones, y el historial.
 *
 * <p>Cada operación sigue el mismo orden, dentro de una transacción:
 * <ol>
 *   <li>Quién pide (sin leer monederos todavía).</li>
 *   <li>La clave de idempotencia y la cantidad, leída con {@link CoinAmountParser}.</li>
 *   <li>Bloqueo de los monederos ({@code SELECT … FOR UPDATE}) en orden de id. Es la primera
 *       lectura de esos monederos, así el saldo es el último confirmado.</li>
 *   <li>La clave: si ya existe con el mismo pedido, se devuelve el movimiento original.</li>
 *   <li>Permisos, cálculo con la lógica monetaria y alta del movimiento con sus asientos.</li>
 * </ol>
 * Si algo falla se revierte todo: nunca cambia un saldo sin su movimiento.
 *
 * <p>La transacción es READ COMMITTED: después del bloqueo, la búsqueda de la clave ve lo
 * último confirmado sin tomar locks de rango (que en REPEATABLE READ podían trabar dos
 * operaciones del mismo usuario sobre monederos distintos).
 */
@Service
public class MovementService {

    static final int DEFAULT_LIMIT = 20;
    static final int MAX_LIMIT = 50;
    private static final Pattern KEY = Pattern.compile("[A-Za-z0-9_-]{8,64}");

    private final TreasuryAccess access;
    private final WalletRepository wallets;
    private final WalletMovementRepository movements;
    private final TreasurySettingsRepository settings;
    private final WalletMovementRevealRepository reveals;
    private final TreasuryMapper mapper;
    private final ApplicationEventPublisher events;

    public MovementService(TreasuryAccess access, WalletRepository wallets, WalletMovementRepository movements,
                           TreasurySettingsRepository settings, WalletMovementRevealRepository reveals,
                           TreasuryMapper mapper, ApplicationEventPublisher events) {
        this.access = access;
        this.wallets = wallets;
        this.movements = movements;
        this.settings = settings;
        this.reveals = reveals;
        this.mapper = mapper;
        this.events = events;
    }

    /** {@code created}: false si la clave ya existía y se devolvió el movimiento original. */
    public record Result(MovementResponse movement, boolean created) {
    }

    /** El pedido ya validado y con la cantidad convertida a monedas. */
    private record Parsed(MovementType type, Long sourceId, Long targetId, Coins coins,
                          Denomination exchangeFrom, Denomination exchangeTo, Long exchangeAmount, String description,
                          PerceptionInput perception) {
        List<Long> walletIds() {
            List<Long> ids = new ArrayList<>(2);
            if (sourceId != null) ids.add(sourceId);
            if (targetId != null) ids.add(targetId);
            return ids;
        }
    }

    /** Resultado calculado, sin guardar: el saldo final de cada monedero afectado. */
    private record Plan(MovementType type, Wallet source, Wallet target, Coins requested, Coins received,
                        Denomination exchangeTo, Map<Wallet, Coins> after, Theft theft) {
        Plan(MovementType type, Wallet source, Wallet target, Coins requested, Coins received,
             Denomination exchangeTo, Map<Wallet, Coins> after) {
            this(type, source, target, requested, received, exchangeTo, after, null);
        }
    }

    /** Un robo: la tirada (si la hubo) y si el jugador se dio cuenta. */
    private record Theft(Integer dc, Integer perception, boolean noticed) {
    }

    // ================================================================ operaciones

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Result execute(Long campaignId, MovementRequest req, String idempotencyKey, Authentication auth) {
        Ctx ctx = access.resolve(campaignId, auth);
        String key = requireKey(idempotencyKey);
        Parsed p = parse(req);
        // La tirada se agrega al final solo si la hay: los hashes de los demás pedidos no cambian.
        String hash = hash(p.type() + "|" + p.sourceId() + "|" + p.targetId() + "|" + p.coins() + "|"
                + p.exchangeFrom() + "|" + p.exchangeTo() + "|" + p.exchangeAmount() + "|" + p.description()
                + (p.perception() == null ? "" : "|" + p.perception().dc() + "/" + p.perception().result()));

        Map<Long, Wallet> locked = load(ctx, p.walletIds(), true);
        Optional<WalletMovement> prior = movements.findByActorIdAndIdempotencyKey(ctx.me().getId(), key);
        if (prior.isPresent()) {
            return replay(ctx, prior.get(), hash);
        }
        Plan plan = plan(ctx, p, locked);
        boolean concealed = plan.theft() != null && !plan.theft().noticed();
        WalletMovement m = persist(ctx, plan, p.description(), null, key, hash, concealed);
        return new Result(toDto(ctx, m), true);
    }

    /** Mismo cálculo y mismos permisos que {@link #execute}, sin bloquear ni guardar. */
    @Transactional(readOnly = true)
    public PreviewResponse preview(Long campaignId, MovementRequest req, Authentication auth) {
        Ctx ctx = access.resolve(campaignId, auth);
        Parsed p = parse(req);
        Plan plan = plan(ctx, p, load(ctx, p.walletIds(), false));
        List<PreviewResponse.PreviewWallet> shown = new ArrayList<>();
        plan.after().forEach((w, after) -> {
            if (access.canSeeBalance(ctx, w)) {
                shown.add(new PreviewResponse.PreviewWallet(w.getId(), access.label(ctx, w),
                        CoinsResponse.of(w.balance()), CoinsResponse.of(after),
                        CoinsResponse.of(CoinDelta.between(w.balance(), after))));
            }
        });
        return new PreviewResponse(plan.type(), CoinsResponse.of(plan.requested()), CoinsResponse.of(plan.received()),
                plan.exchangeTo(), shown, plan.theft() == null ? null : plan.theft().noticed());
    }

    /**
     * Deshace por valor un movimiento: quien recibió paga las monedas pedidas en el original (con
     * vuelto) y quien pagó las recupera. Solo el director; una sola vez por movimiento. Los
     * cambios de monedas no se corrigen: se hace el cambio inverso. La corrección de un robo
     * oculto nace oculta: el jugador no ve volver un dinero que nunca vio salir.
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Result correct(Long campaignId, Long movementId, CorrectionRequest req, String idempotencyKey,
                          Authentication auth) {
        Ctx ctx = access.resolve(campaignId, auth);
        access.requireDm(ctx);
        String key = requireKey(idempotencyKey);
        String description = blankToNull(req == null ? null : req.description());
        String hash = hash("CORRECTION|" + movementId + "|" + description);

        WalletMovement original = movements.findInCampaign(movementId, campaignId)
                .orElseThrow(() -> new NotFoundException(Messages.t("error.treasury.movementNotFound")));
        if (original.getType() == MovementType.EXCHANGE || original.getType() == MovementType.CORRECTION) {
            throw new ConflictException(Messages.t("error.treasury.notCorrectable"));
        }
        // Quien recibió el dinero lo devuelve (origen) y quien lo dio lo recupera (destino).
        Long sourceId = original.getTargetWalletId();
        Long targetId = original.getSourceWalletId();
        List<Long> ids = new ArrayList<>(2);
        if (sourceId != null) ids.add(sourceId);
        if (targetId != null) ids.add(targetId);

        Map<Long, Wallet> locked = load(ctx, ids, true);
        Optional<WalletMovement> prior = movements.findByActorIdAndIdempotencyKey(ctx.me().getId(), key);
        if (prior.isPresent()) {
            return replay(ctx, prior.get(), hash);
        }
        if (movements.existsByCorrectsMovementId(movementId)) {
            throw new ConflictException(Messages.t("error.treasury.alreadyCorrected"));
        }
        access.requireActive(ctx);
        requireNotFrozen(locked.values());

        Wallet source = sourceId == null ? null : locked.get(sourceId);
        Wallet target = targetId == null ? null : locked.get(targetId);
        Coins requested = original.requested();
        Map<Wallet, Coins> after = new LinkedHashMap<>();
        try {
            if (source != null) after.put(source, PaymentCalculator.pay(source.balance(), requested).balance());
            if (target != null) after.put(target, credit(target, requested));
        } catch (MoneyException e) {
            throw TreasuryErrors.translate(e);
        }
        Plan plan = new Plan(MovementType.CORRECTION, source, target, requested, null, null, after);
        boolean concealed = original.isConcealed() && !reveals.existsByMovementId(original.getId());
        WalletMovement m = persist(ctx, plan, description, movementId, key, hash, concealed);
        return new Result(toDto(ctx, m), true);
    }

    /**
     * Revela a los jugadores un robo oculto y, si la tiene, su corrección. No edita los
     * movimientos: agrega una fila en {@code wallet_movement_reveals}. Revelar otra vez no cambia
     * nada. Solo el director, con la campaña activa.
     */
    @Transactional
    public MovementResponse reveal(Long campaignId, Long movementId, Authentication auth) {
        Ctx ctx = access.resolve(campaignId, auth);
        access.requireDm(ctx);
        WalletMovement m = movements.findInCampaign(movementId, campaignId)
                .orElseThrow(() -> new NotFoundException(Messages.t("error.treasury.movementNotFound")));
        if (!m.isConcealed()) {
            throw new ConflictException(Messages.t("error.treasury.notConcealed"));
        }
        access.requireActive(ctx);
        Long theftId = m.getType() == MovementType.CORRECTION ? m.getCorrectsMovementId() : m.getId();
        boolean changed = revealOnce(ctx, theftId);
        Long correctionId = correctedBy(List.of(theftId)).get(theftId);
        if (correctionId != null) {
            changed |= movements.findInCampaign(correctionId, campaignId)
                    .filter(WalletMovement::isConcealed)
                    .map(c -> revealOnce(ctx, c.getId()))
                    .orElse(false);
        }
        if (changed) {
            movements.findInCampaign(theftId, campaignId).ifPresent(theft ->
                    events.publishEvent(TreasuryChanged.reveal(campaignId, walletIdsOf(theft), theftId)));
        }
        return toDto(ctx, m);
    }

    /** true si lo reveló ahora (false si ya estaba revelado). */
    private boolean revealOnce(Ctx ctx, Long movementId) {
        if (reveals.existsByMovementId(movementId)) {
            return false;
        }
        reveals.save(WalletMovementReveal.of(movementId, ctx.me().getId()));
        return true;
    }

    private static Set<Long> walletIdsOf(WalletMovement m) {
        Set<Long> ids = new HashSet<>();
        if (m.getSourceWalletId() != null) ids.add(m.getSourceWalletId());
        if (m.getTargetWalletId() != null) ids.add(m.getTargetWalletId());
        return ids;
    }

    // ================================================================ historial

    @Transactional(readOnly = true)
    public List<MovementResponse> history(Long campaignId, Long walletId, Long characterId, MovementType type,
                                          Instant from, Instant to, Long before, Integer limit, Authentication auth) {
        Ctx ctx = access.resolve(campaignId, auth);
        int size = limit == null ? DEFAULT_LIMIT : limit;
        if (size < 1 || size > MAX_LIMIT) {
            throw new BadRequestException(Messages.t("error.treasury.invalidLimit", MAX_LIMIT));
        }
        if (from != null && to != null && !from.isBefore(to)) {
            throw new BadRequestException(Messages.t("error.treasury.invalidDateRange"));
        }
        Map<Long, Wallet> all = wallets.findByCampaign(campaignId).stream()
                .collect(Collectors.toMap(Wallet::getId, Function.identity()));

        Long filterWallet = null;
        if (walletId != null) {
            filterWallet = requireHistory(ctx, all.get(walletId)).getId();
        }
        if (characterId != null) {
            Wallet w = all.values().stream()
                    .filter(x -> x.getKind() == WalletKind.CHARACTER && TreasuryAccess.characterOf(x).getId().equals(characterId))
                    .findFirst().orElse(null);
            Long id = requireHistory(ctx, w).getId();
            if (filterWallet != null && !filterWallet.equals(id)) {
                return List.of();
            }
            filterWallet = id;
        }

        List<Long> visible = ctx.dm() ? List.of(-1L) : all.values().stream()
                .filter(w -> access.canSeeHistory(ctx, w)).map(Wallet::getId).toList();
        if (visible.isEmpty()) {
            return List.of();
        }
        List<Long> ids = movements.findPage(campaignId, ctx.dm(), visible, filterWallet, type, from, to, before,
                PageRequest.of(0, size));
        if (ids.isEmpty()) {
            return List.of();
        }
        Map<Long, Long> correctedBy = correctedBy(ids);
        Map<Long, Instant> revealed = revealedAt(ids);
        return movements.findWithEntries(ids).stream()
                .sorted(Comparator.comparing(WalletMovement::getId).reversed())
                .map(m -> mapper.movement(ctx, m, all, correctedBy.get(m.getId()), revealed.get(m.getId())))
                .toList();
    }

    private Wallet requireHistory(Ctx ctx, Wallet w) {
        if (w == null || !access.canSeeHistory(ctx, w)) {
            throw new NotFoundException(Messages.t("error.treasury.walletNotFound"));
        }
        return w;
    }

    // ================================================================ pasos

    private static String requireKey(String key) {
        if (key == null || !KEY.matcher(key).matches()) {
            throw new BadRequestException(Messages.t("error.treasury.idempotencyKeyRequired"));
        }
        return key;
    }

    /** Valida qué monederos lleva cada tipo y convierte la cantidad a monedas. */
    private static Parsed parse(MovementRequest req) {
        MovementType type = req.type();
        Long src = req.sourceWalletId();
        Long tgt = req.targetWalletId();
        boolean shapeOk = switch (type) {
            case DEPOSIT -> src == null && tgt != null;
            case WITHDRAWAL, EXCHANGE -> src != null && tgt == null;
            case TRANSFER -> src != null && tgt != null && !src.equals(tgt);
            case ADJUSTMENT -> (src == null) != (tgt == null);
            case THEFT -> src != null && (tgt == null || !src.equals(tgt));
            case CORRECTION -> throw new BadRequestException(Messages.t("error.treasury.invalidType"));
        };
        if (!shapeOk) {
            throw new BadRequestException(Messages.t("error.treasury.invalidWallets"));
        }
        if (req.perception() != null && type != MovementType.THEFT) {
            throw new BadRequestException(Messages.t("error.treasury.perceptionOnlyTheft"));
        }
        try {
            if (type == MovementType.EXCHANGE) {
                if (req.exchangeFrom() == null || req.exchangeTo() == null) {
                    throw new BadRequestException(Messages.t("error.treasury.exchangeRequired"));
                }
                Long amount = req.exchangeAmount() == null || req.exchangeAmount().isBlank()
                        ? null : Long.valueOf(req.exchangeAmount());
                return new Parsed(type, src, null, null, req.exchangeFrom(), req.exchangeTo(), amount,
                        blankToNull(req.description()), null);
            }
            Coins coins = CoinAmountParser.parse(req.coins() == null ? null : req.coins().toMap());
            return new Parsed(type, src, tgt, coins, null, null, null, blankToNull(req.description()), req.perception());
        } catch (MoneyException e) {
            throw TreasuryErrors.translate(e);
        }
    }

    /**
     * Carga los monederos (bloqueados si {@code lock}). Uno que no es de la campaña, o que quien
     * pide no puede ver, responde 404 igual que uno inexistente.
     */
    private Map<Long, Wallet> load(Ctx ctx, List<Long> ids, boolean lock) {
        List<Wallet> found = lock ? wallets.lockAll(ids) : wallets.findAllById(ids);
        Map<Long, Wallet> byId = found.stream().collect(Collectors.toMap(Wallet::getId, Function.identity()));
        for (Long id : ids) {
            Wallet w = byId.get(id);
            if (w == null || !w.getCampaignId().equals(ctx.campaignId()) || !access.isListed(ctx, w)) {
                throw new NotFoundException(Messages.t("error.treasury.walletNotFound"));
            }
        }
        return byId;
    }

    private static void requireNotFrozen(Collection<Wallet> ws) {
        for (Wallet w : ws) {
            if (TreasuryAccess.frozen(w)) {
                throw new ConflictException(Messages.t("error.treasury.frozenWallet"));
            }
        }
    }

    private Result replay(Ctx ctx, WalletMovement prior, String hash) {
        if (!prior.getCampaignId().equals(ctx.campaignId()) || !prior.getRequestHash().equals(hash)) {
            throw new ConflictException(Messages.t("error.treasury.idempotencyConflict"));
        }
        return new Result(toDto(ctx, prior), false);
    }

    /** Permisos del jugador (el director puede todo) y cálculo del saldo final de cada monedero. */
    private Plan plan(Ctx ctx, Parsed p, Map<Long, Wallet> ws) {
        access.requireActive(ctx);
        requireNotFrozen(ws.values());
        Wallet source = p.sourceId() == null ? null : ws.get(p.sourceId());
        Wallet target = p.targetId() == null ? null : ws.get(p.targetId());
        if (!ctx.dm()) {
            authorizePlayer(ctx, p.type(), source, target);
        }
        Map<Wallet, Coins> after = new LinkedHashMap<>();
        try {
            switch (p.type()) {
                case DEPOSIT -> after.put(target, credit(target, p.coins()));
                case WITHDRAWAL -> after.put(source, PaymentCalculator.pay(source.balance(), p.coins()).balance());
                case TRANSFER -> {
                    after.put(source, PaymentCalculator.pay(source.balance(), p.coins()).balance());
                    after.put(target, credit(target, p.coins()));
                }
                case ADJUSTMENT -> {
                    if (target != null) after.put(target, credit(target, p.coins()));
                    else after.put(source, PaymentCalculator.pay(source.balance(), p.coins()).balance());
                }
                case EXCHANGE -> {
                    CoinExchange.Exchange ex = CoinExchange.exchange(source.balance(), p.exchangeFrom(), p.exchangeTo(),
                            p.exchangeAmount());
                    after.put(source, ex.balance());
                    return new Plan(p.type(), source, null, ex.given(), ex.received(), p.exchangeTo(), after);
                }
                case THEFT -> {
                    // Como una transferencia, o un retiro si el dinero desaparece.
                    after.put(source, PaymentCalculator.pay(source.balance(), p.coins()).balance());
                    if (target != null) after.put(target, credit(target, p.coins()));
                    PerceptionInput roll = p.perception();
                    Theft theft = roll == null ? new Theft(null, null, false)
                            : new Theft(roll.dc(), roll.result(), roll.noticed());
                    return new Plan(p.type(), source, target, p.coins(), null, null, after, theft);
                }
                case CORRECTION -> throw new BadRequestException(Messages.t("error.treasury.invalidType"));
            }
        } catch (MoneyException e) {
            throw TreasuryErrors.translate(e);
        }
        return new Plan(p.type(), source, target, p.coins(), null, null, after);
    }

    private void authorizePlayer(Ctx ctx, MovementType type, Wallet source, Wallet target) {
        switch (type) {
            case DEPOSIT -> requireMine(ctx, target);
            case WITHDRAWAL, EXCHANGE -> requireMine(ctx, source);
            case ADJUSTMENT, CORRECTION, THEFT -> throw new ForbiddenException(Messages.t("error.treasury.dmOnly"));
            case TRANSFER -> {
                boolean fromMine = access.mine(ctx, source);
                boolean toMine = access.mine(ctx, target);
                boolean ok;
                if (fromMine && target.getKind() == WalletKind.CHARACTER) {
                    if (!toMine && !playersCanTransfer(ctx.campaignId())) {
                        throw new ForbiddenException(Messages.t("error.treasury.transfersDisabled"));
                    }
                    ok = true;
                } else if (fromMine) {
                    ok = target.isPlayersCanDeposit();
                } else {
                    ok = toMine && source.getKind() == WalletKind.ENTITY && source.isPlayersCanWithdraw();
                }
                if (!ok) {
                    throw new ForbiddenException(Messages.t("error.treasury.notAllowed"));
                }
            }
        }
    }

    private void requireMine(Ctx ctx, Wallet w) {
        if (!access.mine(ctx, w)) {
            throw new ForbiddenException(Messages.t("error.treasury.notAllowed"));
        }
    }

    private boolean playersCanTransfer(Long campaignId) {
        return settings.findById(campaignId).map(TreasurySettings::isPlayersCanTransfer).orElse(false);
    }

    private static Coins credit(Wallet w, Coins coins) {
        return w.balance().plus(coins).requireWithinWalletLimit();
    }

    /** Alta del movimiento y sus asientos, y actualización de los saldos. */
    private WalletMovement persist(Ctx ctx, Plan plan, String description, Long correctsId, String key, String hash,
                                   boolean concealed) {
        Coins req = plan.requested();
        Theft theft = plan.theft();
        WalletMovement m = WalletMovement.builder()
                .campaignId(ctx.campaignId())
                .type(plan.type())
                .sourceWalletId(plan.source() == null ? null : plan.source().getId())
                .targetWalletId(plan.target() == null ? null : plan.target().getId())
                .amountCp(req.toCopper())
                .reqPt(req.pt()).reqPo(req.po()).reqPp(req.pp()).reqPc(req.pc())
                .exchangeTo(plan.exchangeTo())
                .actor(ctx.me())
                .description(description)
                .concealed(concealed)
                .theftDc(theft == null || theft.dc() == null ? null : theft.dc().shortValue())
                .theftPerception(theft == null || theft.perception() == null ? null : theft.perception().shortValue())
                .theftNoticed(theft == null ? null : theft.noticed())
                .correctsMovementId(correctsId)
                .idempotencyKey(key)
                .requestHash(hash)
                .build();
        plan.after().forEach((w, after) -> {
            m.addEntry(WalletMovementEntry.of(m, w.getId(), CoinDelta.between(w.balance(), after), after));
            w.applyBalance(after);
        });
        WalletMovement saved = movements.save(m);
        // Se reparte por SSE después del commit (TreasuryStreamService), filtrado por suscriptor.
        Set<Long> touched = plan.after().keySet().stream().map(Wallet::getId).collect(Collectors.toSet());
        events.publishEvent(TreasuryChanged.movement(ctx.campaignId(), touched, saved.getId(), concealed));
        return saved;
    }

    private MovementResponse toDto(Ctx ctx, WalletMovement m) {
        Map<Long, Wallet> all = wallets.findByCampaign(ctx.campaignId()).stream()
                .collect(Collectors.toMap(Wallet::getId, Function.identity()));
        return mapper.movement(ctx, m, all, correctedBy(List.of(m.getId())).get(m.getId()),
                revealedAt(List.of(m.getId())).get(m.getId()));
    }

    private Map<Long, Instant> revealedAt(Collection<Long> ids) {
        Map<Long, Instant> out = new HashMap<>();
        for (WalletMovementReveal r : reveals.findByMovementIdIn(ids)) {
            out.put(r.getMovementId(), r.getRevealedAt());
        }
        return out;
    }

    private Map<Long, Long> correctedBy(Collection<Long> ids) {
        Map<Long, Long> out = new HashMap<>();
        for (Object[] row : movements.findCorrections(ids)) {
            out.put((Long) row[0], (Long) row[1]);
        }
        return out;
    }

    private static String hash(String canonical) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }
}
