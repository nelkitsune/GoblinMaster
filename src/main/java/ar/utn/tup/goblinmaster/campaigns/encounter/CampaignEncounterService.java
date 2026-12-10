package ar.utn.tup.goblinmaster.campaigns.encounter;

import ar.utn.tup.goblinmaster.campaigns.CampaignAccessService;
import ar.utn.tup.goblinmaster.campaigns.CampaignCharacter;
import ar.utn.tup.goblinmaster.campaigns.CampaignCharacterRepository;
import ar.utn.tup.goblinmaster.campaigns.encounter.dto.CombatantRequest;
import ar.utn.tup.goblinmaster.campaigns.encounter.dto.EncounterRequest;
import ar.utn.tup.goblinmaster.campaigns.encounter.dto.EncounterResponse;
import ar.utn.tup.goblinmaster.common.exception.BadRequestException;
import ar.utn.tup.goblinmaster.common.exception.ConflictException;
import ar.utn.tup.goblinmaster.common.i18n.Messages;
import ar.utn.tup.goblinmaster.users.User;
import ar.utn.tup.goblinmaster.users.UserService;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Último combate de cada campaña. Solo el director lo lee y lo escribe: puede tener PG y PNJ que
 * los jugadores no deberían ver. Con la campaña archivada se puede leer, pero no cambiar.
 */
@Service
public class CampaignEncounterService {

    private final CampaignEncounterRepository encounters;
    private final CampaignCharacterRepository campaignCharacters;
    private final CampaignAccessService access;
    private final UserService userService;

    public CampaignEncounterService(CampaignEncounterRepository encounters, CampaignCharacterRepository campaignCharacters,
                                    CampaignAccessService access, UserService userService) {
        this.encounters = encounters;
        this.campaignCharacters = campaignCharacters;
        this.access = access;
        this.userService = userService;
    }

    @Transactional(readOnly = true)
    public Optional<EncounterResponse> get(Long campaignId, Authentication auth) {
        access.ensureOwner(campaignId, auth);
        return encounters.findByCampaignId(campaignId).map(CampaignEncounterService::toResponse);
    }

    @Transactional
    public EncounterResponse save(Long campaignId, EncounterRequest req, Authentication auth) {
        access.ensureOwnerOfActive(campaignId, auth);
        User user = userService.requireActive(auth);
        validate(campaignId, req.combatants());

        CampaignEncounter encounter = encounters.findForUpdate(campaignId).orElse(null);
        if (encounter == null) {
            // Con versión y sin combate guardado: otro dispositivo lo borró ("empezar de cero").
            if (req.version() != null) throw new ConflictException(Messages.t("error.encounter.conflict"));
            encounter = CampaignEncounter.builder().campaignId(campaignId).version(0L).build();
        } else {
            if (!Objects.equals(req.version(), encounter.getVersion())) {
                throw new ConflictException(Messages.t("error.encounter.conflict"));
            }
            encounter.setVersion(encounter.getVersion() + 1);
            // Se borran las filas antes de insertar las nuevas: la posición es única por combate.
            encounter.getCombatants().clear();
            encounters.saveAndFlush(encounter);
        }
        encounter.setRoundNumber(req.round());
        encounter.setUpdatedByUserId(user.getId());
        List<CombatantRequest> list = req.combatants();
        for (int i = 0; i < list.size(); i++) {
            CombatantRequest c = list.get(i);
            encounter.getCombatants().add(EncounterCombatant.builder()
                    .encounter(encounter)
                    .position(i)
                    .characterId(c.characterId())
                    .name(c.name().trim())
                    .kind(c.kind())
                    .hp(c.hp())
                    .hpMax(c.hpMax())
                    .initiativeMod(c.initiativeMod())
                    .initiativeRoll(c.initiativeRoll())
                    .currentTurn(c.currentTurn())
                    .defeated(c.defeated())
                    .build());
        }
        return toResponse(encounters.saveAndFlush(encounter));
    }

    /** "Empezar de cero": borra el combate guardado. No falla si no había ninguno. */
    @Transactional
    public void delete(Long campaignId, Authentication auth) {
        access.ensureOwnerOfActive(campaignId, auth);
        encounters.findByCampaignId(campaignId).ifPresent(encounters::delete);
    }

    private void validate(Long campaignId, List<CombatantRequest> combatants) {
        if (combatants.stream().filter(CombatantRequest::currentTurn).count() > 1) {
            throw new BadRequestException(Messages.t("error.encounter.singleTurn"));
        }
        Set<Long> requested = combatants.stream().map(CombatantRequest::characterId).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (requested.isEmpty()) return;
        Set<Long> active = campaignCharacters.findAllByCampaignId(campaignId).stream()
                .filter(cc -> cc.getDeletedAt() == null)
                .map(CampaignCharacter::getCharacter)
                .filter(ch -> ch.getDeletedAt() == null)
                .map(ch -> ch.getId())
                .collect(Collectors.toSet());
        if (!active.containsAll(requested)) {
            throw new BadRequestException(Messages.t("error.encounter.characterNotInCampaign"));
        }
    }

    private static EncounterResponse toResponse(CampaignEncounter e) {
        return new EncounterResponse(
                e.getCampaignId(),
                e.getRoundNumber(),
                e.getVersion(),
                e.getUpdatedAt(),
                e.getCombatants().stream().map(c -> new EncounterResponse.Combatant(
                        c.getPosition(), c.getCharacterId(), c.getName(), c.getKind(), c.getHp(), c.getHpMax(),
                        c.getInitiativeMod(), c.getInitiativeRoll(), c.isCurrentTurn(), c.isDefeated()
                )).toList());
    }
}
