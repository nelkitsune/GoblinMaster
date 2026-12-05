package ar.utn.tup.goblinmaster.feats.service;

import ar.utn.tup.goblinmaster.campaigns.Campaign;
import ar.utn.tup.goblinmaster.campaigns.CampaignAccessService;
import ar.utn.tup.goblinmaster.common.exception.ConflictException;
import ar.utn.tup.goblinmaster.common.exception.ForbiddenException;
import ar.utn.tup.goblinmaster.common.exception.NotFoundException;
import ar.utn.tup.goblinmaster.feats.dto.FeatsRequest;
import ar.utn.tup.goblinmaster.feats.dto.FeatsResponse;
import ar.utn.tup.goblinmaster.feats.entity.CampaignFeat;
import ar.utn.tup.goblinmaster.feats.entity.Feats;
import ar.utn.tup.goblinmaster.feats.entity.Feats.Tipo;
import ar.utn.tup.goblinmaster.feats.entity.PrereqGroup;
import ar.utn.tup.goblinmaster.feats.mapper.FeatsMapper;
import ar.utn.tup.goblinmaster.feats.repository.CampaignFeatRepository;
import ar.utn.tup.goblinmaster.feats.repository.FeatSpecifications;
import ar.utn.tup.goblinmaster.feats.repository.FeatsRepository;
import ar.utn.tup.goblinmaster.users.User;
import ar.utn.tup.goblinmaster.users.UserRepository;
import ar.utn.tup.goblinmaster.users.UserService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;

/**
 * Dotes oficiales (owner null, administradas por ADMIN) y caseras (homebrew).
 * Una dote casera solo es visible para su autor, para ADMIN y para los miembros de las
 * campañas donde está habilitada.
 */
@Service
@Transactional
public class FeatsServiceImpl implements FeatsService {

    private final FeatsRepository featsRepository;
    private final CampaignFeatRepository campaignFeatRepository;
    private final UserRepository userRepository;
    private final UserService userService;
    private final CampaignAccessService access;

    public FeatsServiceImpl(FeatsRepository featsRepository, CampaignFeatRepository campaignFeatRepository,
                            UserRepository userRepository, UserService userService, CampaignAccessService access) {
        this.featsRepository = featsRepository;
        this.campaignFeatRepository = campaignFeatRepository;
        this.userRepository = userRepository;
        this.userService = userService;
        this.access = access;
    }

    @Override
    public FeatsResponse createFeat(FeatsRequest request, Authentication auth) {
        User user = userService.requireActive(auth);
        boolean official = Boolean.TRUE.equals(request.getOfficial());
        if (official && !UserService.isAdmin(user)) {
            throw new ForbiddenException("Solo un administrador puede crear dotes oficiales");
        }
        Feats feat = new Feats();
        FeatsMapper.applyFields(feat, request);
        feat.setOwner(official ? null : user);
        feat.setPrereqGroups(FeatsMapper.buildPrereqGroups(feat, request.getPrereqGroups()));
        return FeatsMapper.toResponse(featsRepository.save(feat));
    }

    @Override
    @Transactional(readOnly = true)
    public FeatsResponse getFeatById(Long id, Authentication auth) {
        Feats feat = featsRepository.findByIdConPrereqs(id)
                .orElseThrow(() -> new NotFoundException("Dote no encontrada"));
        if (feat.getOwner() != null && !canView(feat, auth)) {
            throw new NotFoundException("Dote no encontrada");
        }
        return FeatsMapper.toResponse(feat);
    }

    @Override
    public FeatsResponse updateFeat(Long id, FeatsRequest request, Authentication auth) {
        Feats feat = requireEditable(id, auth);
        FeatsMapper.applyFields(feat, request);
        if (request.getPrereqGroups() != null) {
            // orphanRemoval exige conservar la misma colección: se vacía y se vuelve a llenar.
            Set<PrereqGroup> nuevos = FeatsMapper.buildPrereqGroups(feat, request.getPrereqGroups());
            feat.getPrereqGroups().clear();
            featsRepository.flush();
            feat.getPrereqGroups().addAll(nuevos);
        }
        return FeatsMapper.toResponse(featsRepository.save(feat));
    }

