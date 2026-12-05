package ar.utn.tup.goblinmaster.magic.entity;

import ar.utn.tup.goblinmaster.users.User;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.BatchSize;

import java.util.HashMap;
import java.util.Map;

/**
 * Conjuro. Los datos que no dependen del idioma están acá; los textos, en {@link #translations}
 * (una entrada por idioma: "es", "en").
 */
@Entity
@Table(name = "spells")
@Getter @Setter
public class Spell {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Identificador en la fuente de importación (el _id de Foundry VTT). Null si se cargó a mano. */
    @Column(name = "external_id", length = 64, unique = true)
    private String externalId;

    @ManyToOne(optional = false)
    @JoinColumn(name = "school_id")
    private SpellSchool school;

    @ManyToOne
    @JoinColumn(name = "subschool_id")
    private SpellSubschool subschool;

    @Column(name = "spell_resistance", nullable = false)
    private boolean spellResistance;

    @Column(name = "components_v", nullable = false)
    private boolean componentsV;

    @Column(name = "components_s", nullable = false)
    private boolean componentsS;

    @Column(name = "components_m", nullable = false)
    private boolean componentsM;

    @Column(name = "components_f", nullable = false)
    private boolean componentsF;

    @Column(name = "components_df", nullable = false)
    private boolean componentsDf;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "owner_user_id")
    private User owner; // null => oficial, no null => homebrew

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "spell_translations", joinColumns = @JoinColumn(name = "spell_id"))
    @MapKeyColumn(name = "locale", columnDefinition = "CHAR(2)")
    @BatchSize(size = 200)
    private Map<String, SpellText> translations = new HashMap<>();
}
