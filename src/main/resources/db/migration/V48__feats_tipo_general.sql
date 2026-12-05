-- V48__feats_tipo_general.sql
-- Agrega el tipo GENERAL: la mayoría de las dotes oficiales no son de combate ni de ningún
-- otro tipo especial, y el CHECK no lo admitía.
ALTER TABLE feats DROP CHECK chk_tipo;
ALTER TABLE feats ADD CONSTRAINT chk_tipo CHECK (tipo IN (
    'GENERAL', 'ARTISTICAS', 'COOPERATIVAS', 'AGALLAS', 'COMBATE', 'ESTILO',
    'CREACION_DE_OBJETOS', 'CRITICO', 'METAMAGICAS', 'RACIAL'
));
