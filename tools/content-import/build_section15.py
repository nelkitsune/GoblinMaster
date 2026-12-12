#!/usr/bin/env python3
"""
Arma la sección 15 de la Open Game License (avisos de copyright) del contenido importado.

La OGL 1.0a (sección 6) obliga a copiar el aviso de copyright de cada obra de la que se copia
contenido abierto, incluidos los avisos que esa obra hereda. Este script:

1. Saca del seed (`official-content.json.gz`) la lista de libros fuente de conjuros y dotes.
2. Busca la sección 15 de cada libro en la página de licencias de Archives of Nethys (PF1),
   que la reproduce libro por libro: https://aonprd.com/Licenses.aspx
3. Une las entradas sin repetir y escribe el bloque entre las marcas
   `<!-- seccion15:inicio -->` y `<!-- seccion15:fin -->` de los archivos de destino.

No inventa avisos. Un libro que AoN no tiene queda como `[COMPLETAR: …]`. Si AoN solo trae la
línea propia del libro (dentro del aviso de otro), se usa esa línea y el libro se informa como
"avisos heredados sin verificar".

Uso (desde GoblinMaster/):
    python tools/content-import/build_section15.py            # descarga AoN si no está en caché
    python tools/content-import/build_section15.py --check    # solo informa, no escribe
"""
from __future__ import annotations

import argparse
import collections
import gzip
import html
import json
import os
import re
import sys
import urllib.request

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.abspath(os.path.join(HERE, "..", ".."))
SEED = os.path.join(ROOT, "src", "main", "resources", "seed", "official-content.json.gz")
AON_URL = "https://aonprd.com/Licenses.aspx"
TARGETS = [
    os.path.join(ROOT, "..", "globinMasterFront", "content", "legal", "es", "licencias.md"),
    os.path.join(ROOT, "src", "main", "resources", "seed", "ATTRIBUTION.md"),
]
START, END = "<!-- seccion15:inicio -->", "<!-- seccion15:fin -->"

# Avisos de la base y de las fuentes técnicas, que van siempre primero.
BASE_ENTRIES = [
    "Open Game License v 1.0a Copyright 2000, Wizards of the Coast, Inc.",
    "System Reference Document. Copyright 2000, Wizards of the Coast, Inc.; Authors: Jonathan Tweet, Monte Cook, "
    "Skip Williams, based on material by E. Gary Gygax and Dave Arneson.",
    # El que trae la sección 15 de Foundry PF1, la fuente técnica de los datos.
    "System Reference Document Copyright 2000-2003, Wizards of the Coast, Inc.; Authors Jonathan Tweet, Monte Cook, "
    "Skip Williams, Rich Baker, Andy Collins, David Noonan, Rich Redman, Bruce R. Cordell, John D. Rateliff, "
    "Thomas Reid, James Wyatt, based on original material by E. Gary Gygax and Dave Arneson.",
]
TAIL_ENTRIES = [
    "Foundry Virtual Tabletop © 2019, Foundry Gaming LLC",
]

# Nombre del libro en el seed (inglés, de Foundry) → encabezado en AoN, cuando no coinciden.
ALIASES = {
    "Core Rulebook": "PRPG Core Rulebook",
    "Curse of the Crimson Throne": "Curse of the Crimson Throne (PFRPG)",
    "Faiths & Philosophies": "Faiths and Philosophies",
    "Potions & Poisons": "Potions and Poisons",
    "Lords of Chaos": "Book of the Damned - Volume 2: Lords of Chaos",
    "Osirion, Land of Pharaohs": "Osirion, Land of the Pharaohs",
    "Pathfinder Chronicles: Dark Markets: A Guide to Katapesh": "Dark Markets - A Guide to Katapesh",
    "Giantslayer #1: Battle of Bloodmarch Hill": "Pathfinder #91: Battle of Bloodmarch Hills",
}

