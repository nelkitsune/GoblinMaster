package ar.utn.tup.goblinmaster.feats.mapper;

import ar.utn.tup.goblinmaster.common.i18n.Localized;
import ar.utn.tup.goblinmaster.feats.dto.*;
import ar.utn.tup.goblinmaster.feats.entity.FeatText;
import ar.utn.tup.goblinmaster.feats.entity.Feats;
import ar.utn.tup.goblinmaster.feats.entity.PrereqCondition;
import ar.utn.tup.goblinmaster.feats.entity.PrereqGroup;

import java.util.*;
import java.util.stream.Stream;

import static ar.utn.tup.goblinmaster.common.i18n.TranslationInput.blankToNull;

public final class FeatsMapper {

    private FeatsMapper() {}

    /**
     * @param featNames nombre, en el idioma pedido, de las dotes que aparecen como
     *                  prerrequisito (ver {@link #referencedFeatIds})
     */
    public static FeatsResponse toResponse(Feats feats, String lang, Map<Long, String> featNames) {
        Localized<FeatText> t = Localized.of(feats.getTranslations(), lang);
        FeatsResponse response = new FeatsResponse();
        response.setId(feats.getId());
        response.setName(t.text(FeatText::getName));
        response.setAlternateName(t.otherText(FeatText::getName));
        response.setDescription(t.text(FeatText::getDescription));
        response.setPrerequisitesText(t.text(FeatText::getPrerequisitesText));
        response.setCode(feats.getCode());
        response.setSource(t.text(FeatText::getSource));
        response.setBenefit(t.text(FeatText::getBenefit));
        response.setSpecial(t.text(FeatText::getSpecial));
        response.setNormal(t.text(FeatText::getNormal));
        response.setTipo(feats.getTipo() == null ? List.of() : List.of(feats.getTipo()));
        response.setContentLocale(t.locale());
        response.setAvailableLocales(Localized.available(feats.getTranslations(), FeatText::getName));

        if (feats.getOwner() != null) {
            response.setOwnerUserId(feats.getOwner().getId());
            response.setOwnerUsername(feats.getOwner().getUsername());
            response.setOwnerUserCode(feats.getOwner().getUserCode());
        }

        List<PrereqGroupResponse> groups = feats.getPrereqGroups() == null ? List.of() :
                feats.getPrereqGroups().stream()
                        .sorted(Comparator.comparingInt(PrereqGroup::getGroupIndex))
                        .map(g -> new PrereqGroupResponse(
                                g.getGroupIndex(),
                                g.getConditions() == null ? List.of() : g.getConditions().stream()
                                        .sorted(Comparator.comparing(PrereqCondition::getId,
                                                Comparator.nullsLast(Comparator.naturalOrder())))
                                        .map(c -> new PrereqConditionResponse(c.getKind(), c.getTarget(),
                                                c.getIntValue(), c.getFeatId(),
                                                c.getFeatId() == null ? null : featNames.get(c.getFeatId())))
                                        .toList()))
                        .toList();
        response.setPrereqGroups(groups);
        return response;
    }

    /** Ids de las dotes que estas dotes exigen como prerrequisito. */
    public static Set<Long> referencedFeatIds(Collection<Feats> feats) {
        Set<Long> ids = new HashSet<>();
        for (Feats f : feats) {
            if (f.getPrereqGroups() == null) continue;
            f.getPrereqGroups().stream()
                    .flatMap(g -> g.getConditions() == null ? Stream.empty() : g.getConditions().stream())
                    .map(PrereqCondition::getFeatId)
                    .filter(Objects::nonNull)
                    .forEach(ids::add);
        }
        return ids;
    }

    /** Nombre de una dote en el idioma indicado (con respaldo en el otro). */
    public static String nameOf(Feats feat, String lang) {
        return Localized.of(feat.getTranslations(), lang).text(FeatText::getName);
    }

    /** Traducciones tal como están guardadas, para cargar un formulario de edición. */
    public static Map<String, FeatTextDto> toTextDtos(Feats feat) {
        Map<String, FeatTextDto> out = new LinkedHashMap<>();
        feat.getTranslations().forEach((lang, t) -> out.put(lang, new FeatTextDto(
                t.getName(), t.getDescription(), t.getPrerequisitesText(), t.getBenefit(),
                t.getNormal(), t.getSpecial(), t.getSource())));
        return out;
    }

    public static FeatText toText(FeatTextDto d) {
        return FeatText.builder()
                .name(d.getName().trim())
                .description(blankToNull(d.getDescription()))
                .prerequisitesText(blankToNull(d.getPrerequisitesText()))
                .benefit(blankToNull(d.getBenefit()))
                .normal(blankToNull(d.getNormal()))
                .special(blankToNull(d.getSpecial()))
                .source(blankToNull(d.getSource()))
                .build();
    }

    /** Copia los campos que no dependen del idioma (alta y edición). */
    public static void applyFields(Feats feat, FeatsRequest request) {
        feat.setCode(request.getCode().trim());
        List<Feats.Tipo> tipos = request.getTipo();
        feat.setTipo(tipos == null || tipos.isEmpty() ? null : tipos.get(0));
    }

    /**
     * Construye los grupos de prerrequisitos. Los grupos con el mismo índice se fusionan:
     * dentro de un grupo las condiciones se combinan con "o", entre grupos con "y".
     */
    public static Set<PrereqGroup> buildPrereqGroups(Feats feat, List<PrereqGroupRequest> requests) {
        Map<Integer, PrereqGroup> byIndex = new LinkedHashMap<>();
        if (requests == null) return new HashSet<>();
        for (PrereqGroupRequest groupReq : requests) {
            PrereqGroup group = byIndex.computeIfAbsent(groupReq.getGroupIndex(), idx -> {
                PrereqGroup g = new PrereqGroup();
                g.setFeat(feat);
                g.setGroupIndex(idx);
                g.setConditions(new HashSet<>());
                return g;
            });
            if (groupReq.getConditions() == null) continue;
            for (PrereqConditionRequest condReq : groupReq.getConditions()) {
                PrereqCondition cond = new PrereqCondition();
                cond.setGroup(group);
                cond.setKind(condReq.getKind());
                cond.setFeatId(condReq.getFeatId());
                cond.setTarget(blankToNull(condReq.getTarget()));
                cond.setIntValue(condReq.getIntValue());
                group.getConditions().add(cond);
            }
        }
        return new HashSet<>(byIndex.values());
    }
}
