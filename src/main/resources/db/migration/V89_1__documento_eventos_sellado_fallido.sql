-- El motor registraba SELLADO_FALLIDO desde Java, pero la restricción nunca lo permitió: anotar
-- un fallo de sellado violaba el CHECK y revertía también la firma que el cliente acababa de hacer.
ALTER TABLE documento_eventos DROP CONSTRAINT documento_eventos_tipo_check;
ALTER TABLE documento_eventos ADD CONSTRAINT documento_eventos_tipo_check
    CHECK (tipo_evento IN ('DILIGENCIADO', 'EMITIDO', 'FIRMADO_STAFF', 'NOTIFICADO',
                            'EN_FIRMA_PARTES_INICIADO', 'FIRMADO_POR_PARTE', 'FIRMA_RECHAZADA', 'SELLADO', 'REMITIDO', 'ENCRIPTADO',
                            'ALTERADO_DETECTADO', 'VERIFICACION_CONSULTADA',
                            'SOLICITUD_CAMBIO_CREADA', 'SOLICITUD_CAMBIO_EJECUTADA',
                            'LLAVE_APLICACION_ROTADA', 'SELLO_TIEMPO_APLICADO', 'SELLO_TIEMPO_FALLIDO', 'SELLADO_FALLIDO',
                            'CERTIFICADO_EVIDENCIA_DESCARGADO', 'DOCUMENTO_FINAL_DESCARGADO', 'DOCUMENTO_REVISION_CONSULTADA',
                            'RECORDATORIO_ENVIADO', 'ENLACE_REVOCADO', 'PROCESO_EXPIRADO', 'PROCESO_ANULADO',
                            'PROCESO_CANCELADO'));
