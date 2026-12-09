package sie.siejuridicos.documento;

import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sie.siejuridicos.caso.Caso;
import sie.siejuridicos.caso.CasoRepository;
import sie.siejuridicos.common.exception.ConflictoNegocioException;
import sie.siejuridicos.common.exception.EntidadInvalidaException;
import sie.siejuridicos.common.exception.RecursoNoEncontradoException;
import sie.siejuridicos.crm.ClienteCrm;
import sie.siejuridicos.crm.ClienteCrmRepository;
import sie.siejuridicos.documento.dto.AsignarParteRequest;
import sie.siejuridicos.documento.dto.DocumentoFirmaListadoDto;
import sie.siejuridicos.documento.dto.DocumentoSeguimientoDto;
import sie.siejuridicos.usuario.RolUsuario;
import sie.siejuridicos.usuario.UsuarioInterno;
import sie.siejuridicos.usuario.UsuarioInternoRepository;

import java.util.List;
import java.util.UUID;

// API de administración del motor de firma -- pieza NUEVA, no existe en el motor de
// referencia (que recibe sus firmantes ya resueltos desde el flujo de audiencias de UCN).
// Aquí gerencia arma la solicitud completa en un solo paso: sube el documento, elige los
// abogados que deben firmar y las partes de la biblioteca de contactos (ClienteCrm) que
// deben firmar, con el canal de notificación de cada una.
@Service
public class DocumentoAdminService {

    private static final byte[] PDF_MAGIC = {'%', 'P', 'D', 'F', '-'};
    private static final long TAMANO_MAXIMO_PDF_BYTES = 20L * 1024 * 1024;

    private final DocumentoFirmaRepository documentoFirmaRepository;
    private final DocumentoFirmanteRepository documentoFirmanteRepository;
    private final DocumentoEventoRepository documentoEventoRepository;
    private final DocumentoOtpRepository documentoOtpRepository;
    private final DocumentoCambioSolicitudRepository documentoCambioSolicitudRepository;
    private final DocumentoVersionRepository documentoVersionRepository;
    private final DocumentoTimelineService documentoTimelineService;
    private final DocumentoEventoChainVerifier documentoEventoChainVerifier;
    private final DocumentoFirmaService documentoFirmaService;
    private final DocumentoSellaInfoService documentoSellaInfoService;
    private final EvidenceCertificateService evidenceCertificateService;
    private final EnvelopeEncryptionService envelopeEncryptionService;
    private final CodigoVerificacionCalculator codigoVerificacionCalculator;
    private final UsuarioInternoRepository usuarioInternoRepository;
    private final ClienteCrmRepository clienteCrmRepository;
    private final CasoRepository casoRepository;
    private final EntityManager entityManager;
    private final ReenvioEnlaceFirmaService reenvioEnlaceFirmaService;

    public DocumentoAdminService(DocumentoFirmaRepository documentoFirmaRepository,
                                  DocumentoFirmanteRepository documentoFirmanteRepository,
                                  DocumentoEventoRepository documentoEventoRepository,
                                  DocumentoOtpRepository documentoOtpRepository,
                                  DocumentoCambioSolicitudRepository documentoCambioSolicitudRepository,
                                  DocumentoVersionRepository documentoVersionRepository,
                                  DocumentoTimelineService documentoTimelineService,
                                  DocumentoEventoChainVerifier documentoEventoChainVerifier,
                                  DocumentoFirmaService documentoFirmaService,
                                  DocumentoSellaInfoService documentoSellaInfoService,
                                  EvidenceCertificateService evidenceCertificateService,
                                  EnvelopeEncryptionService envelopeEncryptionService,
                                  CodigoVerificacionCalculator codigoVerificacionCalculator,
                                  UsuarioInternoRepository usuarioInternoRepository,
                                  ClienteCrmRepository clienteCrmRepository,
                                  CasoRepository casoRepository,
                                  EntityManager entityManager,
                                  ReenvioEnlaceFirmaService reenvioEnlaceFirmaService) {
        this.reenvioEnlaceFirmaService = reenvioEnlaceFirmaService;
        this.documentoFirmaRepository = documentoFirmaRepository;
        this.documentoFirmanteRepository = documentoFirmanteRepository;
        this.documentoEventoRepository = documentoEventoRepository;
        this.documentoOtpRepository = documentoOtpRepository;
        this.documentoCambioSolicitudRepository = documentoCambioSolicitudRepository;
        this.documentoVersionRepository = documentoVersionRepository;
        this.documentoTimelineService = documentoTimelineService;
        this.documentoEventoChainVerifier = documentoEventoChainVerifier;
        this.documentoFirmaService = documentoFirmaService;
        this.documentoSellaInfoService = documentoSellaInfoService;
        this.evidenceCertificateService = evidenceCertificateService;
        this.envelopeEncryptionService = envelopeEncryptionService;
        this.codigoVerificacionCalculator = codigoVerificacionCalculator;
        this.usuarioInternoRepository = usuarioInternoRepository;
        this.clienteCrmRepository = clienteCrmRepository;
        this.casoRepository = casoRepository;
        this.entityManager = entityManager;
    }

