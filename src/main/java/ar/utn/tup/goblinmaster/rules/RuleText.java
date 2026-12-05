package ar.utn.tup.goblinmaster.rules;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Lob;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Textos de una regla en un idioma (una fila de rule_translations). */
@Embeddable
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class RuleText {

    @Column(name = "name", nullable = false, length = 200)
    private String name;

    @Lob
    @Column(name = "description", columnDefinition = "LONGTEXT")
    private String description;

    @Column(name = "books", length = 200)
    private String books;

    @Column(name = "pages", length = 100)
    private String pages;
}
