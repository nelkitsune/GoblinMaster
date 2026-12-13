-- V62: retiro de Cloudinary. Borra las columnas de las imágenes viejas:
--   users.avatar_url, users.avatar_public_id,
--   campaigns.image_url, campaigns.image_public_id,
--   characters.image_url, characters.image_public_id.
--
-- Es destructiva, así que primero se asegura de no perder nada:
--   1. Si alguna entidad todavía tiene una URL vieja sin imagen propia (no se migró), la
--      migración falla ANTES de borrar nada. Hay que migrarla con la versión anterior del
--      backend (--migrate-images) y volver a intentar.
--   2. Toda URL vieja que no esté en image_migrations (por ejemplo, porque el usuario subió
--      otra imagen antes del inventario) se copia ahí como SUPERSEDED. Así image_migrations
--      queda con la lista completa de archivos de Cloudinary, para borrarlos a mano después.
-- Los archivos de Cloudinary no se tocan.

-- 1. Guarda: el CHECK rechaza el INSERT si queda alguna entidad sin migrar.
CREATE TEMPORARY TABLE v62_sin_migrar (
    cantidad BIGINT NOT NULL,
    CONSTRAINT chk_v62_todo_migrado CHECK (cantidad = 0)
);

INSERT INTO v62_sin_migrar (cantidad)
SELECT (SELECT COUNT(*) FROM users WHERE avatar_url IS NOT NULL AND avatar_url <> '' AND avatar_image_id IS NULL)
     + (SELECT COUNT(*) FROM campaigns WHERE image_url IS NOT NULL AND image_url <> '' AND image_id IS NULL)
     + (SELECT COUNT(*) FROM characters WHERE image_url IS NOT NULL AND image_url <> '' AND image_id IS NULL);

DROP TEMPORARY TABLE v62_sin_migrar;

-- 2. Las URL viejas que faltan en image_migrations (las que ya están no se tocan).
INSERT INTO image_migrations (source_table, source_id, old_url, old_public_id, status)
SELECT 'users', src.id, src.avatar_url, src.avatar_public_id, 'SUPERSEDED'
FROM users src
WHERE src.avatar_url IS NOT NULL AND src.avatar_url <> ''
ON DUPLICATE KEY UPDATE image_migrations.id = image_migrations.id;

INSERT INTO image_migrations (source_table, source_id, old_url, old_public_id, status)
SELECT 'campaigns', src.id, src.image_url, src.image_public_id, 'SUPERSEDED'
FROM campaigns src
WHERE src.image_url IS NOT NULL AND src.image_url <> ''
ON DUPLICATE KEY UPDATE image_migrations.id = image_migrations.id;

INSERT INTO image_migrations (source_table, source_id, old_url, old_public_id, status)
SELECT 'characters', src.id, src.image_url, src.image_public_id, 'SUPERSEDED'
FROM characters src
WHERE src.image_url IS NOT NULL AND src.image_url <> ''
ON DUPLICATE KEY UPDATE image_migrations.id = image_migrations.id;

-- 3. Las columnas viejas.
ALTER TABLE users DROP COLUMN avatar_url, DROP COLUMN avatar_public_id;
ALTER TABLE campaigns DROP COLUMN image_url, DROP COLUMN image_public_id;
ALTER TABLE characters DROP COLUMN image_url, DROP COLUMN image_public_id;
