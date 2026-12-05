package ar.utn.tup.goblinmaster.feats.entity;

import ar.utn.tup.goblinmaster.users.User;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.BatchSize;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Dote. Los datos que no dependen del idioma están acá; los textos, en {@link #translations}
 * (una entrada por idioma: "es", "en").
 */
@Entity
@Table(name = "feats")
@Getter @Setter
public class Feats {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Identificador en la fuente de importación (el _id de Foundry VTT). Null si se cargó a mano. */
    @Column(name = "external_id", length = 64, unique = true)
    private String externalId;

    @Column(name = "code", nullable = false)
    private String code;

    @Enumerated(EnumType.STRING)
    private Tipo tipo;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "owner_user_id")
    private User owner; // null => oficial, no null => homebrew

    @OneToMany(mappedBy = "feat", cascade = CascadeType.ALL, orphanRemoval = true)
    private Set<PrereqGroup> prereqGroups = new HashSet<>();

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "feat_translations", joinColumns = @JoinColumn(name = "feat_id"))
    @MapKeyColumn(name = "locale", columnDefinition = "CHAR(2)")
    @BatchSize(size = 200)
    private Map<String, FeatText> translations = new HashMap<>();

    /** Tipos de dote. Los nombres son códigos; el frontend muestra la etiqueta según el idioma. */
    public enum Tipo {
        GENERAL,
        ARTISTICAS,
        COOPERATIVAS,
        AGALLAS,
        COMBATE,
        ESTILO,
        CREACION_DE_OBJETOS,
        CRITICO,
        METAMAGICAS,
        RACIAL
    }
}
