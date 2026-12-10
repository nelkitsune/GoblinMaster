package ar.utn.tup.goblinmaster.treasury;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface WalletRepository extends JpaRepository<Wallet, Long> {

    /**
     * Bloquea los monederos ({@code SELECT … FOR UPDATE}) siempre en orden de id, así dos
     * operaciones sobre los mismos monederos nunca se esperan en cruz (sin deadlocks).
     * Tiene que ser la primera lectura de esos monederos en la transacción.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select w from Wallet w where w.id in :ids order by w.id")
    List<Wallet> lockAll(@Param("ids") Collection<Long> ids);

    @Query("""
            select w from Wallet w
            left join fetch w.campaignCharacter cc
            left join fetch cc.character ch
            left join fetch ch.user
            where w.campaignId = :campaignId
            order by w.id""")
    List<Wallet> findByCampaign(@Param("campaignId") Long campaignId);

    @Query("""
            select w from Wallet w
            left join fetch w.campaignCharacter cc
            left join fetch cc.character ch
            left join fetch ch.user
            where w.id = :id and w.campaignId = :campaignId""")
    Optional<Wallet> findInCampaign(@Param("id") Long id, @Param("campaignId") Long campaignId);

    /**
     * Crea el monedero de cada personaje de la campaña que todavía no tiene uno. Es idempotente:
     * si dos usuarios abren la tesorería a la vez, el UNIQUE de campaign_character_id descarta el
     * duplicado ({@code INSERT IGNORE}).
     */
    @Modifying
    @Query(nativeQuery = true, value = """
            INSERT IGNORE INTO wallets (campaign_id, kind, campaign_character_id)
            SELECT cc.campaign_id, 'CHARACTER', cc.id
            FROM campaign_characters cc
            WHERE cc.campaign_id = :campaignId
              AND cc.deleted_at IS NULL
              AND NOT EXISTS (SELECT 1 FROM wallets w WHERE w.campaign_character_id = cc.id)""")
    int insertMissingCharacterWallets(@Param("campaignId") Long campaignId);
}
