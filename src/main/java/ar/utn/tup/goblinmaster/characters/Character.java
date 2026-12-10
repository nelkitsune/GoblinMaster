package ar.utn.tup.goblinmaster.characters;

import ar.utn.tup.goblinmaster.users.User;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/**
 * Personaje jugador (PJ) o no jugador (PNJ). Puede estar en varias campañas (campaign_characters):
 * un jugador puede tener varios PJ y jugar en varias campañas.
 * user: jugador al que pertenece (null en PNJ).
 * createdBy: quien lo creó (normalmente el dueño de la campaña); define los permisos de edición.
 */
@Entity
@Table(name = "characters")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class Character {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by_user_id")
    private User createdBy;

    @Column(name = "name", nullable = false, length = 120)
    private String name;

    @Column(name = "max_hp", nullable = false)
    private Integer maxHp;

    @Column(name = "base_initiative", nullable = false)
    private Integer baseInitiative;

    @Column(name = "is_npc", nullable = false)
    private Boolean isNpc;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    // ---- Ficha (V55): opcional y común a todas las campañas del personaje ----

    @Column(name = "image_url", length = 500)
    private String imageUrl;

    @Column(name = "image_public_id", length = 255)
    private String imagePublicId;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Column(name = "race", length = 80)
    private String race;

    @Column(name = "character_class", length = 80)
    private String characterClass;

    @Column(name = "level")
    private Integer level;

    @Column(name = "affiliation", length = 120)
    private String affiliation;

    @Column(name = "location", length = 120)
    private String location;

    @Column(name = "extra_info", columnDefinition = "TEXT")
    private String extraInfo;

    @Column(name = "updated_at")
    private Instant updatedAt;

    @PrePersist
    @PreUpdate
    void touch() {
        updatedAt = Instant.now();
    }
}
