package ar.utn.tup.goblinmaster.campaigns.encounter;

import jakarta.persistence.*;
import lombok.*;

/** Fila del combate guardado. {@code characterId} apunta al personaje de la campaña, si viene de uno. */
@Entity
@Table(name = "campaign_encounter_combatants")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class EncounterCombatant {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "encounter_id")
    private CampaignEncounter encounter;

    @Column(nullable = false)
    private Integer position;

    @Column(name = "character_id")
    private Long characterId;

    @Column(nullable = false, length = 120)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private CombatantKind kind;

    @Column(nullable = false)
    private Integer hp;

    @Column(name = "hp_max")
    private Integer hpMax;

    @Column(name = "initiative_mod", nullable = false)
    private Integer initiativeMod;

    @Column(name = "initiative_roll")
    private Integer initiativeRoll;

    @Column(name = "current_turn", nullable = false)
    private boolean currentTurn;

    @Column(nullable = false)
    private boolean defeated;
}
