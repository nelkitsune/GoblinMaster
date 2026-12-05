package ar.utn.tup.goblinmaster.magic.entity;

import ar.utn.tup.goblinmaster.common.i18n.AppLocale;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "spell_subschools")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class SpellSubschool {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "school_id", nullable = false)
    private SpellSchool school;

    /** Código estable, por ejemplo SUMMONING. */
    @Column(nullable = false, unique = true, length = 64)
    private String code;

    @Column(name = "name_es", nullable = false)
    private String nameEs;

    @Column(name = "name_en", nullable = false)
    private String nameEn;

    /** Nombre en el idioma indicado ("es" o "en"). */
    public String name(String lang) {
        return AppLocale.EN.equals(lang) ? nameEn : nameEs;
    }
}
