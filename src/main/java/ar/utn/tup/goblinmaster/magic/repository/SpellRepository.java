package ar.utn.tup.goblinmaster.magic.repository;

import ar.utn.tup.goblinmaster.magic.entity.Spell;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

/**
 * Las búsquedas por nombre ({@code pattern}, ver SearchPattern) miran el nombre en cualquier
 * idioma. El orden es por el nombre en el idioma pedido ({@code lang}) o, si el conjuro no lo
 * tiene, por el del otro idioma.
 */
public interface SpellRepository extends JpaRepository<Spell, Long> {

    String ORDER_JOINS = """
         left join s.translations tl on key(tl) = :lang
         left join s.translations tf on key(tf) <> :lang
         """;

    String NAME_MATCHES = """
         (:pattern is null or exists (
             select 1 from Spell s2 join s2.translations t2
             where s2 = s and lower(t2.name) like :pattern escape '!'))
         """;

    @Query("select s from Spell s " + ORDER_JOINS + """
         where s.owner is null and """ + NAME_MATCHES + """
         order by coalesce(tl.name, tf.name)
         """)
    List<Spell> searchOfficial(@Param("pattern") String pattern, @Param("lang") String lang);

    /** Oficiales más los conjuros caseros del usuario. */
    @Query("select s from Spell s " + ORDER_JOINS + """
         where (s.owner is null or s.owner.email = :email) and """ + NAME_MATCHES + """
         order by coalesce(tl.name, tf.name)
         """)
    List<Spell> searchOfficialAndOwn(@Param("pattern") String pattern, @Param("email") String email,
                                     @Param("lang") String lang);

    @Query("select s from Spell s join SpellClassLevel scl on s.id = scl.spell.id " + ORDER_JOINS + """
        where scl.spellClass.id = :classId and s.owner is null
        order by coalesce(tl.name, tf.name)
        """)
    List<Spell> findOfficialBySpellClassId(@Param("classId") Long classId, @Param("lang") String lang);

    @Query("select s from Spell s join SpellClassLevel scl on s.id = scl.spell.id " + ORDER_JOINS + """
        where scl.spellClass.id = :classId and scl.level = :level and s.owner is null
        order by coalesce(tl.name, tf.name)
        """)
    List<Spell> findOfficialBySpellClassIdAndLevel(@Param("classId") Long classId, @Param("level") Integer level,
                                                   @Param("lang") String lang);

    @Query("select s from Spell s " + ORDER_JOINS + """
        where s.owner.email = :email
        order by coalesce(tl.name, tf.name)
        """)
    List<Spell> findByOwnerEmail(@Param("email") String email, @Param("lang") String lang);

    Optional<Spell> findByExternalId(String externalId);
}
