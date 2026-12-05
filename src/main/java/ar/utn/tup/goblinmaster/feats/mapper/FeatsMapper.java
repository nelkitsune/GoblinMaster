package ar.utn.tup.goblinmaster.feats.mapper;

import ar.utn.tup.goblinmaster.feats.dto.*;
import ar.utn.tup.goblinmaster.feats.entity.Feats;
import ar.utn.tup.goblinmaster.feats.entity.PrereqCondition;
import ar.utn.tup.goblinmaster.feats.entity.PrereqGroup;

import java.util.*;

public final class FeatsMapper {

    private FeatsMapper() {}

    public static FeatsResponse toResponse(Feats feats) {
        FeatsResponse response = new FeatsResponse();
        response.setId(feats.getId());
        response.setName(feats.getName());
        response.setOriginalName(feats.getOriginalName());
        response.setDescripcion(feats.getDescripcion());
        response.setCode(feats.getCode());
        response.setSource(feats.getSource());
        response.setBenefit(feats.getBenefit());
        response.setSpecial(feats.getSpecial());
        response.setTipo(feats.getTipo() == null ? List.of() : List.of(feats.getTipo()));
        response.setNormal(feats.getNormal());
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
                                        .map(c -> new PrereqConditionResponse(c.getKind(), c.getTarget(), c.getIntValue(), c.getFeatId()))
                                        .toList()))
                        .toList();
        response.setPrereqGroups(groups);
        return response;
    }

    /** Copia los campos simples de la petición a la entidad (alta y edición). */
    public static void applyFields(Feats feat, FeatsRequest request) {
        feat.setName(request.getName().trim());
        feat.setOriginalName(request.getOriginalName().trim());
        feat.setDescripcion(request.getDescripcion());
        feat.setCode(request.getCode().trim());
        feat.setSource(request.getSource().trim());
        feat.setBenefit(request.getBenefit());
        feat.setSpecial(blankToNull(request.getSpecial()));
        feat.setNormal(blankToNull(request.getNormal()));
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

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