    @Transactional
    public DocumentoFirmaListadoDto crear(byte[] pdf, String nombre, Long casoId, List<Long> abogadoIds,
                                           List<Long> gerenteIds, List<AsignarParteRequest> partes, Long gerenteId) {
        return crear(pdf, nombre, casoId, abogadoIds, gerenteIds, partes, gerenteId, true);
    }

    // emisorFirma: si quien emite firma el documento. Ninguna firma interna es obligatoria:
    // pueden firmar solo las partes, o solo abogados, o cualquier combinación, pero siempre
    // tiene que haber al menos un firmante.
    @Transactional
    public DocumentoFirmaListadoDto crear(byte[] pdf, String nombre, Long casoId, List<Long> abogadoIds,
                                           List<Long> gerenteIds, List<AsignarParteRequest> partes, Long gerenteId,
                                           boolean emisorFirma) {
        validarPdf(pdf);
        if (nombre == null || nombre.isBlank()) {
            throw new EntidadInvalidaException("El documento necesita un nombre.");
        }

        UsuarioInterno gerente = usuarioInternoRepository.findById(gerenteId)
                .orElseThrow(() -> new RecursoNoEncontradoException("No se encontró el usuario autenticado."));

        Caso caso = null;
        if (casoId != null) {
            caso = casoRepository.findById(casoId)
                    .orElseThrow(() -> new RecursoNoEncontradoException("No se encontró el caso indicado."));
        }

        List<UsuarioInterno> abogados = (abogadoIds == null ? List.<Long>of() : abogadoIds).stream()
                .map(id -> {
                    UsuarioInterno u = usuarioInternoRepository.findById(id)
                            .orElseThrow(() -> new RecursoNoEncontradoException("No se encontró el usuario interno " + id + "."));
                    if (u.getRol() != RolUsuario.ABOGADO) {
                        throw new EntidadInvalidaException(u.getNombre() + " no tiene rol de abogado.");
                    }
                    if (!u.isActivo()) {
                        throw new EntidadInvalidaException(u.getNombre() + " no está activo.");
                    }
                    return u;
                })
                .toList();

        // Pedido explícito del usuario: "en abogados pon tambien opcional las firmas de los
        // gerentes" -- quien emite (gerente, arriba) SIEMPRE firma, sin cambios; esto es
        // para los DEMÁS ADMIN_GENERAL activos que gerencia quiera sumar como firmantes
        // adicionales de este documento puntual, igual de opcional que los abogados.
        // distinct() por si el frontend llegara a mandar el mismo id dos veces -- un
        // firmante duplicado rompería la cuenta "cada firmante firma exactamente una vez"
        // del motor.
        List<UsuarioInterno> otrosGerentes = (gerenteIds == null ? List.<Long>of() : gerenteIds).stream()
                .distinct()
                .filter(id -> !id.equals(gerenteId))
                .map(id -> {
                    UsuarioInterno u = usuarioInternoRepository.findById(id)
                            .orElseThrow(() -> new RecursoNoEncontradoException("No se encontró el usuario interno " + id + "."));
                    if (u.getRol() != RolUsuario.ADMIN_GENERAL) {
                        throw new EntidadInvalidaException(u.getNombre() + " no tiene rol de gerente.");
                    }
                    if (!u.isActivo()) {
                        throw new EntidadInvalidaException(u.getNombre() + " no está activo.");
                    }
                    return u;
                })
                .toList();

        List<DocumentoFirmaService.ParteAFirmar> partesAFirmar = (partes == null ? List.<AsignarParteRequest>of() : partes).stream()
                .map(p -> {
                    ClienteCrm cliente = clienteCrmRepository.findById(p.clienteCrmId())
                            .orElseThrow(() -> new RecursoNoEncontradoException("No se encontró el contacto " + p.clienteCrmId() + "."));
                    String canal = p.canal();
                    if (!DocumentoFirmante.CANAL_EMAIL.equals(canal) && !DocumentoFirmante.CANAL_WHATSAPP.equals(canal)) {
                        throw new EntidadInvalidaException("Canal de notificación inválido para " + cliente.getNombre() + ".");
                    }
                    String destino = DocumentoFirmante.CANAL_EMAIL.equals(canal) ? cliente.getCorreo() : cliente.getTelefono();
                    if (destino == null || destino.isBlank()) {
                        throw new EntidadInvalidaException(cliente.getNombre() + " no tiene "
                                + (DocumentoFirmante.CANAL_EMAIL.equals(canal) ? "correo" : "teléfono") + " registrado.");
                    }
                    // El documento final SIEMPRE se entrega por correo al terminar (ver
                    // DocumentoNotificacionListener), sin importar el canal del enlace en
                    // vivo -- por eso el correo es obligatorio para TODAS las partes, no
                    // solo para las que eligieron canal EMAIL.
                    if (cliente.getCorreo() == null || cliente.getCorreo().isBlank()) {
                        throw new EntidadInvalidaException(cliente.getNombre()
                                + " necesita un correo registrado para poder recibir el documento final firmado.");
                    }
                    // Sin número registrado la parte no puede pasar la verificación de identidad.
                    if (cliente.getCedulaNit() == null || cliente.getCedulaNit().isBlank()) {
                        throw new EntidadInvalidaException(cliente.getNombre()
                                + " necesita cédula o NIT registrado para poder firmar.");
                    }
                    return new DocumentoFirmaService.ParteAFirmar(cliente, canal);
                })
                .toList();

        if (!emisorFirma && abogados.isEmpty() && otrosGerentes.isEmpty() && partesAFirmar.isEmpty()) {
            throw new EntidadInvalidaException("Elige al menos una persona que firme: una parte, un abogado o un gerente.");
        }

        DocumentoFirma documento = new DocumentoFirma(caso, gerente, nombre.trim(), "application/pdf", pdf);
        documento = documentoFirmaRepository.save(documento);

        documentoTimelineService.registrarStaff(documento, DocumentoEvento.TIPO_DILIGENCIADO, gerente,
                "Documento '" + documento.getNombre() + "' subido por " + gerente.getNombre() + ".");

        long numeroSecuencia = documentoFirmaRepository.siguienteNumeroSecuencia();
        documento.setNumeroSecuencia(numeroSecuencia);
        documento.setCodigoVerificacion(codigoVerificacionCalculator.calcular(documento.getId(), numeroSecuencia));
        documento.setHashContenido(HashUtil.sha256Hex(pdf));
        documento = documentoFirmaRepository.save(documento);

        documentoFirmaService.procesarEmision(documento, emisorFirma ? gerente : null, abogados, otrosGerentes, partesAFirmar);

        return DocumentoFirmaListadoDto.from(documento);
    }

