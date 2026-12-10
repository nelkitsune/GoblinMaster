package ar.utn.tup.goblinmaster.treasury;

import ar.utn.tup.goblinmaster.campaigns.CampaignAccessService;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Crea los monederos de personaje que falten. Va en su propia transacción de escritura, antes de
 * las lecturas (que son de solo lectura): así no hace falta tocar el módulo de personajes y las
 * campañas que ya existían antes de V58 funcionan sin migrar datos.
 */
@Service
public class WalletProvisioner {

    private final CampaignAccessService access;
    private final WalletRepository wallets;

    public WalletProvisioner(CampaignAccessService access, WalletRepository wallets) {
        this.access = access;
        this.wallets = wallets;
    }

    @Transactional
    public void ensureCharacterWallets(Long campaignId, Authentication auth) {
        // Solo un miembro dispara el alta: un extraño recibe 403/404 sin escribir nada.
        access.ensureMember(campaignId, auth);
        wallets.insertMissingCharacterWallets(campaignId);
    }
}
