package ar.utn.tup.goblinmaster.treasury;

import ar.utn.tup.goblinmaster.treasury.money.Coins;
import ar.utn.tup.goblinmaster.treasury.money.Denomination;
import ar.utn.tup.goblinmaster.users.User;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Una operación de la tesorería. Es inmutable: se da de alta y nunca se edita ni se borra
 * ({@link Immutable}, sin setters, y {@link WalletMovementRepository} no tiene métodos de
 * escritura salvo el alta). Un error se corrige con otro movimiento de tipo CORRECTION.
 */
@Entity
@Immutable
@Table(name = "wallet_movements")
@Getter
@Builder
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class WalletMovement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "campaign_id", nullable = false)
    private Long campaignId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private MovementType type;

    @Column(name = "source_wallet_id")
    private Long sourceWalletId;

    @Column(name = "target_wallet_id")
    private Long targetWalletId;

    @Column(name = "amount_cp", nullable = false)
    private long amountCp;

    @Column(name = "req_pt", nullable = false)
    private long reqPt;

    @Column(name = "req_po", nullable = false)
    private long reqPo;

    @Column(name = "req_pp", nullable = false)
    private long reqPp;

    @Column(name = "req_pc", nullable = false)
    private long reqPc;

    @Enumerated(EnumType.STRING)
    @Column(name = "exchange_to", length = 2)
    private Denomination exchangeTo;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "actor_user_id", nullable = false)
    private User actor;

    @Column(length = 255)
    private String description;

    /** Oculto para los jugadores: un robo que no notaron, o la corrección de un robo oculto. */
    @Column(nullable = false)
    private boolean concealed;

    /** Solo en un robo con tirada: la CD del ladrón y el resultado de Percepción del jugador. */
    @Column(name = "theft_dc")
    private Short theftDc;

    @Column(name = "theft_perception")
    private Short theftPerception;

    /** Solo en un robo: si el jugador se dio cuenta. */
    @Column(name = "theft_noticed")
    private Boolean theftNoticed;

    @Column(name = "corrects_movement_id")
    private Long correctsMovementId;

    @Column(name = "idempotency_key", nullable = false, length = 64)
    private String idempotencyKey;

    /** SHA-256 en hexadecimal: siempre 64 caracteres (CHAR(64) en la base). */
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "request_hash", nullable = false, length = 64)
    private String requestHash;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @OneToMany(mappedBy = "movement", cascade = CascadeType.PERSIST)
    @OrderBy("id ASC")
    @Builder.Default
    private List<WalletMovementEntry> entries = new ArrayList<>();

    /** Las monedas pedidas (en un cambio, las entregadas). */
    public Coins requested() {
        return new Coins(reqPt, reqPo, reqPp, reqPc);
    }

    /** En un cambio, la denominación entregada: la única con monedas en lo pedido. */
    public Denomination exchangeFrom() {
        if (type != MovementType.EXCHANGE) {
            return null;
        }
        Coins req = requested();
        for (Denomination d : Denomination.values()) {
            if (req.get(d) > 0) {
                return d;
            }
        }
        return null;
    }

    void addEntry(WalletMovementEntry entry) {
        entries.add(entry);
    }

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}
