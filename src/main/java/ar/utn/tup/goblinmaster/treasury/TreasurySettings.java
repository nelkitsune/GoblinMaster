package ar.utn.tup.goblinmaster.treasury;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** Configuración de la tesorería de una campaña. Sin fila, valen los valores por defecto. */
@Entity
@Table(name = "treasury_settings")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TreasurySettings {

    @Id
    @Column(name = "campaign_id")
    private Long campaignId;

    /** Si los jugadores pueden transferir de su personaje a otro personaje. */
    @Setter
    @Column(name = "players_can_transfer", nullable = false)
    private boolean playersCanTransfer;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public TreasurySettings(Long campaignId) {
        this.campaignId = campaignId;
    }

    @PrePersist
    @PreUpdate
    void touch() {
        updatedAt = Instant.now();
    }
}
