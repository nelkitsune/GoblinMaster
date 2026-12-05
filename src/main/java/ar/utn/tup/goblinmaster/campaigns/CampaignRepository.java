package ar.utn.tup.goblinmaster.campaigns;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface CampaignRepository extends JpaRepository<Campaign, Long> {

    boolean existsByJoinCode(String joinCode);

    Campaign findByJoinCode(String joinCode);

    /** Campañas en las que participa el usuario, con la cantidad de miembros. */
    @Query("""
        SELECT c as campaign, COUNT(DISTINCT m) as membersCount
        FROM Campaign c
        LEFT JOIN c.members m
        WHERE EXISTS (SELECT 1 FROM CampaignMember cm WHERE cm.campaign = c AND cm.user.id = :userId)
          AND (:active IS NULL OR c.active = :active)
          AND (:name IS NULL OR LOWER(c.name) LIKE LOWER(CONCAT('%', :name, '%')))
        GROUP BY c
        ORDER BY c.createdAt DESC
    """)
    List<CampaignWithCount> findUserCampaignsWithFilters(@Param("userId") Long userId,
                                                         @Param("active") Boolean active,
                                                         @Param("name") String name);

    interface CampaignWithCount {
        Campaign getCampaign();
        long getMembersCount();
    }
}
