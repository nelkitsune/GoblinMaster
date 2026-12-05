package ar.utn.tup.goblinmaster.feats.repository;

import ar.utn.tup.goblinmaster.common.i18n.SearchPattern;
import ar.utn.tup.goblinmaster.feats.entity.FeatText;
import ar.utn.tup.goblinmaster.feats.entity.Feats;
import ar.utn.tup.goblinmaster.feats.entity.Feats.Tipo;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.MapJoin;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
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

    /** El nombre, en cualquier idioma, contiene el texto (sin distinguir mayúsculas). */
    public static Specification<Feats> nameContains(String text) {
        String like = SearchPattern.contains(text);
        if (like == null) return (root, query, cb) -> cb.conjunction();
        return (root, query, cb) -> {
            Subquery<Long> sub = query.subquery(Long.class);
            Root<Feats> f2 = sub.from(Feats.class);
            MapJoin<Feats, String, FeatText> t2 = f2.joinMap("translations");
            sub.select(f2.get("id")).where(
                    cb.equal(f2.get("id"), root.get("id")),
                    cb.like(cb.lower(t2.get("name")), like, SearchPattern.ESCAPE));
            return cb.exists(sub);
        };
    }

    /**
     * Ordena por el nombre en el idioma pedido o, si la dote no lo tiene, por el del otro idioma.
     * No toca la consulta de conteo de la paginación.
     */
    public static Specification<Feats> orderByLocalizedName(String lang) {
        return (root, query, cb) -> {
            Class<?> resultType = query.getResultType();
            if (resultType == Long.class || resultType == long.class) return cb.conjunction();
            MapJoin<Feats, String, FeatText> tl = root.joinMap("translations", JoinType.LEFT);
            tl.on(cb.equal(tl.key(), lang));
            MapJoin<Feats, String, FeatText> tf = root.joinMap("translations", JoinType.LEFT);
            tf.on(cb.notEqual(tf.key(), lang));
            query.orderBy(cb.asc(cb.coalesce(tl.get("name"), tf.<String>get("name"))), cb.asc(root.get("id")));
            return cb.conjunction();
        };
    }
}
