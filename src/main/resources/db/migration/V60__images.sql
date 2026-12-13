-- V60: imágenes propias (servicio image-service), en reemplazo de Cloudinary.
--
-- Solo agrega. Las columnas de Cloudinary (users.avatar_url/avatar_public_id,
-- campaigns.image_url/image_public_id, characters.image_url/image_public_id) siguen como
-- estaban: las imágenes viejas se muestran hasta migrarlas, y se eliminan recién en el retiro
-- de Cloudinary.
--
-- images guarda la referencia y los metadatos; los archivos viven en el servicio. Una fila
-- nunca se borra: pasa a DELETED (las entidades la referencian con FK NO ACTION).
--
-- Estados:
--   PENDING         fila creada, archivo en camino al servicio (si queda así, la limpia el barrido)
--   ACTIVE          archivo guardado y asignado a una entidad
--   DELETE_PENDING  reemplazada o dada de baja; falta borrarla del servicio
--   DELETED         borrada del servicio

CREATE TABLE images (
    id               BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    uuid             CHAR(36)     NOT NULL,
    category         VARCHAR(16)  NOT NULL,
    visibility       VARCHAR(8)   NOT NULL,
    status           VARCHAR(16)  NOT NULL,
    source           VARCHAR(24)  NOT NULL DEFAULT 'UPLOAD',
    owner_user_id    BIGINT       NULL,
    width            INT          NULL,
    height           INT          NULL,
    original_bytes   BIGINT       NULL,
    stored_bytes     BIGINT       NULL,
    delete_attempts  INT          NOT NULL DEFAULT 0,
    created_at       DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at       DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    deleted_at       DATETIME(6)  NULL,
    CONSTRAINT uq_images_uuid UNIQUE (uuid),
    CONSTRAINT fk_images_owner FOREIGN KEY (owner_user_id) REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT chk_images_uuid CHECK (REGEXP_LIKE(uuid, '^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$', 'c')),
    CONSTRAINT chk_images_category CHECK (category IN ('AVATAR', 'CAMPAIGN', 'CHARACTER')),
    CONSTRAINT chk_images_visibility CHECK (visibility IN ('PUBLIC', 'SIGNED')),
    CONSTRAINT chk_images_status CHECK (status IN ('PENDING', 'ACTIVE', 'DELETE_PENDING', 'DELETED')),
    CONSTRAINT chk_images_source CHECK (source IN ('UPLOAD', 'CLOUDINARY_MIGRATION')),
    -- Un CHECK que da NULL se cumple: por eso los IS NOT NULL explícitos.
    CONSTRAINT chk_images_active_meta CHECK (
        status <> 'ACTIVE'
        OR (width IS NOT NULL AND height IS NOT NULL AND original_bytes IS NOT NULL AND stored_bytes IS NOT NULL)),
    CONSTRAINT chk_images_dimensions CHECK (
        (width IS NULL OR width > 0) AND (height IS NULL OR height > 0)
        AND (original_bytes IS NULL OR original_bytes > 0) AND (stored_bytes IS NULL OR stored_bytes > 0)),
    CONSTRAINT chk_images_deleted_at CHECK ((status = 'DELETED') = (deleted_at IS NOT NULL)),
    CONSTRAINT chk_images_attempts CHECK (delete_attempts >= 0),
    INDEX ix_images_status_updated (status, updated_at)
);

-- Una FK por entidad (sin relación polimórfica). UNIQUE: una imagen pertenece a una sola
-- entidad. MySQL no deja agregar la FK y su índice en el mismo ALTER de forma portable, así que
-- van en sentencias separadas.
ALTER TABLE users ADD COLUMN avatar_image_id BIGINT NULL;
ALTER TABLE users ADD CONSTRAINT uq_users_avatar_image UNIQUE (avatar_image_id);
ALTER TABLE users ADD CONSTRAINT fk_users_avatar_image FOREIGN KEY (avatar_image_id) REFERENCES images (id);

ALTER TABLE campaigns ADD COLUMN image_id BIGINT NULL;
ALTER TABLE campaigns ADD CONSTRAINT uq_campaigns_image UNIQUE (image_id);
ALTER TABLE campaigns ADD CONSTRAINT fk_campaigns_image FOREIGN KEY (image_id) REFERENCES images (id);

ALTER TABLE characters ADD COLUMN image_id BIGINT NULL;
ALTER TABLE characters ADD CONSTRAINT uq_characters_image UNIQUE (image_id);
ALTER TABLE characters ADD CONSTRAINT fk_characters_image FOREIGN KEY (image_id) REFERENCES images (id);
