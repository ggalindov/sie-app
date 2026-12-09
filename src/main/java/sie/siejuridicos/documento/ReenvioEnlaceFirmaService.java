package sie.siejuridicos.documento;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sie.siejuridicos.common.exception.ConflictoNegocioException;
import sie.siejuridicos.common.exception.RecursoNoEncontradoException;
import sie.siejuridicos.documento.events.DocumentoListoParaFirmarEvent;
import sie.siejuridicos.usuario.UsuarioInterno;
import sie.siejuridicos.usuario.UsuarioInternoRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;

// Reenvío manual del enlace de firma desde el panel: la salida cuando a una parte le falla el
// enlace (vencido, perdido, intentos agotados) sin tener que volver a subir el documento. Lo ya
// capturado (consentimiento, fotos) se conserva; solo cambia el enlace.
@Service
public class ReenvioEnlaceFirmaService {

    private static final Set<String> EVENTOS_QUE_CIERRAN_DEFINITIVAMENTE = Set.of(
            DocumentoEvento.TIPO_PROCESO_ANULADO, DocumentoEvento.TIPO_PROCESO_CANCELADO,
            DocumentoEvento.TIPO_SOLICITUD_CAMBIO_EJECUTADA);

    private final DocumentoFirmaRepository documentoFirmaRepository;
    private final DocumentoFirmanteRepository documentoFirmanteRepository;
    private final DocumentoEventoRepository documentoEventoRepository;
    private final SignerTokenService signerTokenService;
    private final DocumentoTimelineService documentoTimelineService;
    private final UsuarioInternoRepository usuarioInternoRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final String sitioPublicoUrl;

    public ReenvioEnlaceFirmaService(DocumentoFirmaRepository documentoFirmaRepository,
                                     DocumentoFirmanteRepository documentoFirmanteRepository,
                                     DocumentoEventoRepository documentoEventoRepository,
                                     SignerTokenService signerTokenService,
                                     DocumentoTimelineService documentoTimelineService,
                                     UsuarioInternoRepository usuarioInternoRepository,
                                     ApplicationEventPublisher eventPublisher,
                                     @Value("${app.documento.sitio-web}") String sitioPublicoUrl) {
        this.documentoFirmaRepository = documentoFirmaRepository;
        this.documentoFirmanteRepository = documentoFirmanteRepository;
        this.documentoEventoRepository = documentoEventoRepository;
        this.signerTokenService = signerTokenService;
        this.documentoTimelineService = documentoTimelineService;
        this.usuarioInternoRepository = usuarioInternoRepository;
        this.eventPublisher = eventPublisher;
        this.sitioPublicoUrl = sitioPublicoUrl;
    }

    @Transactional
    public void reenviar(UUID documentoId, UUID firmanteId, Long staffId) {
        DocumentoFirma documento = documentoFirmaRepository.bloquearPorId(documentoId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Documento no encontrado."));
        if (documento.isArchivado()) {
            throw new ConflictoNegocioException("El documento está archivado: desarchívalo para continuar el proceso de firma.");
        }
        List<DocumentoFirmante> firmantes = documentoFirmanteRepository.findByDocumentoIdOrderByOrdenAsc(documentoId);
        DocumentoFirmante firmante = firmantes.stream().filter(f -> f.getId().equals(firmanteId)).findFirst()
                .orElseThrow(() -> new RecursoNoEncontradoException("Ese firmante no pertenece a este documento."));
        if (!firmante.esParteExterna()) {
            throw new ConflictoNegocioException("Solo las partes externas firman con enlace.");
        }
        if (DocumentoFirmante.ESTADO_FIRMADO.equals(firmante.getEstado())) {
            throw new ConflictoNegocioException("Esta persona ya firmó.");
        }
        LocalDateTime ahora = LocalDateTime.now();
        if (firmante.getReenviadoEn() != null && ahora.isBefore(firmante.getReenviadoEn().plusMinutes(1))) {
            throw new ConflictoNegocioException("El enlace se acaba de reenviar. Espera un minuto antes de repetirlo.");
        }

        boolean reactivado = false;
        if (expiroPorPlazo(documento, firmante)) {
            documento.setEstadoDocumento(DocumentoFirma.ESTADO_DOC_EN_FIRMA_PARTES);
            firmantes.stream().filter(f -> DocumentoFirmante.ESTADO_EXPIRADO.equals(f.getEstado()))
                    .forEach(f -> f.setEstado(DocumentoFirmante.ESTADO_PENDIENTE));
            reactivado = true;
        } else if (!DocumentoFirma.ESTADO_DOC_EN_FIRMA_PARTES.equals(documento.getEstadoDocumento())
                || DocumentoFirmante.ESTADO_RECHAZADO.equals(firmante.getEstado())
                || DocumentoFirmante.ESTADO_REVOCADO.equals(firmante.getEstado())) {
            throw new ConflictoNegocioException("Este proceso de firma ya está cerrado: no se puede reenviar el enlace.");
        }
        if (!signerTokenService.esSuTurno(firmante)) {
            throw new ConflictoNegocioException("Todavía no es su turno: primero debe firmar quien va antes.");
        }

        actualizarDestino(firmante);
        String token = signerTokenService.emitirToken(firmante);
        firmante.setEstado(DocumentoFirmante.ESTADO_NOTIFICADO);
        firmante.registrarReenvio(ahora);

        UsuarioInterno staff = usuarioInternoRepository.findById(staffId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Usuario no encontrado."));
        documentoTimelineService.registrarStaff(documento, DocumentoEvento.TIPO_RECORDATORIO_ENVIADO, staff,
                (reactivado ? "Proceso expirado reactivado. " : "")
                        + "Enlace de firma reenviado manualmente a " + firmante.getNombreCapturado() + ".");
        eventPublisher.publishEvent(new DocumentoListoParaFirmarEvent(firmante, sitioPublicoUrl + "/firmar/" + token));
    }

    // Anulado únicamente porque venció el plazo: es lo único que se puede reabrir. Un rechazo,
    // una cancelación o una invalidación son decisiones de alguien y se respetan.
    private boolean expiroPorPlazo(DocumentoFirma documento, DocumentoFirmante firmante) {
        if (!DocumentoFirma.ESTADO_DOC_ANULADO.equals(documento.getEstadoDocumento())
                || !DocumentoFirmante.ESTADO_EXPIRADO.equals(firmante.getEstado())) {
            return false;
        }
        boolean expirado = false;
        for (DocumentoEvento evento : documentoEventoRepository.findByDocumentoIdOrderBySecuenciaAsc(documento.getId())) {
            if (DocumentoEvento.TIPO_PROCESO_EXPIRADO.equals(evento.getTipoEvento())) {
                expirado = true;
            } else if (EVENTOS_QUE_CIERRAN_DEFINITIVAMENTE.contains(evento.getTipoEvento())) {
                expirado = false;
            }
        }
        return expirado;
    }

    // Si el correo o teléfono se corrigió en el CRM después de emitir, el reenvío va al nuevo.
    private void actualizarDestino(DocumentoFirmante firmante) {
        if (firmante.getClienteCrm() == null) {
            return;
        }
        String destino = DocumentoFirmante.CANAL_WHATSAPP.equals(firmante.getCanalNotificacion())
                ? firmante.getClienteCrm().getTelefono()
                : firmante.getClienteCrm().getCorreo();
        if (destino != null && !destino.isBlank()) {
            firmante.setDestinoNotificacion(destino.trim());
        }
    }
}
