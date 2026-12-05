package ar.utn.tup.goblinmaster.magic.repository;

import ar.utn.tup.goblinmaster.magic.entity.SpellClassLevel;
import ar.utn.tup.goblinmaster.magic.entity.SpellClassLevelId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface SpellClassLevelRepository extends JpaRepository<SpellClassLevel, SpellClassLevelId> {

    @Query("select scl from SpellClassLevel scl join fetch scl.spellClass where scl.spell.id = :spellId")
    List<SpellClassLevel> findBySpellId(@Param("spellId") Long spellId);

    /** Carga en una sola consulta los niveles de varios conjuros (evita N+1 en listados). */
    @Query("select scl from SpellClassLevel scl join fetch scl.spellClass where scl.spell.id in :spellIds")
    List<SpellClassLevel> findBySpellIdIn(@Param("spellIds") Collection<Long> spellIds);

    @Modifying
    @Query("delete from SpellClassLevel scl where scl.spell.id = :spellId")
    void deleteBySpellId(@Param("spellId") Long spellId);
}