    private void validarPdf(byte[] pdf) {
        if (pdf == null || pdf.length == 0) {
            throw new EntidadInvalidaException("El archivo está vacío.");
        }
        if (pdf.length > TAMANO_MAXIMO_PDF_BYTES) {
            throw new EntidadInvalidaException("El archivo supera el tamaño máximo permitido (20MB).");
        }
        if (pdf.length < PDF_MAGIC.length) {
            throw new EntidadInvalidaException("El archivo no es un PDF válido.");
        }
        for (int i = 0; i < PDF_MAGIC.length; i++) {
            if (pdf[i] != PDF_MAGIC[i]) {
                throw new EntidadInvalidaException("El archivo no es un PDF válido.");
            }
        }
    }

    @Transactional(readOnly = true)
    public List<DocumentoFirmaListadoDto> listar(String estado, boolean archivados) {
        List<DocumentoFirma> documentos = (estado == null || estado.isBlank())
                ? documentoFirmaRepository.findTop200ByArchivadoOrderByFechaCreacionDesc(archivados)
                : documentoFirmaRepository.findByEstadoDocumentoAndArchivadoOrderByFechaCreacionDesc(estado, archivados);
        return documentos.stream().map(DocumentoFirmaListadoDto::from).toList();
    }

    @Transactional(readOnly = true)
    public DocumentoSeguimientoDto seguimiento(UUID documentoId) {
        DocumentoFirma documento = obtener(documentoId);
        List<DocumentoFirmante> firmantes = documentoFirmanteRepository.findByDocumentoIdOrderByOrdenAsc(documentoId);
        List<DocumentoEvento> eventos = documentoEventoRepository.findByDocumentoIdOrderBySecuenciaAsc(documentoId);
        ResultadoVerificacionCadena cadena = documentoEventoChainVerifier.verificar(documento);
        return DocumentoSeguimientoDto.from(documento, firmantes, eventos, cadena);
    }

