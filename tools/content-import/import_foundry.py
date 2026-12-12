"""Genera el contenido oficial bilingüe (ES/EN) de Goblin Master a partir de Foundry VTT.

Fuentes (fijadas a un commit para que el resultado sea reproducible):
  - Inglés: sistema PF1 de Foundry VTT, carpeta packs/ (YAML, un archivo por documento).
  - Español: módulo pf1e-es, carpeta lang/es/ (JSON en formato Babele, con las mismas claves
    _id que el inglés).
Las dos son GPLv3; el texto del juego es Open Game Content (OGL 1.0a).

Solo se exporta el contenido que ya tiene traducción al español (descripción en español).

Uso:
  python import_foundry.py                      # descarga las fuentes en ./.cache
  python import_foundry.py --en DIR --es DIR    # usa copias locales
Salida (por defecto en ../../src/main/resources/seed):
  official-content.json.gz   conjuros, dotes y reglas, con sus textos en es y en
  ATTRIBUTION.md             licencia OGL (sección 15) y créditos
"""
from __future__ import annotations

import argparse
import collections
import glob
import gzip
import html
import io
import json
import os
import re
import sys
import tarfile
import urllib.request
from datetime import datetime, timezone

import yaml

EN_PROJECT = 16774935  # gitlab.com/foundryvtt_pathfinder1e/foundryvtt-pathfinder1
EN_COMMIT = "5cd54dd8d500d1921b198717f47012bb1f138ae3"
ES_PROJECT = 50750303  # gitlab.com/lecuay-fvtt/pathfinder-1e/foundryvtt-pf1e-es
ES_COMMIT = "fee65139f36b12b243863ee5889d1b4fa2657181"

HERE = os.path.dirname(os.path.abspath(__file__))
DEFAULT_OUT = os.path.normpath(os.path.join(HERE, "..", "..", "src", "main", "resources", "seed"))

# --------------------------------------------------------------------------------------
# Descarga
# --------------------------------------------------------------------------------------


def download(project: int, commit: str, path: str, dest: str) -> str:
    """Descarga y extrae `path` del repositorio en `dest`. Devuelve la carpeta raíz extraída."""
    marker = os.path.join(dest, f".done-{commit}")
    if not os.path.exists(marker):
        os.makedirs(dest, exist_ok=True)
        url = (f"https://gitlab.com/api/v4/projects/{project}/repository/archive.tar.gz"
               f"?sha={commit}&path={path}")
        print(f"Descargando {url}", file=sys.stderr)
        req = urllib.request.Request(url, headers={"User-Agent": "content-import"})
        with urllib.request.urlopen(req, timeout=300) as r:
            data = r.read()
        with tarfile.open(fileobj=io.BytesIO(data), mode="r:gz") as tar:
            tar.extractall(dest, filter="data")
        open(marker, "w").close()
    roots = [d for d in glob.glob(os.path.join(dest, "*")) if os.path.isdir(d)]
    if len(roots) != 1:
        raise SystemExit(f"Estructura inesperada en {dest}")
    return roots[0]


# --------------------------------------------------------------------------------------
# HTML y enlaces de Foundry -> texto plano
# --------------------------------------------------------------------------------------

SKILLS = {  # abreviatura de Foundry -> (en, es)
    "acr": ("Acrobatics", "Acrobacias"), "apr": ("Appraise", "Tasación"), "art": ("Artistry", "Arte"),
    "blf": ("Bluff", "Engañar"), "clm": ("Climb", "Trepar"), "crf": ("Craft", "Artesanía"),
    "dip": ("Diplomacy", "Diplomacia"), "dev": ("Disable Device", "Inutilizar mecanismo"),
    "dis": ("Disguise", "Disfrazarse"), "esc": ("Escape Artist", "Escapismo"), "fly": ("Fly", "Volar"),
    "han": ("Handle Animal", "Trato con animales"), "hea": ("Heal", "Sanar"),
    "int": ("Intimidate", "Intimidar"), "kar": ("Knowledge (arcana)", "Conocimiento (arcano)"),
    "kdu": ("Knowledge (dungeoneering)", "Conocimiento (dungeons)"),
    "ken": ("Knowledge (engineering)", "Conocimiento (ingeniería)"),
    "kge": ("Knowledge (geography)", "Conocimiento (geografía)"),
    "khi": ("Knowledge (history)", "Conocimiento (historia)"),
    "klo": ("Knowledge (local)", "Conocimiento (local)"), "kna": ("Knowledge (nature)", "Conocimiento (naturaleza)"),
    "kno": ("Knowledge (nobility)", "Conocimiento (nobleza)"), "kpl": ("Knowledge (planes)", "Conocimiento (los planos)"),
    "kre": ("Knowledge (religion)", "Conocimiento (religión)"), "lin": ("Linguistics", "Lingüística"),
    "lor": ("Lore", "Saber"), "per": ("Perception", "Percepción"), "prf": ("Perform", "Interpretar"),
    "pro": ("Profession", "Profesión"), "rid": ("Ride", "Montar"), "sen": ("Sense Motive", "Averiguar intenciones"),
    "slt": ("Sleight of Hand", "Juego de manos"), "spl": ("Spellcraft", "Conocimiento de conjuros"),
    "ste": ("Stealth", "Sigilo"), "sur": ("Survival", "Supervivencia"), "swm": ("Swim", "Nadar"),
    "umd": ("Use Magic Device", "Usar objeto mágico"),
}


