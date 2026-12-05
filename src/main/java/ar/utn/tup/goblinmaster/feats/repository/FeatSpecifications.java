package ar.utn.tup.goblinmaster.feats.repository;

import ar.utn.tup.goblinmaster.feats.entity.Feats;
import ar.utn.tup.goblinmaster.feats.entity.Feats.Tipo;
import org.springframework.data.jpa.domain.Specification;

import java.util.List;

public class FeatSpecifications {
    public static Specification<Feats> ownerIsNull() {
        return (root, query, cb) -> cb.isNull(root.get("owner"));
    }

    public static Specification<Feats> hasTipoIn(List<Tipo> tipos) {
        if (tipos == null || tipos.isEmpty()) {
            return (root, query, cb) -> cb.conjunction();
        }
        return (root, query, cb) -> root.get("tipo").in(tipos);
    }

    /** Nombre o nombre original que contiene el texto (sin distinguir mayúsculas). */
    public static Specification<Feats> nameContains(String text) {
        String escaped = text.trim().toLowerCase(java.util.Locale.ROOT)
                .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        String like = "%" + escaped + "%";
        return (root, query, cb) -> cb.or(
                cb.like(cb.lower(root.get("name")), like, '\\'),
                cb.like(cb.lower(root.get("originalName")), like, '\\'));
    }
}

