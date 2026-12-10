package ar.utn.tup.goblinmaster.campaigns.encounter;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Último combate guardado de una campaña (como máximo uno por campaña). Lo escribe solo el director.
 * {@code version} sirve de control de concurrencia: cada guardado la incrementa y el cliente manda
 * la que conoce, así un dispositivo con datos viejos no pisa los cambios de otro.
 */
@Entity
@Table(name = "campaign_encounters")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class CampaignEncounter {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "campaign_id", nullable = false, unique = true)
    private Long campaignId;

    @Column(name = "round_number", nullable = false)
    private Integer roundNumber;

    @Column(nullable = false)
    private Long version;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "updated_by_user_id")
    private Long updatedByUserId;

    @OneToMany(mappedBy = "encounter", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("position ASC")
    @Builder.Default
    private List<EncounterCombatant> combatants = new ArrayList<>();

    @PrePersist
    @PreUpdate
    void touch() {
        updatedAt = Instant.now();
    }
}
