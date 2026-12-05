package ar.utn.tup.goblinmaster.magic.mapper;

import ar.utn.tup.goblinmaster.magic.dto.SpellListItem;
import ar.utn.tup.goblinmaster.magic.dto.SpellResponse;
import ar.utn.tup.goblinmaster.magic.entity.Spell;
import ar.utn.tup.goblinmaster.magic.entity.SpellClassLevel;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class SpellMapper {

    private static final int SUMMARY_LENGTH = 140;

    public SpellResponse toResponse(Spell s, List<SpellClassLevel> levels) {
        SpellResponse dto = new SpellResponse();
        dto.setId(s.getId());
        dto.setName(s.getName());
        dto.setOriginalName(s.getOriginalName());
        dto.setSchoolCode(s.getSchool().getCode());
        dto.setSchoolName(s.getSchool().getName());
        if (s.getSubschool() != null) {
            dto.setSubschoolId(s.getSubschool().getId());
            dto.setSubschoolName(s.getSubschool().getName());
        }
        dto.setCastingTime(s.getCastingTime());
        dto.setRangeText(s.getRangeText());
        dto.setAreaText(s.getAreaText());
        dto.setDurationText(s.getDurationText());
        dto.setSavingThrow(s.getSavingThrow());
        dto.setSpellResistance(s.isSpellResistance());
        dto.setComponentsV(s.isComponentsV());
        dto.setComponentsS(s.isComponentsS());
        dto.setComponentsM(s.isComponentsM());
        dto.setComponentsF(s.isComponentsF());
        dto.setComponentsDf(s.isComponentsDf());
        dto.setMaterialDesc(s.getMaterialDesc());
        dto.setFocusDesc(s.getFocusDesc());
        dto.setDivineFocusDesc(s.getDivineFocusDesc());
        dto.setSource(s.getSource());
        dto.setSummary(summaryOf(s));
        dto.setDescription(s.getDescription());
        dto.setTarget(s.getTarget());
        dto.setOwnerUserId(s.getOwner() != null ? s.getOwner().getId() : null);
        dto.setClassLevels(toLevelMap(levels));
        return dto;
    }

    public SpellListItem toListItem(Spell s, List<SpellClassLevel> levels) {
        SpellListItem dto = new SpellListItem();
        dto.setId(s.getId());
        dto.setName(s.getName());
        dto.setSchoolCode(s.getSchool().getCode());
        dto.setSchoolName(s.getSchool().getName());
        dto.setSummary(summaryOf(s));
        if (s.getSubschool() != null) {
            dto.setSubschoolId(s.getSubschool().getId());
            dto.setSubschoolName(s.getSubschool().getName());
        }
        dto.setTarget(s.getTarget());
        dto.setOwnerUserId(s.getOwner() != null ? s.getOwner().getId() : null);
        dto.setClassLevels(toLevelMap(levels));
        return dto;
    }

    /** Usa el resumen cargado; si no hay, toma el comienzo de la descripción. */
    private static String summaryOf(Spell s) {
        if (s.getSummary() != null && !s.getSummary().isBlank()) return s.getSummary();
        String d = s.getDescription();
        if (d == null) return null;
        return d.length() > SUMMARY_LENGTH ? d.substring(0, SUMMARY_LENGTH) + "…" : d;
    }

    private static Map<String, Integer> toLevelMap(List<SpellClassLevel> levels) {
        Map<String, Integer> map = new LinkedHashMap<>();
        if (levels != null) {
            for (SpellClassLevel x : levels) map.put(x.getSpellClass().getCode(), x.getLevel());
        }
        return map;
    }
}
