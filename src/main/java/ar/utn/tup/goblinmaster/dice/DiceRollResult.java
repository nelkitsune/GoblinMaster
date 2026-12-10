package ar.utn.tup.goblinmaster.dice;

import jakarta.persistence.*;
import lombok.*;

/** Resultado de un objetivo dentro de una tirada (uno solo en las individuales). */
@Entity
@Table(name = "dice_roll_results")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class DiceRollResult {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "roll_id", nullable = false)
    private DiceRoll roll;

    @Column(nullable = false)
    private int position;

    @Column(name = "character_id")
    private Long characterId;

    /** Copia del nombre al momento de tirar. */
    @Column(name = "target_name", length = 100)
    private String targetName;

    /** La expresión completa que se tiró (base + atributo + modificadores). */
    @Column(nullable = false, length = 400)
    private String formula;

    @Column(nullable = false)
    private int total;

    /** Desglose en JSON (lista de {@link ar.utn.tup.goblinmaster.dice.engine.DiceRoller.Part}). */
    @Column(nullable = false, columnDefinition = "TEXT")
    private String breakdown;

    @Column(name = "attribute_missing", nullable = false)
    private boolean attributeMissing;
}