class Names:
    """Nombres por _id de Foundry, en los dos idiomas, para resolver enlaces sin etiqueta."""

    def __init__(self):
        self.by_id: dict[str, dict[str, str]] = collections.defaultdict(dict)
        self.conditions: dict[str, dict[str, str]] = {}

    def name(self, doc_id: str, lang: str) -> str | None:
        n = self.by_id.get(doc_id, {})
        return n.get(lang) or n.get("en")


LINK_RE = re.compile(r"@(\w+)\[([^\]]*)\](?:\{([^}]*)\})?")
ROLL_RE = re.compile(r"\[\[/?(?:r|roll|br)?\s*([^\]]*?)\]\]")


def resolve_links(text: str, lang: str, names: Names) -> str:
    def repl(m: re.Match) -> str:
        kind, target, label = m.group(1), m.group(2), m.group(3)
        if label:
            return label
        if kind == "Condition":
            cid = target.split(";")[0].strip().lower()
            return names.conditions.get(cid, {}).get(lang) or cid
        if kind == "Skill":
            abbr = target.split(";")[0].split(".")[0].strip().lower()
            return SKILLS.get(abbr, (abbr, abbr))[0 if lang == "en" else 1]
        if kind in ("UUID", "Compendium"):
            last = target.split(".")[-1]
            return names.name(last, lang) or ""
        return target.split(";")[0]

    text = LINK_RE.sub(repl, text)
    # Tiradas en línea: [[/r 1d6]] -> 1d6 ; [[1d6]]{texto} -> texto
    text = re.sub(r"\[\[[^\]]*\]\]\{([^}]*)\}", r"\1", text)
    text = ROLL_RE.sub(lambda m: m.group(1).strip(), text)
    return text


BLOCK_END = re.compile(r"</(p|div|h[1-6]|li|tr|blockquote|table|ul|ol)>", re.I)


def html_to_text(raw: str | None, lang: str, names: Names) -> str | None:
    """HTML de Foundry -> texto plano con párrafos separados por una línea en blanco."""
    if not raw:
        return None
    s = resolve_links(raw, lang, names)
    s = re.sub(r"<br\s*/?>", "\n", s, flags=re.I)
    s = re.sub(r"</t[dh]>\s*", " | ", s, flags=re.I)
    s = re.sub(r"<li[^>]*>", "• ", s, flags=re.I)
    s = re.sub(r"</tr>", "\n", s, flags=re.I)
    s = BLOCK_END.sub("\n\n", s)
    s = re.sub(r"<[^>]+>", "", s)
    s = html.unescape(s).replace(" ", " ")
    lines = [re.sub(r"[ \t]+", " ", ln).strip(" |") .strip() for ln in s.split("\n")]
    out, blank = [], False
    for ln in lines:
        if not ln:
            blank = bool(out)
            continue
        if blank:
            out.append("")
        out.append(ln)
        blank = False
    text = "\n".join(out).strip()
    return text or None


def first_sentence(text: str | None, limit: int = 250) -> str | None:
    if not text:
        return None
    para = text.split("\n")[0]
    m = re.match(r"(.+?[.!?])(\s+[A-ZÁÉÍÓÚÑ¿¡]|$)", para)
    s = m.group(1) if m else para
    if len(s) > limit:
        s = s[: limit - 1].rsplit(" ", 1)[0] + "…"
    return s


def cut(s: str | None, n: int) -> str | None:
    if s is None:
        return None
    s = s.strip()
    if not s:
        return None
    return s if len(s) <= n else s[: n - 1].rstrip() + "…"


# --------------------------------------------------------------------------------------
# Libros
# --------------------------------------------------------------------------------------

BOOKS_ES = {
    "PZO1110": "Reglas básicas",
    "PZO1111": "Bestiario",
    "PZO1112": "Bestiario",
    "PZO1115": "Guía del jugador avanzada",
    "PZO1117": "Magia definitiva",
    "PZO1118": "Combate definitivo",
    "PZO1121": "Equipo definitivo",
    "PZO1129": "Guía de clases avanzada",
}


def load_books(en_root: str) -> dict[str, str]:
    path = os.path.join(en_root, "module", "registry", "sources.mjs")
    books = {}
    if os.path.exists(path):
        src = open(path, encoding="utf-8").read()
        for m in re.finditer(r'(PZO\w+):\s*\{\s*name:\s*"((?:[^"\\]|\\.)*)"', src):
            books[m.group(1)] = m.group(2).replace('\\"', '"')
    return books


