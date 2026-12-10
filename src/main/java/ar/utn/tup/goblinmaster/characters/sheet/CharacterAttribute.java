package ar.utn.tup.goblinmaster.characters.sheet;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/**
 * Atributo personalizado. Sin campaña es del personaje y se ve en todas sus campañas; con campaña
 * es de esa campaña y, si es {@code dmOnly}, solo lo ve su director.
 */
@Entity
@Table(name = "character_attributes")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class CharacterAttribute {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "character_id", nullable = false)
    private Long characterId;

    @Column(name = "campaign_id")
    private Long campaignId;

    @Column(nullable = false, length = 60)
    private String name;

    @Column(nullable = false, length = 500)
    private String value;

    @Enumerated(EnumType.STRING)
    @Column(name = "value_type", nullable = false, length = 10)
    private AttributeValueType valueType;

    @Column(name = "display_order", nullable = false)
    private int displayOrder;

    @Column(name = "dm_only", nullable = false)
    private boolean dmOnly;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void onCreate() {
        createdAt = updatedAt = Instant.now();
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }
}
