package ar.utn.tup.goblinmaster.users;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import lombok.*;

@Entity
@Table(name = "users")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class User {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(unique = true, nullable = false)
    private String username;

    @Column(unique = true, nullable = false)
    private String email;

    @Column(nullable = false)
    private String password;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role;

    @Column(name = "user_code", length = 50, unique = true, nullable = false, updatable = false)
    @NotNull
    private String userCode;

    @Column(name = "active", nullable = false)
    @Builder.Default
    private boolean active = true;

    @Column(name = "biography", columnDefinition = "TEXT")
    private String biography;

    /**
     * Imagen propia (V60). EAGER porque las respuestas la leen fuera de la transacción
     * (open-in-view está apagado); la mayoría es NULL y no cuesta nada. Solo apunta a imágenes
     * ACTIVE: al reemplazarla o darla de baja se cambia en la misma transacción.
     */
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "avatar_image_id")
    private ar.utn.tup.goblinmaster.common.images.Image avatarImage;

    /** Idioma preferido de la interfaz ("es" o "en"). */
    @Column(name = "locale", nullable = false, columnDefinition = "CHAR(2)")
    @Builder.Default
    private String locale = "es";

    /** Se incrementa para invalidar todos los JWT emitidos antes (logout, baja). */
    @Column(name = "token_version", nullable = false)
    @Builder.Default
    private int tokenVersion = 0;

    @Column(name = "created_at", nullable = false, updatable = false)
    private java.time.Instant createdAt;

    /** Fecha de baja: la cuenta queda anonimizada y no puede volver a iniciar sesión. */
    @Column(name = "deleted_at")
    private java.time.Instant deletedAt;

    /** Cuándo aceptó los Términos y la Política de privacidad, y qué versión (null: sin constancia). */
    @Column(name = "terms_accepted_at")
    private java.time.Instant termsAcceptedAt;

    @Column(name = "terms_version", length = 20)
    private String termsVersion;

    @PrePersist
    void prePersist() {
        if (this.createdAt == null) this.createdAt = java.time.Instant.now();
        // Generar un código único tipo USR-XXXXXXXX (hex de UUID truncado)
        if (this.userCode == null || this.userCode.isBlank()) {
            String rand = java.util.UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase();
            this.userCode = "USR-" + rand;
        }
        // active se inicializa por defecto en true vía @Builder.Default y default de DB
    }

    public enum Role { USER, ADMIN }
}