def source_text(sources, lang: str, books: dict[str, str]) -> str | None:
    parts = []
    for src in sources or []:
        sid = src.get("id")
        if not sid:
            continue
        name = (BOOKS_ES.get(sid) if lang == "es" else None) or books.get(sid) or sid
        pages = src.get("pages")
        if pages:
            name += (" pág. " if lang == "es" else " p. ") + str(pages)
        parts.append(name)
    return cut("; ".join(parts), 255)


# --------------------------------------------------------------------------------------
# Conjuros
# --------------------------------------------------------------------------------------

SCHOOLS = {"abj": "ABJURATION", "con": "CONJURATION", "div": "DIVINATION", "enc": "ENCHANTMENT",
           "evo": "EVOCATION", "ill": "ILLUSION", "nec": "NECROMANCY", "trs": "TRANSMUTATION",
           "uni": "UNIVERSAL"}
SUBSCHOOLS = {"scrying": "SCRYING", "calling": "CALLING", "creation": "CREATION", "healing": "HEALING",
              "summoning": "SUMMONING", "teleportation": "TELEPORTATION", "charm": "CHARM",
              "compulsion": "COMPULSION", "figment": "FIGMENT", "glamer": "GLAMER", "pattern": "PATTERN",
              "phantasm": "PHANTASM", "shadow": "SHADOW", "polymorph": "POLYMORPH"}
CLASSES = {"summonerUnchained": "SUMMONER_UNCHAINED"}  # el resto: upper()

ACTIVATION = {  # tipo -> (en singular, en plural, es singular, es plural)
    "standard": ("standard action", "standard actions", "acción estándar", "acciones estándar"),
    "full": ("full-round action", "full-round actions", "acción de asalto completo", "acciones de asalto completo"),
    "swift": ("swift action", "swift actions", "acción rápida", "acciones rápidas"),
    "immediate": ("immediate action", "immediate actions", "acción inmediata", "acciones inmediatas"),
    "move": ("move action", "move actions", "acción de movimiento", "acciones de movimiento"),
    "free": ("free action", "free actions", "acción gratuita", "acciones gratuitas"),
    "round": ("round", "rounds", "asalto", "asaltos"),
    "minute": ("minute", "minutes", "minuto", "minutos"),
    "hour": ("hour", "hours", "hora", "horas"),
    "day": ("day", "days", "día", "días"),
}
UNITS = {
    "round": ("round", "rounds", "asalto", "asaltos"),
    "minute": ("minute", "minutes", "minuto", "minutos"),
    "hour": ("hour", "hours", "hora", "horas"),
    "day": ("day", "days", "día", "días"),
    "week": ("week", "weeks", "semana", "semanas"),
    "month": ("month", "months", "mes", "meses"),
    "year": ("year", "years", "año", "años"),
}

# Frases frecuentes en inglés -> español (duraciones, salvaciones, objetivos, áreas).
# Se aplican de la más larga a la más corta, sin distinguir mayúsculas.
PHRASES_ES = {
    "see text": "ver texto", "see below": "ver más abajo", "instantaneous": "instantánea",
    "permanent": "permanente", "until discharged": "hasta descargarse", "concentration": "concentración",
    "up to": "hasta", "round/level": "asalto/nivel", "rounds/level": "asaltos/nivel",
    "minute/level": "minuto/nivel", "minutes/level": "minutos/nivel", "hour/level": "hora/nivel",
    "hours/level": "horas/nivel", "day/level": "día/nivel", "days/level": "días/nivel",
    "round": "asalto", "rounds": "asaltos", "minute": "minuto", "minutes": "minutos", "hour": "hora",
    "hours": "horas", "day": "día", "days": "días", "level": "nivel", "levels": "niveles",
    "or": "o", "and": "y", "plus": "más",
    "will": "Voluntad", "fortitude": "Fortaleza", "reflex": "Reflejos", "negates": "niega",
    "half": "mitad", "partial": "parcial", "disbelief": "incredulidad", "harmless": "inofensivo",
    "object": "objeto", "none": "ninguna", "if interacted with": "si se interactúa con él",
    "you": "tú", "creature touched": "criatura tocada", "creatures touched": "criaturas tocadas",
    "one creature": "una criatura", "one living creature": "una criatura viva",
    "living creature touched": "criatura viva tocada", "object touched": "objeto tocado",
    "creature or object touched": "criatura u objeto tocado", "one creature or object": "una criatura u objeto",
    "one humanoid creature": "una criatura humanoide",
    "one creature/level, no two of which can be more than 30 ft. apart":
        "una criatura/nivel, de las cuales no puede haber dos separadas más de 30 pies",
    "cone-shaped emanation": "emanación en forma de cono", "cone-shaped burst": "estallido en forma de cono",
    "one summoned creature": "una criatura convocada", "one symbol": "un símbolo", "ray": "rayo",
    "magical sensor": "sensor mágico", "burst": "estallido", "spread": "dispersión", "emanation": "emanación",
    "radius": "radio", "centered on you": "centrada en ti", "line": "línea", "cylinder": "cilindro",
    "ft.": "pies", "high": "de alto", "touched": "tocada", "creatures": "criaturas", "creature": "criatura",
}
_PHRASE_RE = re.compile(
    r"(?<![\w])(" + "|".join(re.escape(k) for k in sorted(PHRASES_ES, key=len, reverse=True)) + r")(?![\w])",
    re.I)


