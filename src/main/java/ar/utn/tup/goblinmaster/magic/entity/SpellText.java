package ar.utn.tup.goblinmaster.magic.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Lob;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Textos de un conjuro en un idioma (una fila de spell_translations). */
@Embeddable
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class SpellText {

    @Column(name = "name", nullable = false, length = 256)
    private String name;

    @Column(name = "casting_time", length = 128)
    private String castingTime;

    @Column(name = "range_text")
    private String rangeText;

    @Column(name = "area_text")
    private String areaText;

    @Column(name = "duration_text")
    private String durationText;

    @Column(name = "saving_throw")
    private String savingThrow;

    @Column(name = "target", length = 512)
    private String target;

    @Column(name = "material_desc", length = 1024)
    private String materialDesc;

    @Column(name = "focus_desc", length = 1024)
    private String focusDesc;

    @Column(name = "divine_focus_desc", length = 1024)
    private String divineFocusDesc;

    @Column(name = "summary", length = 512)
    private String summary;

    @Lob
    @Column(name = "description", columnDefinition = "LONGTEXT")
    private String description;

    @Column(name = "source")
    private String source;
}