    // Imagen PNG de la firma manuscrita que dejó un firmante, para que el panel permita
    // revisar la trazabilidad (quién ya firmó y cómo quedó su firma). Valida que el
    // firmante pertenezca al documento pedido.
    // Archivar sirve para cualquier documento, en cualquier estado:
    // - Firmado (completado): sigue siendo válido, pero mientras esté archivado no se puede
    //   descargar ni abrir, ni desde el panel ni con los enlaces de las partes.
    // - En proceso de firma: el proceso se interrumpe. Los enlaces dejan de funcionar y no se
    //   envían recordatorios ni corre el plazo de vencimiento. Al desarchivar, continúa.
    // - Anulado o cancelado: queda fuera del listado principal.
    // No cambia el estado legal ni la evidencia, y cada acción queda en la línea de tiempo.
    @Transactional
    public DocumentoFirmaListadoDto archivar(UUID documentoId, Long staffId) {
        DocumentoFirma documento = obtener(documentoId);
        if (documento.isArchivado()) {
            return DocumentoFirmaListadoDto.from(documento);
        }
        UsuarioInterno staff = obtenerStaff(staffId);
        String estado = documento.getEstadoDocumento();
        String efecto;
        if (List.of(DocumentoFirma.ESTADO_DOC_SELLADO, DocumentoFirma.ESTADO_DOC_REMITIDO,
                DocumentoFirma.ESTADO_DOC_ENCRIPTADO).contains(estado)) {
            efecto = "Documento firmado archivado: mientras esté archivado no se puede descargar ni acceder a él, "
                    + "ni por el panel ni por los enlaces de las partes.";
        } else if (List.of(DocumentoFirma.ESTADO_DOC_ANULADO, DocumentoFirma.ESTADO_DOC_CANCELADO).contains(estado)) {
            efecto = "Documento " + estado + " archivado: sale del listado principal.";
        } else {
            efecto = "Proceso de firma interrumpido al archivar: los enlaces de las partes dejan de funcionar y "
                    + "no se envían recordatorios. Al desarchivar, el proceso continúa.";
        }
        documento.archivar();
        documentoTimelineService.registrarStaff(documento, DocumentoEvento.TIPO_DOCUMENTO_ARCHIVADO, staff,
                "Archivado por " + staff.getNombre() + ". " + efecto);
        return DocumentoFirmaListadoDto.from(documento);
    }

