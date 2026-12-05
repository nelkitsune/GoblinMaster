package ar.utn.tup.goblinmaster.feats.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Textos de una dote en un idioma (una fila de feat_translations). */
@Embeddable
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class FeatText {

    @Column(name = "name", nullable = false)
    private String name;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    /** Prerrequisitos tal como figuran en el libro. Los estructurados están en PrereqGroup. */
    @Column(name = "prerequisites_text", columnDefinition = "TEXT")
    private String prerequisitesText;

    @Column(name = "benefit", columnDefinition = "TEXT")
    private String benefit;

    @Column(name = "normal", columnDefinition = "TEXT")
    private String normal;

    @Column(name = "special", columnDefinition = "TEXT")
    private String special;

    @Column(name = "source")
    private String source;
}
