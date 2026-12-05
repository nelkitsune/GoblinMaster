package ar.utn.tup.goblinmaster.magic.dto;

import java.util.List;

/** Resultado de una búsqueda de conjuros: los ítems devueltos y el total de coincidencias. */
public record SpellSearchResult(List<SpellListItem> items, int total) {}
