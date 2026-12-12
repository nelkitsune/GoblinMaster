# Importador del contenido oficial

Genera `src/main/resources/seed/official-content.json.gz` (conjuros, dotes y reglas en español e inglés) y `seed/ATTRIBUTION.md`.

| Idioma | Fuente | Commit fijado |
|---|---|---|
| Inglés | [Sistema PF1 de Foundry VTT](https://gitlab.com/foundryvtt_pathfinder1e/foundryvtt-pathfinder1), `packs/*.yaml` | `5cd54dd8d500d1921b198717f47012bb1f138ae3` |
| Español | [pf1e-es](https://gitlab.com/lecuay-fvtt/pathfinder-1e/foundryvtt-pf1e-es), `lang/es/*.json` (Babele) | `fee65139f36b12b243863ee5889d1b4fa2657181` |

Las dos fuentes son GPLv3 y el texto del juego es OGL 1.0a. Las entradas se unen por el `_id` de Foundry. **Solo se exporta lo que tiene descripción en español**: hoy son 1683 conjuros, 227 dotes y 151 reglas (una por página de los journals *Conditions*, *Skills*, *Magical Weapon Abilities* y *Magical Armor and Shield Abilities*).

## Uso

```bash
cd GoblinMaster/tools/content-import
pip install -r requirements.txt
python import_foundry.py            # descarga las fuentes en .cache/ y escribe en src/main/resources/seed
```

Con copias locales: `python import_foundry.py --en <repo PF1> --es <pf1e-es>/lang/es`.

Para cargarlo en la base, arrancá el backend con `--import-official`:

```bash
cd GoblinMaster
./mvnw spring-boot:run -Dspring-boot.run.arguments=--import-official
```

Cada registro se busca por `external_id`: si existe se actualiza y si no se crea, así que podés repetirlo sin duplicar nada. No toca el contenido casero. Tarda unos 25 segundos.

## Créditos de la OGL (sección 15)

`build_section15.py` arma la sección 15 de la OGL con los libros que usa la importación:

1. Lee el `source` en inglés de conjuros y dotes de `official-content.json.gz` (124 libros).
2. Descarga una vez la [página de licencias de Archives of Nethys](https://aonprd.com/Licenses.aspx) a `.cache/aon/` y toma las líneas de crédito de cada libro: las suyas y las que hereda. Los nombres que no coinciden se resuelven con `ALIASES`.
3. Escribe el bloque entre `<!-- seccion15:inicio -->` y `<!-- seccion15:fin -->` en `globinMasterFront/content/legal/es/licencias.md` y en `seed/ATTRIBUTION.md`. Los libros sin aviso quedan como `[COMPLETAR]`.

```bash
python build_section15.py            # actualiza los dos archivos
python build_section15.py --check    # solo informa entradas y libros sin aviso
```

`import_foundry.py` lo llama al terminar; si falla (por ejemplo, sin conexión), avisa y deja los créditos como estaban.

## Qué hace con los datos

- **Conjuros:** escuela, subescuela, componentes, resistencia a conjuros y nivel por clase salen de los datos estructurados. En español, el tiempo de lanzamiento, el alcance, la duración y la salvación se generan con tablas de equivalencias. Los textos que no se pueden traducir con seguridad quedan vacíos, y la API muestra el inglés como respaldo.
- **Dotes:** la descripción se separa por sus encabezados (Prerrequisitos, Beneficio, Normal, Especial). Los prerrequisitos simples (característica, ataque base, nivel de lanzador, rangos, otras dotes importadas) se cargan además como grupos estructurados.
- **HTML:** se convierte a texto plano con párrafos. Los enlaces de Foundry (`@UUID[...]{Etiqueta}`, `@Condition[...]`, `@Skill[...]`) se reemplazan por su nombre.

Para actualizar las fuentes, cambiá `EN_COMMIT` y `ES_COMMIT` en el script.