# Libros sin encabezado propio en AoN: el título con que aparece su línea en los avisos de otros.
OWN_LINE_TITLES = {
    "Advanced Race Guide": ["Pathfinder Roleplaying Game Advanced Race Guide"],
    "Armor Master's Handbook": ["Pathfinder Player Companion: Armor Master's Handbook"],
    "Bestiary [1]": ["Pathfinder Roleplaying Game Bestiary", "Pathfinder RPG Bestiary"],
    "Faiths of Balance": ["Pathfinder Chronicles: Faiths of Balance", "Pathfinder Campaign Setting: Faiths of Balance"],
    "Faiths of Purity": ["Pathfinder Chronicles: Faiths of Purity", "Pathfinder Campaign Setting: Faiths of Purity"],
    "Humans of Golarion": ["Pathfinder Companion: Humans of Golarion", "Pathfinder Player Companion: Humans of Golarion"],
    "Inner Sea Magic": ["Pathfinder Campaign Setting: Inner Sea Magic"],
    "Pathfinder Chronicles: Gods and Magic": ["Pathfinder Chronicles: Gods and Magic"],
    "Pathfinder Society Field Guide": ["Pathfinder Society Field Guide", "Pathfinder Player Companion: Pathfinder Society Field Guide"],
    "Rival Guide": ["Pathfinder Chronicles: Rival Guide", "Pathfinder Campaign Setting: Rival Guide"],
    "The Inner Sea World Guide": ["Pathfinder Campaign Setting: The Inner Sea World Guide"],
}


def norm(text: str) -> str:
    text = text.replace("’", "'").replace("&", "and").lower()
    return re.sub(r"[^a-z0-9]", "", text)


def used_books() -> collections.Counter:
    data = json.load(gzip.open(SEED, "rt", encoding="utf-8"))
    books = collections.Counter()
    for kind in ("spells", "feats"):
        for entry in data[kind]:
            source = (entry.get("translations", {}).get("en") or {}).get("source") or ""
            for part in source.split(";"):
                part = re.sub(r"\s+p\.\s*[\d\-, ]+$", "", part.strip())
                if part:
                    books[part] += 1
    return books


def load_aon(cache: str) -> dict[str, list[str]]:
    path = os.path.join(cache, "Licenses.html")
    if not os.path.exists(path):
        os.makedirs(cache, exist_ok=True)
        req = urllib.request.Request(AON_URL, headers={"User-Agent": "Mozilla/5.0 (build_section15)"})
        with urllib.request.urlopen(req, timeout=60) as resp, open(path, "wb") as out:
            out.write(resp.read())
    page = open(path, encoding="utf-8").read()
    page = page[page.find("MainContent_FullSourcesLabel"):]
    parts = re.split(r'<h3 class="title">(.*?)</h3>', page)
    blocks = {}
    for i in range(1, len(parts), 2):
        body = parts[i + 1].split("</span>")[0]
        lines = []
        # Cada aviso empieza con su título en negrita. Se corta ahí y no en los <br>, porque AoN a
        # veces parte un aviso con un <br> o pega dos sin separarlos.
        for raw in re.split(r"(?=<b>)", body):
            text = html.unescape(re.sub(r"<[^>]+>", "", raw))
            text = re.sub(r"\s+", " ", text).strip()
            if text:
                lines.append(text)
        blocks[html.unescape(parts[i]).strip()] = lines
    return blocks


def find_heading(book: str, blocks: dict[str, list[str]]) -> str | None:
    by_norm = {norm(h): h for h in blocks}
    name = ALIASES.get(book, book)
    if norm(name) in by_norm:
        return by_norm[norm(name)]
    if name.startswith("Pathfinder Chronicles: ") and norm(name[23:]) in by_norm:
        return by_norm[norm(name[23:])]
    ap = re.match(r".+ #\d+: (.+)$", name)  # aventura: "Serie #n: Título" → "Pathfinder #N: Título"
    if ap:
        for h in blocks:
            m = re.match(r"Pathfinder #\d+: (.+)$", h)
            if m and norm(m.group(1)) == norm(ap.group(1)):
                return h
    return None


def find_own_line(book: str, blocks: dict[str, list[str]]) -> str | None:
    titles = [norm(t) for t in OWN_LINE_TITLES.get(book, [])]
    for lines in blocks.values():
        for line in lines:
            head = norm(re.split(r"[.©]| Copyright", line)[0])
            if head in titles:
                return line
    return None


