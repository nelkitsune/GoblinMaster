package ar.utn.tup.goblinmaster.rules;

import ar.utn.tup.goblinmaster.users.User;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.BatchSize;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

/**
 * Regla. Los textos (nombre, descripción, libro y páginas) están en {@link #translations},
 * una entrada por idioma: "es", "en".
 */
@Entity
@Table(name = "rules")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class Rule {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Identificador en la fuente de importación (la página del journal de Foundry VTT). */
    @Column(name = "external_id", length = 64, unique = true)
    private String externalId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "owner_user_id")
    private User owner; // null => oficial, no null => personalizada

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at")
    private Instant updatedAt;

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "rule_translations", joinColumns = @JoinColumn(name = "rule_id"))
    @MapKeyColumn(name = "locale", columnDefinition = "CHAR(2)")
    @BatchSize(size = 200)
    @Builder.Default
    private Map<String, RuleText> translations = new HashMap<>();

    @PrePersist
    void prePersist() { this.createdAt = Instant.now(); }

    @PreUpdate
    void preUpdate() { this.updatedAt = Instant.now(); }
}
