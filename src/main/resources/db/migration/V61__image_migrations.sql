-- V61: registro de la migración de imágenes desde Cloudinary al servicio propio.
--
-- Solo agrega. Una fila por cada URL de Cloudinary que tenía una entidad (users.avatar_url,
-- campaigns.image_url, characters.image_url) al hacer el inventario. Guarda la URL vieja junto
-- a la imagen nueva: con eso se puede auditar o deshacer cada una. Las columnas viejas y los
-- archivos de Cloudinary no se tocan.
--
-- Estados (en este orden; un corte deja la fila en el último que llegó a guardar):
--   PENDING     inventariada, sin procesar
--   DOWNLOADED  descargada de Cloudinary; ya tiene su fila en images (PENDING)
--   STORED      el servicio de imágenes la guardó
--   VERIFIED    el servicio la entrega por /media
--   COMPLETED   la entidad apunta a la imagen nueva (ACTIVE)
--   FAILED      falló; last_error dice por qué. Se reintenta con --retry-failed
--   SUPERSEDED  ya no hace falta: la entidad cambió de imagen o la quitó mientras tanto

CREATE TABLE image_migrations (
    id               BIGINT        NOT NULL AUTO_INCREMENT PRIMARY KEY,
    source_table     VARCHAR(16)   NOT NULL,
    source_id        BIGINT        NOT NULL,
    old_url          VARCHAR(500)  NOT NULL,
    old_public_id    VARCHAR(255)  NULL,
    image_id         BIGINT        NULL,
    status           VARCHAR(16)   NOT NULL DEFAULT 'PENDING',
    attempts         INT           NOT NULL DEFAULT 0,
    last_error       VARCHAR(500)  NULL,
    old_bytes        BIGINT        NULL,
    stored_bytes     BIGINT        NULL,
    delivered_bytes  BIGINT        NULL,
    reduction_pct    DECIMAL(6, 2) NULL,
    created_at       DATETIME(6)   NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at       DATETIME(6)   NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    completed_at     DATETIME(6)   NULL,
    CONSTRAINT uq_image_migrations_source UNIQUE (source_table, source_id, old_url),
    CONSTRAINT uq_image_migrations_image UNIQUE (image_id),
    CONSTRAINT fk_image_migrations_image FOREIGN KEY (image_id) REFERENCES images (id),
    CONSTRAINT chk_im_source_table CHECK (source_table IN ('users', 'campaigns', 'characters')),
    CONSTRAINT chk_im_status CHECK (status IN ('PENDING', 'DOWNLOADED', 'STORED', 'VERIFIED', 'COMPLETED', 'FAILED', 'SUPERSEDED')),
    CONSTRAINT chk_im_attempts CHECK (attempts >= 0),
    CONSTRAINT chk_im_bytes CHECK ((old_bytes IS NULL OR old_bytes > 0)
        AND (stored_bytes IS NULL OR stored_bytes > 0)
        AND (delivered_bytes IS NULL OR delivered_bytes > 0)),
    -- Un CHECK que da NULL se cumple: por eso los IS NOT NULL explícitos.
    CONSTRAINT chk_im_downloaded CHECK (status NOT IN ('DOWNLOADED', 'STORED', 'VERIFIED', 'COMPLETED')
        OR (image_id IS NOT NULL AND old_bytes IS NOT NULL)),
    CONSTRAINT chk_im_stored CHECK (status NOT IN ('STORED', 'VERIFIED', 'COMPLETED') OR stored_bytes IS NOT NULL),
    CONSTRAINT chk_im_verified CHECK (status NOT IN ('VERIFIED', 'COMPLETED') OR delivered_bytes IS NOT NULL),
    CONSTRAINT chk_im_completed CHECK ((status = 'COMPLETED') = (completed_at IS NOT NULL)),
    CONSTRAINT chk_im_completed_pct CHECK (status <> 'COMPLETED' OR reduction_pct IS NOT NULL)
);

CREATE INDEX idx_image_migrations_status ON image_migrations (status, id);
