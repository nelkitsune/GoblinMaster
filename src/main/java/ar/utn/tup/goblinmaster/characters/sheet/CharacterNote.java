package ar.utn.tup.goblinmaster.characters.sheet;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/** Nota sobre un personaje dentro de una campaña. Quién la lee depende de {@link NoteVisibility}. */
@Entity
@Table(name = "character_notes")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class CharacterNote {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "campaign_id", nullable = false)
    private Long campaignId;

    @Column(name = "character_id", nullable = false)
    private Long characterId;

    /** Null si el autor dio de baja su cuenta. */
    @Column(name = "author_user_id")
    private Long authorUserId;

    @Column(nullable = false, length = 150)
    private String title;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private NoteVisibility visibility;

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
