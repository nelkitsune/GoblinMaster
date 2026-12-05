package ar.utn.tup.goblinmaster.rules;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

/** El orden es por el nombre en el idioma pedido ({@code lang}) o, si falta, por el del otro. */
public interface RuleRepository extends JpaRepository<Rule, Long> {

    @Query("""
        select r from Rule r
        left join r.translations tl on key(tl) = :lang
        left join r.translations tf on key(tf) <> :lang
        where r.owner.email = :email
        order by coalesce(tl.name, tf.name)
        """)
    List<Rule> findByOwnerEmail(@Param("email") String email, @Param("lang") String lang);

    @Query("""
        select r from Rule r
        left join r.translations tl on key(tl) = :lang
        left join r.translations tf on key(tf) <> :lang
        where r.owner is null
        order by coalesce(tl.name, tf.name)
        """)
    List<Rule> findOfficial(@Param("lang") String lang);

    Optional<Rule> findByExternalId(String externalId);
}
