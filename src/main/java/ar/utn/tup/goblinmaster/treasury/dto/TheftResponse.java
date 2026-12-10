package ar.utn.tup.goblinmaster.treasury.dto;

/** Datos de un robo, solo para el director. {@code dc} y {@code perception} son null sin tirada. */
public record TheftResponse(Integer dc, Integer perception, boolean noticed) {}