def sort_key(line: str):
    year = re.search(r"(?:©|Copyright)\s*(\d{4})", line)
    return (int(year.group(1)) if year else 0, norm(line))


def title_of(line: str) -> str:
    """El título de una entrada: lo que va antes del año (variantes como "Paizo Inc." o una coma de más
    no cuentan como otra obra)."""
    head = re.split(r"©|Copyright|\(c\)", line)[0]
    return norm(head).replace("pathfinderroleplayinggame", "pathfinderrpg")


def build(blocks, books):
    # Por obra, cada forma en que AoN escribe su aviso y cuántas veces aparece.
    variants: dict[str, collections.Counter] = collections.defaultdict(collections.Counter)
    for lines in blocks.values():
        for line in lines:
            variants[title_of(line)][line] += 1
    used: dict[str, None] = {}
    unverified, missing, found = [], [], 0
    for book in sorted(books):
        heading = find_heading(book, blocks)
        if heading:
            found += 1
            for line in blocks[heading]:
                used.setdefault(title_of(line))
            continue
        own = find_own_line(book, blocks)
        if own:
            used.setdefault(title_of(own))
            unverified.append(book)
        else:
            missing.append(book)
    # Las variantes del aviso de la OGL y del SRD que repite AoN quedan cubiertas por las de la base.
    body = [variants[t].most_common(1)[0][0] for t in used
            if not t.startswith("opengamelicense") and not t.startswith("systemreferencedocument")]
    body.sort(key=sort_key)
    return BASE_ENTRIES + body + TAIL_ENTRIES, found, unverified, missing


def render(lines, unverified, missing) -> str:
    out = [START, "", "```", "15. COPYRIGHT NOTICE", *lines, "```", "",
           "A esa lista se suma el aviso de la obra propia, que incluye la traducción y la recopilación: "
           "*Goblin Master* © 2026, [COMPLETAR: titular de Goblin Master].", ""]
    if unverified:
        out.append("> [!REVISAR] Para estos libros, Archives of Nethys no publica su sección 15 completa: se incluyó "
                   "su aviso propio, tomado del de otro libro, pero falta confirmar los avisos que heredan: "
                   + "; ".join(f"*{b}*" for b in unverified) + ".")
        out.append("")
    for b in missing:
        out.append(f"- [COMPLETAR: sección 15 de *{b}*, copiada del libro]")
    if missing:
        out.append("")
    out.append(END)
    return "\n".join(out)


def inject(path: str, block: str) -> bool:
    if not os.path.exists(path):
        return False
    text = open(path, encoding="utf-8").read()
    if START not in text or END not in text:
        return False
    a, b = text.index(START), text.index(END) + len(END)
    new = text[:a] + block + text[b:]
    if new != text:
        with open(path, "w", encoding="utf-8", newline="\n") as f:
            f.write(new)
    return True


def section15_block(cache: str | None = None) -> str:
    """El bloque listo para insertar (lo usa también el importador)."""
    blocks = load_aon(cache or os.path.join(HERE, ".cache", "aon"))
    lines, _, unverified, missing = build(blocks, used_books())
    return render(lines, unverified, missing)


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--cache", default=os.path.join(HERE, ".cache", "aon"))
    ap.add_argument("--check", action="store_true", help="Solo informar")
    args = ap.parse_args()

    books = used_books()
    blocks = load_aon(args.cache)
    lines, found, unverified, missing = build(blocks, books)
    print(f"Libros usados: {len(books)}; con sección 15 en AoN: {found}; solo su línea: {len(unverified)}; "
          f"sin aviso: {len(missing)}")
    print(f"Entradas de la sección 15: {len(lines)}")
    for b in unverified:
        print(f"  sin verificar los heredados: {b}")
    for b in missing:
        print(f"  FALTA: {b}")
    if args.check:
        return
    block = render(lines, unverified, missing)
    for path in TARGETS:
        print(("escrito " if inject(path, block) else "sin marcas, no se tocó ") + os.path.normpath(path))


if __name__ == "__main__":
    sys.stdout.reconfigure(encoding="utf-8")
    main()