def phrase_es(text: str | None) -> str | None:
    """Traducción por frases de los textos cortos y formulaicos de Foundry. Si queda alguna palabra
    en inglés que no reconocemos, devuelve None: el inglés se muestra como respaldo."""
    if not text:
        return None
    # "20-ft.-radius spread" -> "dispersión de 20 pies de radio"
    text = re.sub(r"(\d+)-ft\.-radius (burst|spread|emanation)",
                  lambda m: f"{m.group(2)} de {m.group(1)} pies de radio", text)
    out = _PHRASE_RE.sub(lambda m: PHRASES_ES[m.group(1).lower()], text)
    leftover = re.sub(r"\b(de|pies|radio)\b", "", _PHRASE_RE.sub("", text))
    words = re.findall(r"[A-Za-z]{3,}", leftover)
    return None if words else out


def formula(value, lang: str) -> tuple[str, bool]:
    """Fórmula de Foundry ("@cl", "10 * @cl", "1") -> ("10", per_level)."""
    v = str(value).replace(" ", "")
    m = re.fullmatch(r"(?:(\d+)\*)?@cl", v)
    if m:
        return (m.group(1) or "1"), True
    if re.fullmatch(r"\d+", v):
        return v, False
    return str(value), False


def amount(value, unit: str, lang: str) -> str | None:
    words = UNITS.get(unit)
    if not words:
        return None
    n, per_level = formula(value if value not in (None, "") else "1", lang)
    if not re.fullmatch(r"\d+", n):  # texto libre
        return n if lang == "en" else phrase_es(n)
    sing, plur = (words[0], words[1]) if lang == "en" else (words[2], words[3])
    word = sing if n == "1" else plur
    lvl = "level" if lang == "en" else "nivel"
    return f"{n} {word}/{lvl}" if per_level else f"{n} {word}"


def casting_time(act: dict, lang: str) -> str | None:
    a = act.get("activation") or {}
    t = a.get("type")
    if t == "nonaction":
        return "no action" if lang == "en" else "ninguna acción"
    if t == "special":
        return "see text" if lang == "en" else "ver texto"
    words = ACTIVATION.get(t)
    if not words:
        return None
    n = int(a.get("cost") or 1)
    if lang == "en":
        return f"{n} {words[0] if n == 1 else words[1]}"
    return f"{n} {words[2] if n == 1 else words[3]}"


def range_text(act: dict, lang: str) -> str | None:
    r = act.get("range") or {}
    u, v = r.get("units"), r.get("value")
    en = lang == "en"
    fixed = {
        "personal": ("personal", "personal"), "touch": ("touch", "toque"),
        "close": ("close (25 ft. + 5 ft./2 levels)", "corto (25 pies + 5 pies/2 niveles)"),
        "medium": ("medium (100 ft. + 10 ft./level)", "medio (100 pies + 10 pies/nivel)"),
        "long": ("long (400 ft. + 40 ft./level)", "largo (400 pies + 40 pies/nivel)"),
        "unlimited": ("unlimited", "ilimitado"), "seeText": ("see text", "ver texto"),
        "melee": ("melee", "cuerpo a cuerpo"), "reach": ("reach", "alcance"),
    }
    if u in fixed:
        return fixed[u][0 if en else 1]
    if u in ("ft", "mi"):
        n, per_level = formula(v or "0", lang)
        unit = ("ft." if u == "ft" else ("mile" if n == "1" else "miles")) if en else \
               ("pies" if u == "ft" else ("milla" if n == "1" else "millas"))
        if not re.fullmatch(r"\d+", n):
            return None
        return f"{n} {unit}/{'level' if en else 'nivel'}" if per_level else f"{n} {unit}"
    if u == "spec" and v:
        return v if en else phrase_es(v)
    return None


def duration_text(act: dict, lang: str) -> str | None:
    d = act.get("duration") or {}
    u, v = d.get("units"), d.get("value")
    en = lang == "en"
    base = None
    if u == "inst":
        base = "instantaneous" if en else "instantánea"
    elif u == "perm":
        base = "permanent" if en else "permanente"
    elif u == "seeText":
        base = "see text" if en else "ver texto"
    elif u == "spec":
        base = (v if en else phrase_es(v)) if v else None
    elif u in UNITS:
        base = amount(v, u, lang)
    if base is None and u not in (None, ""):
        return None
    if d.get("concentration"):
        conc = "concentration" if en else "concentración"
        base = f"{conc}, {'up to' if en else 'hasta'} {base}" if base else conc
    if base and d.get("dismiss"):
        base += " (D)"
    return base


