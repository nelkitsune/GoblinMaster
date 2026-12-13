package ar.utn.tup.goblinmaster.common.images;

/** PUBLIC: cualquiera con la URL (el id es un UUID). SIGNED: solo con una URL firmada vigente. */
public enum ImageVisibility {
    PUBLIC, SIGNED;

    /** Valor que espera el servicio de imágenes. */
    public String apiValue() {
        return this == PUBLIC ? "public" : "signed";
    }
}
