package ar.utn.tup.goblinmaster.treasury.stream;

import ar.utn.tup.goblinmaster.treasury.TreasuryAccess;
import ar.utn.tup.goblinmaster.treasury.TreasuryAccess.Ctx;
import ar.utn.tup.goblinmaster.treasury.Wallet;
import ar.utn.tup.goblinmaster.treasury.WalletRepository;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

/**
 * Decide qué parte de un evento puede recibir cada suscriptor, con las mismas reglas que el resumen
 * y el historial ({@link TreasuryAccess}). Vuelve a resolver la membresía en cada evento: si el
 * usuario ya no está en la campaña, lanza la excepción de acceso y el stream se cierra.
 */
@Component
public class TreasuryEventFilter {

    private final TreasuryAccess access;
    private final WalletRepository wallets;

    public TreasuryEventFilter(TreasuryAccess access, WalletRepository wallets) {
        this.access = access;
        this.wallets = wallets;
    }

    /** Vacío: este suscriptor no se entera del evento. */
    @Transactional(readOnly = true)
    public Optional<TreasuryEventPayload> payloadFor(Authentication auth, TreasuryChanged event) {
        Ctx ctx = access.resolve(event.campaignId(), auth);
        List<Wallet> touched = wallets.findAllById(event.walletIds()).stream()
                .filter(w -> w.getCampaignId().equals(event.campaignId()))
                .toList();
        return switch (event.kind()) {
            case SETTINGS -> Optional.of(new TreasuryEventPayload(List.of(), null));
            // Siempre llega (con los ids que puede ver, quizá ninguno): un fondo que pasa a privado
            // tiene que desaparecer de la pantalla de los jugadores.
            case WALLET -> Optional.of(new TreasuryEventPayload(ids(touched.stream()
                    .filter(w -> access.isListed(ctx, w)).toList()), null));
            case MOVEMENT, REVEAL -> {
                List<Wallet> visible = touched.stream().filter(w -> access.canSeeBalance(ctx, w)).toList();
                if (visible.isEmpty()) {
                    yield Optional.empty(); // un movimiento entre monederos que no ve: ni se entera
                }
                boolean seesMovement = ctx.dm()
                        || !event.concealed() && touched.stream().anyMatch(w -> access.canSeeHistory(ctx, w));
                yield Optional.of(new TreasuryEventPayload(ids(visible), seesMovement ? event.movementId() : null));
            }
        };
    }

    private static List<Long> ids(List<Wallet> ws) {
        return ws.stream().map(Wallet::getId).sorted().toList();
    }
}
