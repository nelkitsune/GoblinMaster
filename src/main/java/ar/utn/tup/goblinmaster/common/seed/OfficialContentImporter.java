package ar.utn.tup.goblinmaster.common.seed;

import ar.utn.tup.goblinmaster.common.seed.OfficialContent.ConditionData;
import ar.utn.tup.goblinmaster.common.seed.OfficialContent.FeatData;
import ar.utn.tup.goblinmaster.common.seed.OfficialContent.GroupData;
import ar.utn.tup.goblinmaster.common.seed.OfficialContent.RuleData;
import ar.utn.tup.goblinmaster.common.seed.OfficialContent.SpellData;
import ar.utn.tup.goblinmaster.feats.entity.Feats;
import ar.utn.tup.goblinmaster.feats.entity.PrereqCondition;
import ar.utn.tup.goblinmaster.feats.entity.PrereqGroup;
import ar.utn.tup.goblinmaster.feats.repository.FeatsRepository;
import ar.utn.tup.goblinmaster.magic.entity.Spell;
import ar.utn.tup.goblinmaster.magic.entity.SpellClass;
import ar.utn.tup.goblinmaster.magic.entity.SpellClassLevel;
import ar.utn.tup.goblinmaster.magic.entity.SpellClassLevelId;
import ar.utn.tup.goblinmaster.magic.entity.SpellSchool;
import ar.utn.tup.goblinmaster.magic.entity.SpellSubschool;
import ar.utn.tup.goblinmaster.magic.repository.SpellClassLevelRepository;
import ar.utn.tup.goblinmaster.magic.repository.SpellClassRepository;
import ar.utn.tup.goblinmaster.magic.repository.SpellRepository;
import ar.utn.tup.goblinmaster.magic.repository.SpellSchoolRepository;
import ar.utn.tup.goblinmaster.magic.repository.SpellSubschoolRepository;
import ar.utn.tup.goblinmaster.rules.Rule;
import ar.utn.tup.goblinmaster.rules.RuleRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.zip.GZIPInputStream;

/**
 * Carga el contenido oficial (conjuros, dotes y reglas, en español e inglés) desde
 * {@code seed/official-content.json.gz}.
 * <p>
 * Solo corre si la aplicación arranca con {@code --import-official}:
 * <pre>./mvnw spring-boot:run -Dspring-boot.run.arguments=--import-official</pre>
 * Con {@code --exit-after-import} además cierra la aplicación al terminar (código 0), para
 * correrlo como tarea puntual en producción:
 * <pre>docker compose run --rm api --import-official --exit-after-import</pre>
 * Cada registro se busca por {@code external_id}: si existe se actualiza y si no se crea, así que
 * se puede volver a correr sin duplicar nada. No toca el contenido casero de los usuarios.
 */
@Component
public class OfficialContentImporter implements ApplicationRunner {

    public static final String OPTION = "import-official";
    public static final String EXIT_OPTION = "exit-after-import";
    static final String RESOURCE = "seed/official-content.json.gz";
    private static final int CHUNK = 200;
    private static final Logger log = LoggerFactory.getLogger(OfficialContentImporter.class);

    private final ObjectMapper mapper;
    private final TransactionTemplate tx;
    private final EntityManager em;
    private final SpellRepository spells;
    private final SpellSchoolRepository schools;
    private final SpellSubschoolRepository subschools;
    private final SpellClassRepository classes;
    private final SpellClassLevelRepository classLevels;
    private final FeatsRepository feats;
    private final RuleRepository rules;
    /** Para cerrar la aplicación con --exit-after-import (inyección por setter: no cambia el constructor). */
    private org.springframework.context.ApplicationContext context;

    @org.springframework.beans.factory.annotation.Autowired
    void setApplicationContext(org.springframework.context.ApplicationContext context) {
        this.context = context;
    }

    public OfficialContentImporter(ObjectMapper mapper, TransactionTemplate tx, EntityManager em,
                                   SpellRepository spells, SpellSchoolRepository schools,
                                   SpellSubschoolRepository subschools, SpellClassRepository classes,
                                   SpellClassLevelRepository classLevels, FeatsRepository feats,
                                   RuleRepository rules) {
        this.mapper = mapper;
        this.tx = tx;
        this.em = em;
        this.spells = spells;
        this.schools = schools;
        this.subschools = subschools;
        this.classes = classes;
        this.classLevels = classLevels;
        this.feats = feats;
        this.rules = rules;
    }

    @Override
    public void run(ApplicationArguments args) throws IOException {
        if (!args.containsOption(OPTION)) return;
        OfficialContent content = read();
        log.info("Importando contenido oficial generado el {}", content.generatedAt());
        long start = System.currentTimeMillis();
        int s = importSpells(content.spells());
        int f = importFeats(content.feats());
        int r = importRules(content.rules());
        log.info("Contenido oficial importado en {} s: {} conjuros, {} dotes, {} reglas",
                (System.currentTimeMillis() - start) / 1000, s, f, r);
        if (args.containsOption(EXIT_OPTION) && context != null) {
            // Si la importación falla, la excepción ya corta el arranque con un código distinto de 0.
            System.exit(org.springframework.boot.SpringApplication.exit(context, () -> 0));
        }
    }

    OfficialContent read() throws IOException {
        try (InputStream in = new GZIPInputStream(new ClassPathResource(RESOURCE).getInputStream())) {
            return mapper.readValue(in, OfficialContent.class);
        }
    }

    // ---------- Conjuros ----------