SAVE_TYPES = {"will": ("Will", "Voluntad"), "fort": ("Fortitude", "Fortaleza"), "ref": ("Reflex", "Reflejos")}


def save_text(act: dict, lang: str) -> str | None:
    s = act.get("save") or {}
    desc = s.get("description")
    if desc:
        return desc if lang == "en" else phrase_es(desc)
    t = SAVE_TYPES.get(s.get("type"))
    return (t[0] if lang == "en" else t[1]) if t else None


def build_spells(en_root, es_dir, names, books, stats):
    es_entries = json.load(open(os.path.join(es_dir, "pf1.spells.json"), encoding="utf-8"))["entries"]
    out = []
    for f in sorted(glob.glob(os.path.join(en_root, "packs", "spells", "**", "*.yaml"), recursive=True)):
        doc = yaml.safe_load(open(f, encoding="utf-8"))
        sysd = doc.get("system")
        if not sysd:
            continue
        stats["spells.total"] += 1
        es = es_entries.get(doc["_id"]) or {}
        if not es.get("description"):
            stats["spells.skipped_untranslated"] += 1
            continue
        school = SCHOOLS.get(sysd.get("school"))
        if not school:
            stats["spells.skipped_school"] += 1
            continue
        subs = [SUBSCHOOLS[x] for x in (sysd.get("subschool") or []) if x in SUBSCHOOLS]
        levels = {}
        for cls, lvl in ((sysd.get("learnedAt") or {}).get("class") or {}).items():
            levels[CLASSES.get(cls, cls.upper())] = int(lvl)
        if not levels:
            stats["spells.skipped_no_class"] += 1
            continue
        comp = sysd.get("components") or {}
        mats = sysd.get("materials") or {}
        act = next(iter((sysd.get("actions") or {}).values()), {})
        es_act = (es.get("actions") or [{}])[0] if es.get("actions") else {}
        desc_en = html_to_text((sysd.get("description") or {}).get("value"), "en", names)
        desc_es = html_to_text(es["description"], "es", names)
        target_en = (act.get("target") or {}).get("value") or act.get("effect")
        area_en = act.get("area")

        def text(lang):
            en = lang == "en"
            if en:
                target, area = target_en, area_en
                summary = (sysd.get("description") or {}).get("summary") or first_sentence(desc_en)
            else:
                target = es_act.get("target") or (es_act.get("spellEffect") if not (act.get("target") or {}).get("value") else None) \
                    or phrase_es(target_en)
                area = es_act.get("spellArea") or phrase_es(area_en)
                summary = first_sentence(desc_es)
            return {
                "name": cut(doc["name"] if en else es.get("name"), 256),
                "castingTime": cut(casting_time(act, lang), 128),
                "rangeText": cut(range_text(act, lang), 255),
                "areaText": cut(html_to_text(area, lang, names) if area else None, 255),
                "durationText": cut((es_act.get("duration") if not en else None) or duration_text(act, lang), 255),
                "savingThrow": cut(save_text(act, lang), 255),
                "target": cut(html_to_text(target, lang, names) if target else None, 512),
                "materialDesc": cut(html_to_text(mats.get("value") if en else es.get("materials"), lang, names), 1024),
                "focusDesc": cut(html_to_text(mats.get("focus") if en else es.get("materialsFocus"), lang, names), 1024),
                "divineFocusDesc": None,
                "summary": cut(summary, 512),
                "description": desc_en if en else desc_es,
                "source": source_text(sysd.get("sources"), lang, books),
            }

        out.append({
            "externalId": doc["_id"],
            "school": school,
            "subschool": subs[0] if subs else None,
            "components": {
                "verbal": bool(comp.get("verbal")), "somatic": bool(comp.get("somatic")),
                "material": bool(comp.get("material")), "focus": bool(comp.get("focus")),
                "divineFocus": bool(comp.get("divineFocus")),
            },
            # En los YAML de Foundry se omiten los valores por defecto; sr es true por defecto.
            "spellResistance": sysd.get("sr", True) is not False,
            "classLevels": levels,
            "translations": {"es": text("es"), "en": text("en")},
        })
    stats["spells.exported"] = len(out)
    return out


# --------------------------------------------------------------------------------------
# Dotes
# --------------------------------------------------------------------------------------

SECTION_HEADERS = {
    "prerequisites": r"prerequisites?|prerrequisitos?|requisitos?",
    "benefit": r"benefits?|beneficios?",
    "normal": r"normal",
    "special": r"special|especial",
}
_HEADER_RE = re.compile(
    r"^\s*(?:<p[^>]*>)?\s*<(strong|b)>\s*(" + "|".join(f"(?P<{k}>{v})" for k, v in SECTION_HEADERS.items())
    + r")\s*:?\s*</\1>\s*:?\s*", re.I)

