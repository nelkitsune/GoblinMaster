package ar.utn.tup.goblinmaster.campaigns;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import org.springframework.data.domain.Pageable;

import java.time.Instant;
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

    /** Campañas que el usuario abrió alguna vez, de la más reciente a la más vieja. */
    @Query("""
        SELECT c as campaign, COUNT(DISTINCT m) as membersCount, me.lastOpenedAt as lastOpenedAt
        FROM CampaignMember me
        JOIN me.campaign c
        LEFT JOIN c.members m
        WHERE me.user.id = :userId AND me.lastOpenedAt IS NOT NULL
        GROUP BY c, me.lastOpenedAt
        ORDER BY me.lastOpenedAt DESC
    """)
    List<RecentCampaign> findRecentForUser(@Param("userId") Long userId, Pageable page);

    interface RecentCampaign {
        Campaign getCampaign();
        long getMembersCount();
        Instant getLastOpenedAt();
    }

    interface CampaignWithCount {
        Campaign getCampaign();
        long getMembersCount();
    }
}