    int importSpells(List<SpellData> data) {
        if (data == null) return 0;
        Map<String, Long> schoolIds = schools.findAll().stream()
                .collect(Collectors.toMap(SpellSchool::getCode, SpellSchool::getId));
        Map<String, Long> subschoolIds = subschools.findAll().stream()
                .collect(Collectors.toMap(SpellSubschool::getCode, SpellSubschool::getId));
        Map<String, Long> classIds = classes.findAll().stream()
                .collect(Collectors.toMap(SpellClass::getCode, SpellClass::getId));

        for (List<SpellData> chunk : chunks(data)) {
            tx.executeWithoutResult(status -> {
                for (SpellData d : chunk) {
                    Long schoolId = require(schoolIds, d.school(), "escuela", d.externalId());
                    Spell spell = spells.findByExternalId(d.externalId()).orElseGet(Spell::new);
                    spell.setExternalId(d.externalId());
                    spell.setOwner(null);
                    spell.setSchool(em.getReference(SpellSchool.class, schoolId));
                    spell.setSubschool(d.subschool() == null ? null
                            : em.getReference(SpellSubschool.class, require(subschoolIds, d.subschool(), "subescuela", d.externalId())));
                    spell.setSpellResistance(d.spellResistance());
                    spell.setComponentsV(d.components().verbal());
                    spell.setComponentsS(d.components().somatic());
                    spell.setComponentsM(d.components().material());
                    spell.setComponentsF(d.components().focus());
                    spell.setComponentsDf(d.components().divineFocus());
                    replace(spell.getTranslations(), d.translations());
                    spell = spells.save(spell);

                    classLevels.deleteBySpellId(spell.getId());
                    for (Map.Entry<String, Integer> e : d.classLevels().entrySet()) {
                        Long classId = require(classIds, e.getKey(), "clase", d.externalId());
                        SpellClassLevel rel = new SpellClassLevel();
                        rel.setId(new SpellClassLevelId(spell.getId(), classId));
                        rel.setSpell(spell);
                        rel.setSpellClass(em.getReference(SpellClass.class, classId));
                        rel.setLevel(e.getValue());
                        em.persist(rel);
                    }
                }
                em.flush();
                em.clear();
            });
        }
        return data.size();
    }

    // ---------- Dotes ----------

    int importFeats(List<FeatData> data) {
        if (data == null) return 0;
        // Primera pasada: datos y textos. La segunda arma los prerrequisitos, que pueden
        // apuntar a cualquier otra dote del archivo.
        Map<String, Long> ids = new HashMap<>();
        for (List<FeatData> chunk : chunks(data)) {
            tx.executeWithoutResult(status -> {
                for (FeatData d : chunk) {
                    Feats feat = feats.findByExternalId(d.externalId()).orElseGet(Feats::new);
                    feat.setExternalId(d.externalId());
                    feat.setOwner(null);
                    feat.setCode(d.code());
                    feat.setTipo(d.tipo() == null ? Feats.Tipo.GENERAL : Feats.Tipo.valueOf(d.tipo()));
                    replace(feat.getTranslations(), d.translations());
                    ids.put(d.externalId(), feats.save(feat).getId());
                }
                em.flush();
                em.clear();
            });
        }
        for (List<FeatData> chunk : chunks(data)) {
            tx.executeWithoutResult(status -> {
                for (FeatData d : chunk) {
                    Feats feat = feats.findById(ids.get(d.externalId())).orElseThrow();
                    // orphanRemoval exige conservar la misma colección: se vacía y se vuelve a llenar.
                    feat.getPrereqGroups().clear();
                    em.flush();
                    feat.getPrereqGroups().addAll(groups(feat, d.prereqGroups(), ids));
                }
                em.flush();
                em.clear();
            });
        }
        return data.size();
    }

    private static Set<PrereqGroup> groups(Feats feat, List<GroupData> data, Map<String, Long> featIds) {
        Set<PrereqGroup> out = new HashSet<>();
        if (data == null) return out;
        for (GroupData g : data) {
            PrereqGroup group = new PrereqGroup();
            group.setFeat(feat);
            group.setGroupIndex(g.groupIndex());
            group.setConditions(new HashSet<>());
            for (ConditionData c : g.conditions()) {
                PrereqCondition cond = new PrereqCondition();
                cond.setGroup(group);
                cond.setKind(c.kind());
                cond.setTarget(c.target());
                cond.setIntValue(c.intValue());
                cond.setFeatId(c.featExternalId() == null ? null : featIds.get(c.featExternalId()));
                group.getConditions().add(cond);
            }
            out.add(group);
        }
        return out;
    }

    // ---------- Reglas ----------

    int importRules(List<RuleData> data) {
        if (data == null) return 0;
        for (List<RuleData> chunk : chunks(data)) {
            tx.executeWithoutResult(status -> {
                for (RuleData d : chunk) {
                    Rule rule = rules.findByExternalId(d.externalId()).orElseGet(Rule::new);
                    rule.setExternalId(d.externalId());
                    rule.setOwner(null);
                    replace(rule.getTranslations(), d.translations());
                    rules.save(rule);
                }
                em.flush();
                em.clear();
            });
        }
        return data.size();
    }

    // ---------- helpers ----------

    /** Deja en {@code target} exactamente los idiomas de {@code source}. */
    static <T> void replace(Map<String, T> target, Map<String, T> source) {
        target.keySet().retainAll(source.keySet());
        target.putAll(source);
    }

    private static Long require(Map<String, Long> ids, String code, String what, String externalId) {
        Long id = ids.get(code);
        if (id == null) {
            throw new IllegalStateException("No existe la " + what + " " + code + " (conjuro " + externalId + ")");
        }
        return id;
    }

    private static <T> List<List<T>> chunks(List<T> list) {
        Function<Integer, List<T>> slice = i -> list.subList(i, Math.min(i + CHUNK, list.size()));
        return java.util.stream.IntStream.iterate(0, i -> i < list.size(), i -> i + CHUNK)
                .boxed().map(slice).toList();
    }
}
