package ar.utn.tup.goblinmaster.magic.repository;

import ar.utn.tup.goblinmaster.magic.entity.Spell;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface SpellRepository extends JpaRepository<Spell, Long> {

    @Query("""
         select s from Spell s
         where s.owner is null
           and (:q = '' or lower(s.name) like lower(concat('%', :q, '%')))
         order by s.name
         """)
    List<Spell> searchOfficial(@Param("q") String q);

    /** Oficiales más los conjuros caseros del usuario. */
    @Query("""
         select s from Spell s
         where (s.owner is null or s.owner.email = :email)
           and (:q = '' or lower(s.name) like lower(concat('%', :q, '%')))
         order by s.name
         """)
    List<Spell> searchOfficialAndOwn(@Param("q") String q, @Param("email") String email);

    @Query("""
        select s from Spell s join SpellClassLevel scl on s.id = scl.spell.id
        where scl.spellClass.id = :classId and s.owner is null
        order by s.name
        """)
    List<Spell> findOfficialBySpellClassId(@Param("classId") Long classId);

    @Query("""
        select s from Spell s join SpellClassLevel scl on s.id = scl.spell.id
        where scl.spellClass.id = :classId and scl.level = :level and s.owner is null
        order by s.name
        """)
    List<Spell> findOfficialBySpellClassIdAndLevel(@Param("classId") Long classId, @Param("level") Integer level);

    @Query("select s from Spell s where s.owner.email = :email order by s.name")
    List<Spell> findByOwnerEmail(@Param("email") String email);
}
