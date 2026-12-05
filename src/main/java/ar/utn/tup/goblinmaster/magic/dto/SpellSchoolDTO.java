package ar.utn.tup.goblinmaster.magic.dto;

import java.util.List;

/** Escuela de magia con el nombre en el idioma de la petición. */
public record SpellSchoolDTO(Long id, String code, String name, List<SpellSubschoolDTO> subschools) {}