    @Override
    public void deleteFeat(Long id, Authentication auth) {
        Feats feat = requireEditable(id, auth);
        if (featsRepository.isPrerequisiteOfAnother(feat.getId())) {
            throw new ConflictException("No se puede eliminar: otra dote la tiene como prerrequisito");
        }
        featsRepository.delete(feat);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<FeatsResponse> getFeats(Pageable pageable, List<Tipo> tipos, String q) {
        Specification<Feats> spec = FeatSpecifications.ownerIsNull();
        if (tipos != null && !tipos.isEmpty()) {
            spec = spec.and(FeatSpecifications.hasTipoIn(tipos));
        }
        if (q != null && !q.isBlank()) {
            spec = spec.and(FeatSpecifications.nameContains(q));
        }
        return featsRepository.findAll(spec, pageable).map(FeatsMapper::toResponse);
    }

    // ---------- Homebrew ----------

    @Override
    @Transactional(readOnly = true)
    public List<FeatsResponse> mine(Authentication auth) {
        User user = userService.requireActive(auth);
        return featsRepository.findByOwnerEmailConPrereqs(user.getEmail()).stream()
                .map(FeatsMapper::toResponse)
                .toList();
    }

    @Override
    public void enableInCampaign(Long featId, Long campaignId, Authentication auth) {
        access.ensureOwner(campaignId, auth);
        Campaign campaign = access.requireCampaign(campaignId);
        Feats f = featsRepository.findById(featId).orElseThrow(() -> new NotFoundException("Dote no encontrada"));
        if (f.getOwner() == null) throw new IllegalArgumentException("Solo se pueden habilitar dotes caseras");
        if (!f.getOwner().getEmail().equals(auth.getName())) {
            throw new ForbiddenException("Solo podés habilitar tus propias dotes caseras");
        }
        if (!campaignFeatRepository.existsByCampaignIdAndFeatId(campaignId, featId)) {
            campaignFeatRepository.save(CampaignFeat.builder().campaign(campaign).feat(f).build());
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<FeatsResponse> listCampaignHomebrew(Long campaignId, Authentication auth) {
        access.ensureMember(campaignId, auth);
        return campaignFeatRepository.findAllByCampaignId(campaignId).stream()
                .map(cf -> FeatsMapper.toResponse(cf.getFeat()))
                .toList();
    }

    @Override
    public void disableInCampaign(Long campaignId, Long featId, Authentication auth) {
        access.ensureOwner(campaignId, auth);
        campaignFeatRepository.deleteByCampaignIdAndFeatId(campaignId, featId);
    }

    // ---------- helpers ----------

    /** Dotes caseras: su autor o ADMIN. Dotes oficiales: ADMIN. */
    private Feats requireEditable(Long id, Authentication auth) {
        User user = userService.requireActive(auth);
        Feats feat = featsRepository.findByIdConPrereqs(id)
                .orElseThrow(() -> new NotFoundException("Dote no encontrada"));
        boolean admin = UserService.isAdmin(user);
        boolean allowed = feat.getOwner() == null ? admin : (admin || feat.getOwner().getId().equals(user.getId()));
        if (!allowed) throw new ForbiddenException("No podés modificar esta dote");
        return feat;
    }

    private boolean canView(Feats feat, Authentication auth) {
        if (auth == null || auth.getName() == null) return false;
        if (feat.getOwner().getEmail().equals(auth.getName())) return true;
        boolean admin = userRepository.findByEmail(auth.getName()).map(UserService::isAdmin).orElse(false);
        return admin || campaignFeatRepository.isVisibleThroughCampaign(feat.getId(), auth.getName());
    }
}
