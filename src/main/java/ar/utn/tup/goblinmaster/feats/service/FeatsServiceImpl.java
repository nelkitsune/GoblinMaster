package ar.utn.tup.goblinmaster.feats.service;

import ar.utn.tup.goblinmaster.common.exception.BadRequestException;
import ar.utn.tup.goblinmaster.campaigns.Campaign;
import ar.utn.tup.goblinmaster.campaigns.CampaignAccessService;
import ar.utn.tup.goblinmaster.common.exception.ConflictException;
import ar.utn.tup.goblinmaster.common.exception.ForbiddenException;
import ar.utn.tup.goblinmaster.common.exception.NotFoundException;
import ar.utn.tup.goblinmaster.common.i18n.AppLocale;
import ar.utn.tup.goblinmaster.common.i18n.LocalizedSort;
import ar.utn.tup.goblinmaster.common.i18n.Messages;
import ar.utn.tup.goblinmaster.common.i18n.TranslationInput;
import ar.utn.tup.goblinmaster.feats.dto.FeatTextDto;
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
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Dotes oficiales (owner null, administradas por ADMIN) y caseras (homebrew).
 * Una dote casera solo es visible para su autor, para ADMIN y para los miembros de las
 * campañas donde está habilitada.
 * <p>
 * Los textos se devuelven en el idioma de la petición ({@link AppLocale#current()}), con
 * respaldo en el otro idioma.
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
            throw new ForbiddenException(Messages.t("error.feat.officialAdminOnly"));
        }
        Feats feat = new Feats();
        FeatsMapper.applyFields(feat, request);
        applyTranslations(feat, request);
        feat.setOwner(official ? null : user);
        feat.setPrereqGroups(FeatsMapper.buildPrereqGroups(feat, request.getPrereqGroups()));
        return toResponse(featsRepository.save(feat));
    }

    @Override
    @Transactional(readOnly = true)
    public FeatsResponse getFeatById(Long id, Authentication auth) {
        Feats feat = featsRepository.findByIdConPrereqs(id).orElseThrow(FeatsServiceImpl::notFound);
        if (feat.getOwner() != null && !canView(feat, auth)) throw notFound();
        return toResponse(feat);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, FeatTextDto> translations(Long id, Authentication auth) {
        return FeatsMapper.toTextDtos(requireEditable(id, auth));
    }

    @Override
    public FeatsResponse updateFeat(Long id, FeatsRequest request, Authentication auth) {
        Feats feat = requireEditable(id, auth);
        FeatsMapper.applyFields(feat, request);
        applyTranslations(feat, request);
        if (request.getPrereqGroups() != null) {
            // orphanRemoval exige conservar la misma colección: se vacía y se vuelve a llenar.
            Set<PrereqGroup> nuevos = FeatsMapper.buildPrereqGroups(feat, request.getPrereqGroups());
            feat.getPrereqGroups().clear();
            featsRepository.flush();
            feat.getPrereqGroups().addAll(nuevos);
        }
        return toResponse(featsRepository.save(feat));
    }

    @Override
    public void deleteFeat(Long id, Authentication auth) {
        Feats feat = requireEditable(id, auth);
        if (featsRepository.isPrerequisiteOfAnother(feat.getId())) {
            throw new ConflictException(Messages.t("error.feat.isPrerequisite"));
        }
        featsRepository.delete(feat);
    }

    /** El orden siempre es por nombre en el idioma de la petición; se ignora el sort recibido. */
    @Override
    @Transactional(readOnly = true)
    public Page<FeatsResponse> getFeats(Pageable pageable, List<Tipo> tipos, String q) {
        String lang = AppLocale.current();
        Specification<Feats> spec = FeatSpecifications.ownerIsNull()
                .and(FeatSpecifications.hasTipoIn(tipos))
                .and(FeatSpecifications.nameContains(q))
                .and(FeatSpecifications.orderByLocalizedName(lang));
        Pageable unsorted = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());
        Page<Feats> page = featsRepository.findAll(spec, unsorted);
        Map<Long, String> names = prerequisiteNames(page.getContent(), lang);
        return page.map(f -> FeatsMapper.toResponse(f, lang, names));
    }

    // ---------- Homebrew ----------

    @Override
    @Transactional(readOnly = true)
    public List<FeatsResponse> mine(Authentication auth) {
        User user = userService.requireActive(auth);
        return toSortedResponses(featsRepository.findByOwnerEmailConPrereqs(user.getEmail()));
    }

    @Override
    public void enableInCampaign(Long featId, Long campaignId, Authentication auth) {
        access.ensureOwnerOfActive(campaignId, auth);
        Campaign campaign = access.requireCampaign(campaignId);
        Feats f = featsRepository.findById(featId).orElseThrow(FeatsServiceImpl::notFound);
        if (f.getOwner() == null) throw new BadRequestException(Messages.t("error.feat.enableOfficial"));
        if (!f.getOwner().getEmail().equals(auth.getName())) {
            throw new ForbiddenException(Messages.t("error.feat.enableNotOwner"));
        }
        if (!campaignFeatRepository.existsByCampaignIdAndFeatId(campaignId, featId)) {
            campaignFeatRepository.save(CampaignFeat.builder().campaign(campaign).feat(f).build());
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<FeatsResponse> listCampaignHomebrew(Long campaignId, Authentication auth) {
        access.ensureMember(campaignId, auth);
        return toSortedResponses(campaignFeatRepository.findAllByCampaignId(campaignId).stream()
                .map(CampaignFeat::getFeat)
                .toList());
    }

    @Override
    public void disableInCampaign(Long campaignId, Long featId, Authentication auth) {
        access.ensureOwnerOfActive(campaignId, auth);
        campaignFeatRepository.deleteByCampaignIdAndFeatId(campaignId, featId);
    }

    // ---------- helpers ----------

    private static NotFoundException notFound() {
        return new NotFoundException(Messages.t("error.feat.notFound"));
    }

    private void applyTranslations(Feats feat, FeatsRequest request) {
        Map<String, FeatTextDto> texts = TranslationInput.clean(request.getTranslations(), FeatTextDto::getName,
                d -> TranslationInput.allBlank(d.getName(), d.getDescription(), d.getPrerequisitesText(),
                        d.getBenefit(), d.getNormal(), d.getSpecial(), d.getSource()));
        feat.getTranslations().keySet().retainAll(texts.keySet());
        texts.forEach((lang, dto) -> feat.getTranslations().put(lang, FeatsMapper.toText(dto)));
    }

    private FeatsResponse toResponse(Feats feat) {
        String lang = AppLocale.current();
        return FeatsMapper.toResponse(feat, lang, prerequisiteNames(List.of(feat), lang));
    }

    private List<FeatsResponse> toSortedResponses(List<Feats> feats) {
        String lang = AppLocale.current();
        Map<Long, String> names = prerequisiteNames(feats, lang);
        return feats.stream()
                .map(f -> FeatsMapper.toResponse(f, lang, names))
                .sorted(LocalizedSort.byName(lang, FeatsResponse::getName))
                .toList();
    }

    /** Nombre, en el idioma pedido, de las dotes que estas dotes exigen como prerrequisito. */
    private Map<Long, String> prerequisiteNames(Collection<Feats> feats, String lang) {
        Set<Long> ids = FeatsMapper.referencedFeatIds(feats);
        if (ids.isEmpty()) return Map.of();
        return featsRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(Feats::getId, f -> FeatsMapper.nameOf(f, lang), (a, b) -> a));
    }

    /** Dotes caseras: su autor o ADMIN. Dotes oficiales: ADMIN. */
    private Feats requireEditable(Long id, Authentication auth) {
        User user = userService.requireActive(auth);
        Feats feat = featsRepository.findByIdConPrereqs(id).orElseThrow(FeatsServiceImpl::notFound);
        boolean admin = UserService.isAdmin(user);
        boolean allowed = feat.getOwner() == null ? admin : (admin || feat.getOwner().getId().equals(user.getId()));
        if (!allowed) throw new ForbiddenException(Messages.t("error.feat.forbidden"));
        return feat;
    }

    private boolean canView(Feats feat, Authentication auth) {
        if (auth == null || auth.getName() == null) return false;
        if (feat.getOwner().getEmail().equals(auth.getName())) return true;
        boolean admin = userRepository.findByEmail(auth.getName()).map(UserService::isAdmin).orElse(false);
        return admin || campaignFeatRepository.isVisibleThroughCampaign(feat.getId(), auth.getName());
    }
}