    // Al desarchivar un proceso en curso, continúa donde iba: se le reenvía un enlace nuevo a la
    // parte a quien le tocaba firmar (el anterior pudo vencer o quedó invalidado) y el plazo
    // de vencimiento vuelve a empezar. Un documento firmado vuelve a estar disponible.
    @Transactional
    public DocumentoFirmaListadoDto desarchivar(UUID documentoId, Long staffId) {
        DocumentoFirma documento = obtener(documentoId);
        if (!documento.isArchivado()) {
            return DocumentoFirmaListadoDto.from(documento);
        }
        UsuarioInterno staff = obtenerStaff(staffId);
        documento.desarchivar();
        String estado = documento.getEstadoDocumento();
        String detalle = "Desarchivado por " + staff.getNombre() + ".";
        if (DocumentoFirma.ESTADO_DOC_EN_FIRMA_PARTES.equals(estado)) {
            DocumentoFirmante enTurno = documentoFirmanteRepository.findByDocumentoIdOrderByOrdenAsc(documentoId).stream()
                    .filter(f -> !f.estaResuelto()).findFirst().orElse(null);
            if (enTurno != null && enTurno.esParteExterna()) {
                try {
                    reenvioEnlaceFirmaService.reenviar(documentoId, enTurno.getId(), staffId);
                    detalle += " El proceso continúa: se envió un enlace nuevo a " + enTurno.getNombreCapturado() + ".";
                } catch (ConflictoNegocioException ex) {
                    detalle += " El proceso continúa; no se pudo reenviar el enlace automáticamente ("
                            + ex.getMessage() + ") y se puede reenviar desde el detalle.";
                }
            }
        } else if (DocumentoFirma.ESTADO_DOC_EMITIDO.equals(estado)) {
            documentoFirmaService.intentarFirmarYSellar(documento);
            detalle += " El proceso continúa.";
        } else if (List.of(DocumentoFirma.ESTADO_DOC_SELLADO, DocumentoFirma.ESTADO_DOC_REMITIDO,
                DocumentoFirma.ESTADO_DOC_ENCRIPTADO).contains(estado)) {
            detalle += " El documento vuelve a estar disponible para descargar.";
        }
        documentoTimelineService.registrarStaff(documento, DocumentoEvento.TIPO_DOCUMENTO_DESARCHIVADO, staff, detalle);
        return DocumentoFirmaListadoDto.from(documento);
    }

    private UsuarioInterno obtenerStaff(Long staffId) {
        return usuarioInternoRepository.findById(staffId)
                .orElseThrow(() -> new RecursoNoEncontradoException("No se encontró el usuario autenticado."));
    }

    private void exigirNoArchivado(DocumentoFirma documento) {
        if (documento.isArchivado()) {
            throw new ConflictoNegocioException(
                    "Este documento está archivado: desarchívalo para poder descargarlo o abrirlo.");
        }
    }

    @Transactional(readOnly = true)
    public byte[] firmaDeFirmante(UUID documentoId, UUID firmanteId) {
        DocumentoFirmante firmante = documentoFirmanteRepository.findById(firmanteId)
                .filter(f -> f.getDocumento().getId().equals(documentoId))
                .orElseThrow(() -> new RecursoNoEncontradoException("No se encontró el firmante."));
        exigirNoArchivado(firmante.getDocumento());
        byte[] imagen = firmante.getFirmaImagenPng();
        if (imagen == null || imagen.length == 0) {
            throw new RecursoNoEncontradoException("Este firmante todavía no tiene una firma registrada.");
        }
        return imagen;
    }

    @Transactional(readOnly = true)
    public byte[] descargar(UUID documentoId, boolean conHojaCierre) {
        DocumentoFirma documento = obtener(documentoId);
        exigirNoArchivado(documento);
        byte[] contenido = envelopeEncryptionService.leerContenido(documento);
        if (!conHojaCierre) {
            return contenido;
        }
        return documentoSellaInfoService.anexarHojaCierreParaDescargaManual(documento, contenido);
    }

    @Transactional(readOnly = true)
    public byte[] certificadoEvidencia(UUID documentoId) {
        exigirNoArchivado(obtener(documentoId));
        return evidenceCertificateService.generarConsolidadoPorDocumento(documentoId);
    }

