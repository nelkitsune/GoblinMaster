package ar.utn.tup.goblinmaster.treasury;

import ar.utn.tup.goblinmaster.campaigns.CampaignCharacter;
import ar.utn.tup.goblinmaster.treasury.money.Coins;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/**
 * Un monedero de la tesorería de una campaña (V58). El saldo son monedas físicas por
 * denominación. Solo {@link MovementService} lo cambia, siempre con un movimiento registrado:
 * por eso no hay setters de las monedas, solo {@link #applyBalance(Coins)}.
 */
@Entity
@Table(name = "wallets")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Wallet {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "campaign_id", nullable = false, updatable = false)
    private Long campaignId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 9, updatable = false)
    private WalletKind kind;

    /** Solo en los monederos de personaje. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "campaign_character_id", updatable = false)
    private CampaignCharacter campaignCharacter;

    @Setter
    @Column(length = 100)
    private String name;

    @Setter
    @Column(length = 500)
    private String description;

    @Column(nullable = false)
    private long pt;

    @Column(nullable = false)
    private long po;

    @Column(nullable = false)
    private long pp;

    @Column(nullable = false)
    private long pc;

    @Setter
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 7)
    private WalletVisibility visibility = WalletVisibility.PRIVATE;

    @Setter
    @Column(name = "players_can_deposit", nullable = false)
    private boolean playersCanDeposit;

    @Setter
    @Column(name = "players_can_withdraw", nullable = false)
    private boolean playersCanWithdraw;

    @Setter
    @Column(nullable = false)
    private boolean active = true;

    @Column(nullable = false)
    private long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /** Fondo con nombre propio (los monederos de personaje los crea la base, ver WalletRepository). */
    public static Wallet entity(Long campaignId, String name, String description, WalletVisibility visibility,
                                boolean playersCanDeposit, boolean playersCanWithdraw) {
        Wallet w = new Wallet();
        w.campaignId = campaignId;
        w.kind = WalletKind.ENTITY;
        w.name = name;
        w.description = description;
        w.visibility = visibility;
        w.playersCanDeposit = playersCanDeposit;
        w.playersCanWithdraw = playersCanWithdraw;
        return w;
    }

    public Coins balance() {
        return new Coins(pt, po, pp, pc);
    }

    /** Reemplaza el saldo y sube la versión. Solo lo llama MovementService al registrar un movimiento. */
    void applyBalance(Coins after) {
        after.requireWithinWalletLimit();
        this.pt = after.pt();
        this.po = after.po();
        this.pp = after.pp();
        this.pc = after.pc();
        this.version++;
    }

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
        updatedAt = createdAt;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }
}