TAG_TO_TIPO = [  # en orden de prioridad
    ("Metamagic", "METAMAGICAS"), ("Item Creation", "CREACION_DE_OBJETOS"), ("Critical", "CRITICO"),
    ("Teamwork", "COOPERATIVAS"), ("Grit", "AGALLAS"), ("Style", "ESTILO"), ("Performance", "ARTISTICAS"),
    ("Racial", "RACIAL"), ("Combat", "COMBATE"),
]


def split_paragraphs(raw: str) -> list[str]:
    parts = re.split(r"(?=<p[\s>])", raw or "")
    return [p for p in parts if p.strip()]


def split_feat(raw: str) -> dict[str, str]:
    """Separa el HTML de una dote por sus encabezados (Prerrequisitos, Beneficio, Normal, Especial)."""
    sections: dict[str, list[str]] = collections.defaultdict(list)
    current = "description"
    for p in split_paragraphs(raw):
        m = _HEADER_RE.match(p)
        if m:
            current = next(k for k in SECTION_HEADERS if m.group(k))
            p = "<p>" + p[m.end():]
        sections[current].append(p)
    return {k: "".join(v) for k, v in sections.items()}


ABILITIES = {"str": "STR", "dex": "DEX", "con": "CON", "int": "INT", "wis": "WIS", "cha": "CHA"}
FEAT_LINK = re.compile(r"@UUID\[Compendium\.pf1\.feats\.(?:Item\.)?(\w{16})\](?:\{[^}]*\})?")


def parse_prereqs(raw_html: str | None, known_feats: set[str]) -> list[dict]:
    """Prerrequisitos en inglés -> grupos estructurados. Solo se cargan los ítems que se entienden
    del todo; el texto completo queda igual en prerequisitesText."""
    if not raw_html:
        return []
    s = re.sub(r"<[^>]+>", "", raw_html)
    s = html.unescape(s).strip().rstrip(".")
    groups = []
    for item in re.split(r"[,;](?![^()]*\))", s):
        item = item.strip()
        if not item:
            continue
        conds = []
        for alt in re.split(r"\s+or\s+", item):
            c = parse_condition(alt.strip(), known_feats)
            if c is None:
                conds = None
                break
            conds.append(c)
        if conds:
            groups.append({"groupIndex": len(groups), "conditions": conds})
    return groups


def parse_condition(t: str, known_feats: set[str]) -> dict | None:
    m = FEAT_LINK.fullmatch(t)
    if m:
        return {"kind": "FEAT", "featExternalId": m.group(1)} if m.group(1) in known_feats else None
    m = re.fullmatch(r"(Str|Dex|Con|Int|Wis|Cha)\w*\s+(\d+)", t, re.I)
    if m:
        return {"kind": "ABILITY_SCORE", "target": ABILITIES[m.group(1).lower()[:3]], "intValue": int(m.group(2))}
    m = re.fullmatch(r"base attack bonus \+?(\d+)", t, re.I)
    if m:
        return {"kind": "BAB", "intValue": int(m.group(1))}
    m = re.fullmatch(r"caster level (\d+)(?:st|nd|rd|th)?", t, re.I)
    if m:
        return {"kind": "CASTER_LEVEL", "intValue": int(m.group(1))}
    m = re.fullmatch(r"character level (\d+)(?:st|nd|rd|th)?|(\d+)(?:st|nd|rd|th)?[- ]level character", t, re.I)
    if m:
        return {"kind": "CHAR_LEVEL", "intValue": int(m.group(1) or m.group(2))}
    m = re.fullmatch(r"(?:@Skill\[[^\]]*\]\{)?([A-Z][\w ()]+?)\}?\s+(\d+)\s+ranks?", t)
    if m:
        return {"kind": "SKILL_RANKS", "target": m.group(1).strip(), "intValue": int(m.group(2))}
    return None


def capitalize(s: str | None) -> str | None:
    return s[0].upper() + s[1:] if s else s


