-- Reenvío manual del enlace de firma desde el panel: marca cuándo se reenvió, para que el
-- plazo de expiración del proceso se cuente desde ese reenvío y no desde la emisión original.
ALTER TABLE documento_firmantes ADD COLUMN reenviado_en TIMESTAMP;
