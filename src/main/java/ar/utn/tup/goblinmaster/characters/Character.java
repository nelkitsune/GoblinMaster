package ar.utn.tup.goblinmaster.characters;

import ar.utn.tup.goblinmaster.users.User;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/**
 * Personaje jugador (PJ) o no jugador (PNJ).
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
}
