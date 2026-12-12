# Official content importer

Builds `src/main/resources/seed/official-content.json.gz` (spells, feats and rules in Spanish and English) and `seed/ATTRIBUTION.md`.

| Language | Source | Pinned commit |
|---|---|---|
| English | [Foundry VTT PF1 system](https://gitlab.com/foundryvtt_pathfinder1e/foundryvtt-pathfinder1), `packs/*.yaml` | `5cd54dd8d500d1921b198717f47012bb1f138ae3` |
| Spanish | [pf1e-es](https://gitlab.com/lecuay-fvtt/pathfinder-1e/foundryvtt-pf1e-es), `lang/es/*.json` (Babele) | `fee65139f36b12b243863ee5889d1b4fa2657181` |

Both sources are GPLv3 and the game text is OGL 1.0a. Entries are joined by Foundry `_id`. **Only entries with a Spanish description are exported**: currently 1683 spells, 227 feats and 151 rules (one per page of the *Conditions*, *Skills*, *Magical Weapon Abilities* and *Magical Armor and Shield Abilities* journals).

## Usage

```bash
cd GoblinMaster/tools/content-import
pip install -r requirements.txt
python import_foundry.py            # downloads the sources into .cache/ and writes to src/main/resources/seed
```

With local copies: `python import_foundry.py --en <PF1 repo> --es <pf1e-es>/lang/es`.

To load it into the database, start the backend with `--import-official`:

```bash
cd GoblinMaster
./mvnw spring-boot:run -Dspring-boot.run.arguments=--import-official
```

Records are matched by `external_id` (updated if present, created otherwise), so it is safe to run again. Homebrew content is not touched. It takes about 25 seconds.

## OGL credits (section 15)

`build_section15.py` builds OGL section 15 from the books the import uses:

1. It reads the English `source` of spells and feats from `official-content.json.gz` (124 books).
2. It downloads the [Archives of Nethys licenses page](https://aonprd.com/Licenses.aspx) once into `.cache/aon/` and takes each book's credit lines: its own and the ones it inherits. Names that don't match are resolved with `ALIASES`.
3. It writes the block between `<!-- seccion15:inicio -->` and `<!-- seccion15:fin -->` in `globinMasterFront/content/legal/es/licencias.md` and in `seed/ATTRIBUTION.md`. Books with no notice are left as `[COMPLETAR]`.

```bash
python build_section15.py            # updates both files
python build_section15.py --check    # only reports entries and books with no notice
```

`import_foundry.py` calls it at the end; if it fails (for example, offline), it warns and leaves the credits as they were.

## How the data is mapped

- **Spells:** school, subschool, components, spell resistance and class levels come from structured data. Spanish casting time, range, duration and saving throw are generated from lookup tables. Text that can't be translated reliably is left empty and the API falls back to English.
- **Feats:** the description is split by its headings (Prerequisites, Benefit, Normal, Special). Simple prerequisites (ability score, BAB, caster level, ranks, other imported feats) are also stored as structured groups.
- **HTML:** converted to plain text with paragraphs. Foundry links (`@UUID[...]{Label}`, `@Condition[...]`, `@Skill[...]`) are replaced by their names.

To update the sources, change `EN_COMMIT` and `ES_COMMIT` in the script.
