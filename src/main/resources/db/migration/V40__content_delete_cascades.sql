-- V40__content_delete_cascades.sql
-- Al borrar un conjuro o una dote fallaba la operación por claves foráneas sin acción.
-- Se agrega ON DELETE CASCADE del lado del contenido: al borrar el conjuro/dote se
-- eliminan sus niveles por clase, sus vínculos con campañas y sus prerrequisitos.
-- prereq_conditions.feat_id (dote requerida por otra) se mantiene RESTRICT: la API
-- responde 409 antes de intentar borrar una dote que es prerrequisito.

ALTER TABLE `spell_class_levels` DROP FOREIGN KEY `fk_scl_spell`;
ALTER TABLE `spell_class_levels`
    ADD CONSTRAINT `fk_scl_spell` FOREIGN KEY (`spell_id`) REFERENCES `spells`(`id`) ON DELETE CASCADE;

ALTER TABLE `campaign_spells` DROP FOREIGN KEY `fk_cs_spell`;
ALTER TABLE `campaign_spells`
    ADD CONSTRAINT `fk_cs_spell` FOREIGN KEY (`spell_id`) REFERENCES `spells`(`id`) ON DELETE CASCADE;

ALTER TABLE `campaign_feats` DROP FOREIGN KEY `fk_cf_feat`;
ALTER TABLE `campaign_feats`
    ADD CONSTRAINT `fk_cf_feat` FOREIGN KEY (`feat_id`) REFERENCES `feats`(`id`) ON DELETE CASCADE;

ALTER TABLE `prereq_groups` DROP FOREIGN KEY `fk_prereqgroup_feat`;
ALTER TABLE `prereq_groups`
    ADD CONSTRAINT `fk_prereqgroup_feat` FOREIGN KEY (`feat_id`) REFERENCES `feats`(`id`) ON DELETE CASCADE;

ALTER TABLE `prereq_conditions` DROP FOREIGN KEY `fk_condition_group`;
ALTER TABLE `prereq_conditions`
    ADD CONSTRAINT `fk_condition_group` FOREIGN KEY (`prereq_group_id`) REFERENCES `prereq_groups`(`id`) ON DELETE CASCADE;