    // Pedido explícito del usuario: una forma de cancelar el proceso de firma desde el
    // panel (sin que nadie haya rechazado firmar) -- ver DocumentoFirmaService#cancelar
    // para por qué usa su propio estado CANCELADO en vez de reutilizar ANULADO.
    @Transactional
    public DocumentoFirmaListadoDto cancelar(UUID documentoId, String motivo, Long staffId) {
        if (motivo == null || motivo.isBlank()) {
            throw new EntidadInvalidaException("Indica el motivo de la cancelación.");
        }
        DocumentoFirma documento = obtener(documentoId);
        UsuarioInterno staff = usuarioInternoRepository.findById(staffId)
                .orElseThrow(() -> new RecursoNoEncontradoException("No se encontró el usuario autenticado."));
        documentoFirmaService.cancelar(documento, staff, motivo.trim());
        return DocumentoFirmaListadoDto.from(documento);
    }

    // Pedido explícito del usuario: tras cancelar un proceso (o si una parte rechazó
    // firmar), poder eliminarlo por completo del sistema -- a propósito solo para esos dos
    // estados terminales "nunca llegó a ser un documento legal completo". Un documento ya
    // ENCRIPTADO (sellado con PAdES + RFC 3161 + cadena de eventos) NUNCA se puede eliminar
    // por aquí: es evidencia legal real, para eso existe el sistema de solicitudes de
    // cambio con doble confirmación (ver DocumentChangeRequestService), no un borrado
    // irreversible de un clic. Borra en el orden correcto para no violar las llaves
    // foráneas: OTP (por firmante) -> eventos -> solicitudes de cambio -> versiones ->
    // firmantes -> el documento mismo.
    @Transactional
    public void eliminar(UUID documentoId) {
        DocumentoFirma documento = obtener(documentoId);
        if (!DocumentoFirma.ESTADO_DOC_CANCELADO.equals(documento.getEstadoDocumento())
                && !DocumentoFirma.ESTADO_DOC_ANULADO.equals(documento.getEstadoDocumento())) {
            throw new EntidadInvalidaException(
                    "Solo se pueden eliminar documentos cancelados o anulados (estado actual: "
                            + documento.getEstadoDocumento() + "). Cancélalo primero.");
        }

        List<DocumentoFirmante> firmantes = documentoFirmanteRepository.findByDocumentoIdOrderByOrdenAsc(documentoId);
        List<UUID> firmanteIds = firmantes.stream().map(DocumentoFirmante::getId).toList();

        if (!firmanteIds.isEmpty()) {
            documentoOtpRepository.deleteByFirmanteIdIn(firmanteIds);
        }
        // documento_eventos es append-only a nivel de base de datos (ver
        // V53__documento_eventos_append_only.sql): un UPDATE/DELETE normal lo rechaza. Esta
        // es la única vía legítima del sistema para borrar eventos -- un documento que nunca
        // llegó a completarse, nunca uno ya SELLADO/ENCRIPTADO (ver guard arriba) -- así que
        // se marca explícitamente con SET LOCAL, que vive solo dentro de esta transacción y
        // se resetea solo al terminar, sin dejar ninguna puerta abierta permanente.
        entityManager.createNativeQuery("SET LOCAL app.documento_eventos.permitir_borrado = 'on'").executeUpdate();
        entityManager.createNativeQuery("DELETE FROM documento_eventos_checkpoints WHERE documento_id = :docId")
                .setParameter("docId", documentoId)
                .executeUpdate();
        documentoEventoRepository.deleteByDocumentoId(documentoId);
        documentoCambioSolicitudRepository.deleteByDocumentoId(documentoId);
        documentoVersionRepository.deleteByDocumentoId(documentoId);
        documentoFirmanteRepository.deleteByDocumentoId(documentoId);
        documentoFirmaRepository.delete(documento);
    }

    private DocumentoFirma obtener(UUID id) {
        return documentoFirmaRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("No se encontró el documento solicitado."));
    }
}
