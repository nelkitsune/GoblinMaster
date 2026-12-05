package ar.utn.tup.goblinmaster.characters;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface CharacterRepository extends JpaRepository<Character, Long> {

    Optional<Character> findByIdAndDeletedAtIsNull(Long id);

    /** Personajes creados por el usuario o asignados a él. */
    @Query("""
        select c from Character c
        where c.deletedAt is null
          and (c.createdBy.id = :userId or c.user.id = :userId)
        order by c.name
    """)
    List<Character> findVisibleForUser(@Param("userId") Long userId);
}
