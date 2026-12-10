-- Etapa 5 de la reforma: las claves foráneas hacia campaigns de las tablas nuevas (V55 y V56)
-- quedaron con ON DELETE CASCADE. La política del proyecto (docs/seguridad.md) es NO ACTION del
-- lado de la campaña: las campañas se archivan, nunca se borran, y un DELETE manual tiene que
-- fallar en lugar de llevarse en silencio atributos, notas y tiradas.
-- MySQL no deja borrar y recrear una FK con el mismo nombre en un solo ALTER (error 1826),
-- por eso van separadas. El índice de la columna queda, así que el ADD no reconstruye nada.
-- No modifica ninguna fila: solo cambia la regla de borrado de las tres restricciones.

ALTER TABLE character_attributes DROP FOREIGN KEY fk_ca_campaign;
ALTER TABLE character_attributes ADD CONSTRAINT fk_ca_campaign FOREIGN KEY (campaign_id) REFERENCES campaigns(id) ON DELETE NO ACTION;

ALTER TABLE character_notes DROP FOREIGN KEY fk_cn_campaign;
ALTER TABLE character_notes ADD CONSTRAINT fk_cn_campaign FOREIGN KEY (campaign_id) REFERENCES campaigns(id) ON DELETE NO ACTION;

ALTER TABLE dice_rolls DROP FOREIGN KEY fk_dr_campaign;
ALTER TABLE dice_rolls ADD CONSTRAINT fk_dr_campaign FOREIGN KEY (campaign_id) REFERENCES campaigns(id) ON DELETE NO ACTION;
