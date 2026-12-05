package ar.utn.tup.goblinmaster.magic.mapper;

import ar.utn.tup.goblinmaster.common.i18n.Localized;
import ar.utn.tup.goblinmaster.magic.dto.SpellListItem;
import ar.utn.tup.goblinmaster.magic.dto.SpellResponse;
import ar.utn.tup.goblinmaster.magic.dto.SpellTextDto;
import ar.utn.tup.goblinmaster.magic.entity.Spell;
import ar.utn.tup.goblinmaster.magic.entity.SpellClassLevel;
import ar.utn.tup.goblinmaster.magic.entity.SpellText;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static ar.utn.tup.goblinmaster.common.i18n.TranslationInput.blankToNull;

@Component
public class SpellMapper {

    private static final int SUMMARY_LENGTH = 140;

    public SpellResponse toResponse(Spell s, List<SpellClassLevel> levels, String lang) {
        Localized<SpellText> t = Localized.of(s.getTranslations(), lang);
        SpellResponse dto = new SpellResponse();
        dto.setId(s.getId());
        dto.setName(t.text(SpellText::getName));
        dto.setAlternateName(t.otherText(SpellText::getName));
        dto.setSchoolCode(s.getSchool().getCode());
        dto.setSchoolName(s.getSchool().name(lang));
        if (s.getSubschool() != null) {
            dto.setSubschoolId(s.getSubschool().getId());
            dto.setSubschoolCode(s.getSubschool().getCode());
            dto.setSubschoolName(s.getSubschool().name(lang));
        }
        dto.setCastingTime(t.text(SpellText::getCastingTime));
        dto.setRangeText(t.text(SpellText::getRangeText));
        dto.setAreaText(t.text(SpellText::getAreaText));
        dto.setDurationText(t.text(SpellText::getDurationText));
        dto.setSavingThrow(t.text(SpellText::getSavingThrow));
        dto.setTarget(t.text(SpellText::getTarget));
        dto.setSpellResistance(s.isSpellResistance());
        dto.setComponentsV(s.isComponentsV());
        dto.setComponentsS(s.isComponentsS());
        dto.setComponentsM(s.isComponentsM());
        dto.setComponentsF(s.isComponentsF());
        dto.setComponentsDf(s.isComponentsDf());
        dto.setMaterialDesc(t.text(SpellText::getMaterialDesc));
        dto.setFocusDesc(t.text(SpellText::getFocusDesc));
        dto.setDivineFocusDesc(t.text(SpellText::getDivineFocusDesc));
        dto.setSource(t.text(SpellText::getSource));
        dto.setSummary(summaryOf(t));
        dto.setDescription(t.text(SpellText::getDescription));
        dto.setOwnerUserId(s.getOwner() != null ? s.getOwner().getId() : null);
        dto.setClassLevels(toLevelMap(levels));
        dto.setContentLocale(t.locale());
        dto.setAvailableLocales(Localized.available(s.getTranslations(), SpellText::getName));
        return dto;
    }

    public SpellListItem toListItem(Spell s, List<SpellClassLevel> levels, String lang) {
        Localized<SpellText> t = Localized.of(s.getTranslations(), lang);
        SpellListItem dto = new SpellListItem();
        dto.setId(s.getId());
        dto.setName(t.text(SpellText::getName));
        dto.setAlternateName(t.otherText(SpellText::getName));
        dto.setSchoolCode(s.getSchool().getCode());
        dto.setSchoolName(s.getSchool().name(lang));
        if (s.getSubschool() != null) {
            dto.setSubschoolId(s.getSubschool().getId());
            dto.setSubschoolCode(s.getSubschool().getCode());
            dto.setSubschoolName(s.getSubschool().name(lang));
        }
        dto.setSummary(summaryOf(t));
        dto.setTarget(t.text(SpellText::getTarget));
        dto.setOwnerUserId(s.getOwner() != null ? s.getOwner().getId() : null);
        dto.setClassLevels(toLevelMap(levels));
        dto.setContentLocale(t.locale());
        dto.setAvailableLocales(Localized.available(s.getTranslations(), SpellText::getName));
        return dto;
    }

    /** Traducciones tal como están guardadas, para cargar un formulario de edición. */
    public Map<String, SpellTextDto> toTextDtos(Spell s) {
        Map<String, SpellTextDto> out = new LinkedHashMap<>();
        s.getTranslations().forEach((lang, t) -> out.put(lang, new SpellTextDto(
                t.getName(), t.getCastingTime(), t.getRangeText(), t.getAreaText(), t.getDurationText(),
                t.getSavingThrow(), t.getTarget(), t.getMaterialDesc(), t.getFocusDesc(),
                t.getDivineFocusDesc(), t.getSummary(), t.getDescription(), t.getSource())));
        return out;
    }

    public static SpellText toText(SpellTextDto d) {
        return SpellText.builder()
                .name(d.getName().trim())
                .castingTime(blankToNull(d.getCastingTime()))
                .rangeText(blankToNull(d.getRangeText()))
                .areaText(blankToNull(d.getAreaText()))
                .durationText(blankToNull(d.getDurationText()))
                .savingThrow(blankToNull(d.getSavingThrow()))
                .target(blankToNull(d.getTarget()))
                .materialDesc(blankToNull(d.getMaterialDesc()))
                .focusDesc(blankToNull(d.getFocusDesc()))
                .divineFocusDesc(blankToNull(d.getDivineFocusDesc()))
                .summary(blankToNull(d.getSummary()))
                .description(blankToNull(d.getDescription()))
                .source(blankToNull(d.getSource()))
                .build();
    }

    /** Usa el resumen cargado; si no hay, toma el comienzo de la descripción. */
    private static String summaryOf(Localized<SpellText> t) {
        String summary = t.text(SpellText::getSummary);
        if (summary != null) return summary;
        String d = t.text(SpellText::getDescription);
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
