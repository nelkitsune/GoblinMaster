package ar.utn.tup.goblinmaster.treasury;

import ar.utn.tup.goblinmaster.treasury.money.CoinDelta;
import ar.utn.tup.goblinmaster.treasury.money.Coins;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;

/** Asiento de un movimiento en un monedero: la variación de cada denominación y el saldo resultante. */
@Entity
@Immutable
@Table(name = "wallet_movement_entries")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class WalletMovementEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "movement_id", nullable = false)
    private WalletMovement movement;

    @Column(name = "wallet_id", nullable = false)
    private Long walletId;

    @Column(name = "d_pt", nullable = false)
    private long dPt;

    @Column(name = "d_po", nullable = false)
    private long dPo;

    @Column(name = "d_pp", nullable = false)
    private long dPp;

    @Column(name = "d_pc", nullable = false)
    private long dPc;

    @Column(name = "delta_cp", nullable = false)
    private long deltaCp;

    @Column(name = "bal_pt", nullable = false)
    private long balPt;

    @Column(name = "bal_po", nullable = false)
    private long balPo;

    @Column(name = "bal_pp", nullable = false)
    private long balPp;

    @Column(name = "bal_pc", nullable = false)
    private long balPc;

    static WalletMovementEntry of(WalletMovement movement, Long walletId, CoinDelta delta, Coins balance) {
        WalletMovementEntry e = new WalletMovementEntry();
        e.movement = movement;
        e.walletId = walletId;
        e.dPt = delta.pt();
        e.dPo = delta.po();
        e.dPp = delta.pp();
        e.dPc = delta.pc();
        e.deltaCp = delta.toCopper();
        e.balPt = balance.pt();
        e.balPo = balance.po();
        e.balPp = balance.pp();
        e.balPc = balance.pc();
        return e;
    }

    public CoinDelta delta() {
        return new CoinDelta(dPt, dPo, dPp, dPc);
    }

    public Coins balanceAfter() {
        return new Coins(balPt, balPo, balPp, balPc);
    }
}
