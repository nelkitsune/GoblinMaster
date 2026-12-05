package ar.utn.tup.goblinmaster.magic.repository;

import ar.utn.tup.goblinmaster.magic.entity.SpellSubschool;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface SpellSubschoolRepository extends JpaRepository<SpellSubschool, Long> {

    List<SpellSubschool> findBySchoolId(Long schoolId);

    @Query("select ss from SpellSubschool ss join fetch ss.school")
    List<SpellSubschool> findAllWithSchool();

    Optional<SpellSubschool> findByCode(String code);
}
