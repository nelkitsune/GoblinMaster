package ar.utn.tup.goblinmaster.dice;

import ar.utn.tup.goblinmaster.users.User;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** Una tirada: individual o grupal. Cada objetivo tiene su {@link DiceRollResult}. */
@Entity
@Table(name = "dice_rolls")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class DiceRoll {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Null: tirada general (PERSONAL). */
    @Column(name = "campaign_id")
    private Long campaignId;

    /** Null si el autor dio de baja su cuenta (las de campaña se conservan). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by_user_id")
    private User createdBy;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 6)
    private RollKind kind;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 8)
    private RollVisibility visibility;

    @Column(length = 120)
    private String label;

    @Column(name = "base_formula", nullable = false, length = 100)
    private String baseFormula;

    @Column(name = "attribute_name", length = 60)
    private String attributeName;

    @Column(name = "encounter_round")
    private Integer encounterRound;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @OneToMany(mappedBy = "roll", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("position ASC")
    @Builder.Default
    private List<DiceRollResult> results = new ArrayList<>();

    @PrePersist
    void onCreate() {
        if (createdAt == null) createdAt = Instant.now();
    }

    public void addResult(DiceRollResult r) {
        r.setRoll(this);
        r.setPosition(results.size());
        results.add(r);
    }
}
