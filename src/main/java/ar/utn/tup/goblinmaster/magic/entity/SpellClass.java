package ar.utn.tup.goblinmaster.magic.entity;

import ar.utn.tup.goblinmaster.common.i18n.AppLocale;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Entity @Table(name = "spell_classes")
@Getter @Setter
public class SpellClass {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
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
