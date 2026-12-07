package sie.siejuridicos.documento.dto;

import sie.siejuridicos.documento.DocumentoFirma;
import sie.siejuridicos.documento.DocumentoFirmante;

// Lo mínimo que necesita ver el firmante externo al abrir su link único: a propósito NO
// incluye el contenido del documento (la vista previa del PDF no es objeto de este
// endpoint) ni datos de otros firmantes del mismo documento.
public record FirmaResumenDto(
        String documentoNombre,
        String nombreFirmante,
        String estadoFirmante,
        boolean identidadVerificada,
        boolean otpVerificado,
        boolean consentimientoRegistrado,
        boolean geolocalizacionRegistrada,
        boolean identidadRegistrada,
        boolean verificacionHumanaRegistrada,
        boolean advertenciaSuplantacionIdentidadAceptada,
        boolean advertenciaSuplantacionVerificacionAceptada,
        boolean firmado,
        boolean documentoFinalDisponible
) {
    public static FirmaResumenDto from(DocumentoFirmante firmante) {
        return new FirmaResumenDto(
                firmante.getDocumento().getNombre(),
                firmante.getNombreCapturado(),
                firmante.getEstado(),
                firmante.getIdentidadVerificadaEn() != null,
                DocumentoFirmante.ESTADO_OTP_VERIFICADO.equals(firmante.getEstado()) || DocumentoFirmante.ESTADO_FIRMADO.equals(firmante.getEstado()),
                firmante.getConsentimientoAceptadoEn() != null,
                // Un rechazo NO cuenta como ubicación registrada: si contara, al recargar se saltaba
                // el paso y firmar() lo bloqueaba después sin ninguna forma de volver.
                firmante.getGeolocalizacionCapturadaEn() != null && !firmante.isGeolocalizacionRechazada(),
                firmante.getDocumentoIdentidadImagen() != null,
                firmante.getFotoVerificacionHumana() != null,
                firmante.getAdvertenciaSuplantacionIdentidadAceptadaEn() != null,
                firmante.getAdvertenciaSuplantacionVerificacionAceptadaEn() != null,
                DocumentoFirmante.ESTADO_FIRMADO.equals(firmante.getEstado()),
                DocumentoFirma.ESTADO_DOC_REMITIDO.equals(firmante.getDocumento().getEstadoDocumento())
                        || DocumentoFirma.ESTADO_DOC_ENCRIPTADO.equals(firmante.getDocumento().getEstadoDocumento())
        );
    }
}
