package ar.utn.tup.goblinmaster.magic.entity;

import ar.utn.tup.goblinmaster.common.i18n.AppLocale;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

@Entity @Table(name = "spell_schools")
@Getter @Setter
public class SpellSchool {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String code;

    @Column(name = "name_es", nullable = false)
    private String nameEs;

    @Column(name = "name_en", nullable = false)
    private String nameEn;

    @OneToMany(mappedBy = "school", cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    private List<SpellSubschool> subschools = new ArrayList<>();

    /** Nombre en el idioma indicado ("es" o "en"). */
    public String name(String lang) {
        return AppLocale.EN.equals(lang) ? nameEn : nameEs;
    }
}