def build_feats(en_root, es_dir, names, books, stats):
    es_entries = json.load(open(os.path.join(es_dir, "pf1.feats.json"), encoding="utf-8"))["entries"]
    docs = []
    for f in sorted(glob.glob(os.path.join(en_root, "packs", "feats", "**", "*.yaml"), recursive=True)):
        doc = yaml.safe_load(open(f, encoding="utf-8"))
        sysd = doc.get("system")
        if not sysd or sysd.get("subType", "feat") != "feat":
            continue
        stats["feats.total"] += 1
        es = es_entries.get(doc["_id"]) or {}
        if not es.get("description"):
            stats["feats.skipped_untranslated"] += 1
            continue
        docs.append((f, doc, es))
    known = {d["_id"] for _, d, _ in docs}

    out = []
    for f, doc, es in docs:
        sysd = doc["system"]
        en_html = (sysd.get("description") or {}).get("value") or ""
        en_sec, es_sec = split_feat(en_html), split_feat(es["description"])
        tags = sysd.get("tags") or []
        tipo = next((t for tag, t in TAG_TO_TIPO if tag in tags), "GENERAL")
        slug = os.path.basename(f).split(".")[0]

        def text(lang, sec, name):
            return {
                "name": cut(name, 255),
                "description": html_to_text(sec.get("description"), lang, names),
                "prerequisitesText": capitalize(html_to_text(sec.get("prerequisites"), lang, names)),
                "benefit": capitalize(html_to_text(sec.get("benefit"), lang, names)),
                "normal": capitalize(html_to_text(sec.get("normal"), lang, names)),
                "special": capitalize(html_to_text(sec.get("special"), lang, names)),
                "source": source_text(sysd.get("sources"), lang, books),
            }

        groups = parse_prereqs(en_sec.get("prerequisites"), known)
        if groups:
            stats["feats.with_structured_prereqs"] += 1
        out.append({
            "externalId": doc["_id"],
            "code": re.sub(r"[^A-Z0-9]+", "_", slug.upper()).strip("_"),
            "tipo": tipo,
            "prereqGroups": groups,
            "translations": {"es": text("es", es_sec, es.get("name")), "en": text("en", en_sec, doc["name"])},
        })
    stats["feats.exported"] = len(out)
    return out


# --------------------------------------------------------------------------------------
# Reglas
# --------------------------------------------------------------------------------------


def build_rules(en_root, es_dir, names, stats):
    es_journals = json.load(open(os.path.join(es_dir, "pf1.rules.json"), encoding="utf-8"))["entries"]
    out = []
    for f in sorted(glob.glob(os.path.join(en_root, "packs", "rules", "**", "*.yaml"), recursive=True)):
        doc = yaml.safe_load(open(f, encoding="utf-8"))
        if not doc.get("pages"):
            continue
        es_journal = es_journals.get(doc["_id"]) or {}
        es_pages = es_journal.get("pages") or {}
        en_book = doc["name"]
        es_book = es_journal.get("name") or en_book
        for page in sorted(doc["pages"], key=lambda p: int(p.get("sort") or 0)):
            stats["rules.total"] += 1
            es_page = es_pages.get(page["name"]) or {}
            if not es_page.get("text"):
                stats["rules.skipped_untranslated"] += 1
                continue
            en_text = html_to_text((page.get("text") or {}).get("content"), "en", names)
            es_text = html_to_text(es_page["text"], "es", names)
            if not en_text or not es_text:
                stats["rules.skipped_empty"] += 1
                continue
            out.append({
                "externalId": page["_id"],
                "translations": {
                    "es": {"name": cut(es_page.get("name") or page["name"], 200), "description": es_text,
                           "books": cut(es_book, 200), "pages": None},
                    "en": {"name": cut(page["name"], 200), "description": en_text,
                           "books": cut(en_book, 200), "pages": None},
                },
            })
    stats["rules.exported"] = len(out)
    return out


# --------------------------------------------------------------------------------------
# Índice de nombres y estados
# --------------------------------------------------------------------------------------


def build_names(en_root: str, es_dir: str) -> Names:
    names = Names()
    for f in glob.glob(os.path.join(en_root, "packs", "**", "*.yaml"), recursive=True):
        m = re.search(r"\.(\w{16})\.yaml$", f)
        if not m:
            continue
        # Solo hace falta el nombre: se lee la cabecera sin parsear todo el YAML.
        with open(f, encoding="utf-8") as fh:
            for line in fh:
                if line.startswith("name: "):
                    names.by_id[m.group(1)]["en"] = yaml.safe_load(line)["name"]
                    break
    for f in glob.glob(os.path.join(es_dir, "pf1.*.json")):
        data = json.load(open(f, encoding="utf-8"))
        for doc_id, entry in (data.get("entries") or {}).items():
            if isinstance(entry, dict) and entry.get("name"):
                names.by_id[doc_id]["es"] = entry["name"]

    # Páginas de reglas (enlaces a JournalEntryPage) y nombres de los estados.
    es_rules = json.load(open(os.path.join(es_dir, "pf1.rules.json"), encoding="utf-8"))["entries"]
    for f in glob.glob(os.path.join(en_root, "packs", "rules", "*.yaml")):
        doc = yaml.safe_load(open(f, encoding="utf-8"))
        es_pages = (es_rules.get(doc.get("_id")) or {}).get("pages") or {}
        for page in doc.get("pages") or []:
            es_name = (es_pages.get(page["name"]) or {}).get("name")
            names.by_id[page["_id"]]["en"] = page["name"]
            if es_name:
                names.by_id[page["_id"]]["es"] = es_name
            if doc.get("name") == "Conditions":
                key = re.sub(r"\W+", "", page["name"].lower())
                names.conditions[key] = {"en": page["name"].lower(), "es": (es_name or page["name"]).lower()}
    return names


