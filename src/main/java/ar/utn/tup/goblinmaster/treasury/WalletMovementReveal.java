package ar.utn.tup.goblinmaster.treasury;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;

import java.time.Instant;

/**
 * Un movimiento oculto que el director reveló a los jugadores. Revelar no edita el movimiento
 * (que es inmutable): agrega esta fila, que tampoco se edita ni se borra.
 */
@Entity
@Immutable
@Table(name = "wallet_movement_reveals")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class WalletMovementReveal {

    @Id
    @Column(name = "movement_id")
    private Long movementId;

    @Column(name = "revealed_by_user_id", nullable = false)
    private Long revealedByUserId;

    @Column(name = "revealed_at", nullable = false)
    private Instant revealedAt;

    static WalletMovementReveal of(Long movementId, Long userId) {
        WalletMovementReveal r = new WalletMovementReveal();
        r.movementId = movementId;
        r.revealedByUserId = userId;
        r.revealedAt = Instant.now();
        return r;
    }
}
