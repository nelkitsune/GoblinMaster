package ar.utn.tup.goblinmaster.common.images;

/**
 * Ciclo de vida de una imagen (ver V60):
 * PENDING → ACTIVE → DELETE_PENDING → DELETED, o PENDING → DELETED si la subida no se completa.
 */
public enum ImageStatus {
    PENDING, ACTIVE, DELETE_PENDING, DELETED
}
