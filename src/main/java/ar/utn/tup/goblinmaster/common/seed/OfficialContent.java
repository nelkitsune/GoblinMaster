package ar.utn.tup.goblinmaster.common.seed;

import ar.utn.tup.goblinmaster.feats.entity.FeatText;
import ar.utn.tup.goblinmaster.feats.entity.PrereqCondition.PrereqKind;
import ar.utn.tup.goblinmaster.magic.entity.SpellText;
import ar.utn.tup.goblinmaster.rules.RuleText;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;
import java.util.Map;

/**
 * Formato de {@code seed/official-content.json.gz}, que genera
 * {@code tools/content-import/import_foundry.py}. Los textos de cada idioma usan los mismos
 * nombres de campo que las entidades ({@link SpellText}, {@link FeatText}, {@link RuleText}).
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record OfficialContent(int format, String generatedAt, List<SpellData> spells,
                              List<FeatData> feats, List<RuleData> rules) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record SpellData(String externalId, String school, String subschool, Components components,
                            boolean spellResistance, Map<String, Integer> classLevels,
                            Map<String, SpellText> translations) {}

    public record Components(boolean verbal, boolean somatic, boolean material, boolean focus,
                             boolean divineFocus) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record FeatData(String externalId, String code, String tipo, List<GroupData> prereqGroups,
                           Map<String, FeatText> translations) {}

    public record GroupData(int groupIndex, List<ConditionData> conditions) {}

    /** {@code featExternalId} apunta a otra dote del mismo archivo. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ConditionData(PrereqKind kind, String target, Integer intValue, String featExternalId) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record RuleData(String externalId, Map<String, RuleText> translations) {}
}
