package ar.utn.tup.goblinmaster.feats.repository;

import ar.utn.tup.goblinmaster.feats.entity.Feats;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface FeatsRepository extends JpaRepository<Feats, Long>, JpaSpecificationExecutor<Feats> {

    @Query("""
      select distinct f
      from Feats f
      left join fetch f.owner
      left join fetch f.prereqGroups pg
      left join fetch pg.conditions c
      where f.id = :id
      """)
    Optional<Feats> findByIdConPrereqs(@Param("id") Long id);

    @Query("""
      select distinct f
      from Feats f
      left join fetch f.prereqGroups pg
      left join fetch pg.conditions c
      where f.owner.email = :email
      """)
    List<Feats> findByOwnerEmailConPrereqs(@Param("email") String email);

    Optional<Feats> findByExternalId(String externalId);

    /** ¿Alguna otra dote exige esta como prerrequisito? */
    @Query("select count(c) > 0 from PrereqCondition c where c.featId = :featId and c.group.feat.id <> :featId")
    boolean isPrerequisiteOfAnother(@Param("featId") Long featId);
}