# --------------------------------------------------------------------------------------
# Atribución
# --------------------------------------------------------------------------------------


def write_attribution(path: str, ogl_text: str | None):
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        f.write("# Atribución del contenido oficial / Attribution\n\n")
        f.write("`official-content.json.gz` se generó con `tools/content-import/import_foundry.py` a partir de:\n\n")
        f.write(f"- **Inglés:** [Pathfinder 1e para Foundry VTT](https://gitlab.com/foundryvtt_pathfinder1e/foundryvtt-pathfinder1), "
                f"commit `{EN_COMMIT}`. Licencia GPLv3.\n")
        f.write(f"- **Español:** [pf1e-es](https://gitlab.com/lecuay-fvtt/pathfinder-1e/foundryvtt-pf1e-es), "
                f"commit `{ES_COMMIT}`. Licencia GPLv3.\n\n")
        f.write("El texto de las reglas es Open Game Content bajo la Open Game License 1.0a. "
                "Pathfinder es una marca de Paizo Inc.; Goblin Master no está afiliado ni avalado por Paizo.\n\n")
        # Aviso textual que exige la Community Use Policy de Paizo (versión del 22/08/2024).
        f.write("Goblin Master uses trademarks and/or copyrights owned by Paizo Inc., used under Paizo's "
                "Community Use Policy (paizo.com/licenses/communityuse). We are expressly prohibited from charging "
                "you to use or access this content. Goblin Master is not published, endorsed, or specifically "
                "approved by Paizo. For more information about Paizo Inc. and Paizo products, visit paizo.com.\n\n")
        f.write("La sección 15 (avisos de copyright de cada libro fuente) la arma "
                "`tools/content-import/build_section15.py` y es la misma que se publica en `/legal/licencias`.\n\n")
        if ogl_text:
            # La sección 15 de Foundry solo trae tres avisos: la completa la escribe build_section15.py.
            ogl_text = ogl_text.split("15. COPYRIGHT NOTICE")[0]
            f.write("## Open Game License 1.0a\n\n```text\n" + ogl_text.strip() + "\n```\n\n")
        f.write("## Sección 15\n\n<!-- seccion15:inicio -->\n<!-- seccion15:fin -->\n")


# --------------------------------------------------------------------------------------


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--en", help="Carpeta del repo del sistema PF1 (con packs/ y module/)")
    ap.add_argument("--es", help="Carpeta lang/es del módulo pf1e-es")
    ap.add_argument("--cache", default=os.path.join(HERE, ".cache"), help="Carpeta para las descargas")
    ap.add_argument("--out", default=DEFAULT_OUT, help="Carpeta de salida")
    args = ap.parse_args()

    en_root = args.en or download(EN_PROJECT, EN_COMMIT, "", os.path.join(args.cache, "en"))
    es_dir = args.es or os.path.join(download(ES_PROJECT, ES_COMMIT, "lang", os.path.join(args.cache, "es")),
                                     "lang", "es")

    stats = collections.Counter()
    names = build_names(en_root, es_dir)
    books = load_books(en_root)
    spells = build_spells(en_root, es_dir, names, books, stats)
    feats = build_feats(en_root, es_dir, names, books, stats)
    rules = build_rules(en_root, es_dir, names, stats)

    os.makedirs(args.out, exist_ok=True)
    payload = {
        "format": 1,
        "generatedAt": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "sources": {"en": {"project": EN_PROJECT, "commit": EN_COMMIT},
                    "es": {"project": ES_PROJECT, "commit": ES_COMMIT}},
        "spells": spells, "feats": feats, "rules": rules,
    }
    out_json = os.path.join(args.out, "official-content.json.gz")
    with gzip.open(out_json, "wt", encoding="utf-8", compresslevel=9) as f:
        json.dump(payload, f, ensure_ascii=False, separators=(",", ":"))

    ogl = None
    for cand in glob.glob(os.path.join(en_root, "**", "OGL.txt"), recursive=True) + \
            glob.glob(os.path.join(en_root, "..", "OGL.txt")):
        ogl = open(cand, encoding="utf-8").read()
        break
    write_attribution(os.path.join(args.out, "ATTRIBUTION.md"), ogl)
    try:
        import build_section15  # mismo directorio
        block = build_section15.section15_block()
        for path in build_section15.TARGETS:
            build_section15.inject(path, block)
    except Exception as exc:  # sin red no se puede bajar la lista de AoN: se avisa y se sigue
        print(f"AVISO: no se actualizó la sección 15 ({exc}). Corré build_section15.py a mano.")

    print(f"Escrito {out_json} ({os.path.getsize(out_json) // 1024} KB)")
    for k in sorted(stats):
        print(f"  {k}: {stats[k]}")


if __name__ == "__main__":
    main()
