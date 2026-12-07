package sie.siejuridicos.documento;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import sie.siejuridicos.correo.EmailService;
import sie.siejuridicos.documento.events.FirmaStaffFaltanteEvent;
import sie.siejuridicos.documento.events.ParteFirmoEvent;
import sie.siejuridicos.documento.events.ProcesoFirmaCerradoEvent;
import sie.siejuridicos.usuario.RolUsuario;
import sie.siejuridicos.usuario.UsuarioInternoRepository;

import java.util.List;

// Avisos de avance y cierre del proceso de firma. El enlace, el código y el documento final los
// despacha DocumentoNotificacionListener. Todo sale solo cuando el cambio ya quedó confirmado.
@Component
public class AvisosProcesoFirmaListener {

    private final DocumentoFirmaRepository documentoFirmaRepository;
    private final DocumentoFirmanteRepository documentoFirmanteRepository;
    private final UsuarioInternoRepository usuarioInternoRepository;
    private final EmailService emailService;

    public AvisosProcesoFirmaListener(DocumentoFirmaRepository documentoFirmaRepository,
                                      DocumentoFirmanteRepository documentoFirmanteRepository,
                                      UsuarioInternoRepository usuarioInternoRepository,
                                      EmailService emailService) {
        this.documentoFirmaRepository = documentoFirmaRepository;
        this.documentoFirmanteRepository = documentoFirmanteRepository;
        this.usuarioInternoRepository = usuarioInternoRepository;
        this.emailService = emailService;
    }

    // Solo mientras falten firmas: cuando firma el último, el documento final ya es el aviso.
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    public void alFirmarUnaParte(ParteFirmoEvent evento) {
        List<DocumentoFirmante> firmantes = firmantes(evento.documentoId());
        List<DocumentoFirmante> partes = firmantes.stream().filter(DocumentoFirmante::esParteExterna).toList();
        List<DocumentoFirmante> pendientes = partes.stream()
                .filter(f -> !DocumentoFirmante.ESTADO_FIRMADO.equals(f.getEstado())).toList();
        if (pendientes.isEmpty()) {
            return;
        }
        String documento = nombre(evento.documentoId());
        DocumentoFirmante quienFirmo = partes.stream().filter(f -> f.getId().equals(evento.firmanteId()))
                .findFirst().orElseThrow();

        avisar(quienFirmo.getNombreCapturado(), correoDe(quienFirmo), "Recibimos tu firma - " + documento,
                "Tu firma del documento \"" + documento + "\" quedó registrada.",
                "Faltan " + pendientes.size() + " firma(s). Cuando todas las partes firmen recibirás en este correo el "
                        + "documento sellado.");

        String avance = quienFirmo.getNombreCapturado() + " firmó el documento \"" + documento + "\" ("
                + (partes.size() - pendientes.size()) + " de " + partes.size() + " partes).";
        String turno = "Ahora es el turno de " + pendientes.get(0).getNombreCapturado()
                + ", que ya recibió su enlace.";
        firmantes.stream().filter(DocumentoFirmante::esStaff).forEach(staff ->
                avisar(staff.getNombreCapturado(), correoDe(staff), "Avance de firma - " + documento, avance, turno));
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    public void alCerrarseSinCompletar(ProcesoFirmaCerradoEvent evento) {
        String documento = nombre(evento.documentoId());
        String causa = switch (evento.causa()) {
            case RECHAZADO -> "Una de las partes decidió no firmarlo.";
            case CANCELADO -> "SIE Jurídicos canceló el trámite.";
            case EXPIRADO -> "Venció el plazo para completar las firmas.";
        };
        // Solo a quienes llegaron a participar (recibieron enlace); quien rechazó ya lo sabe.
        firmantes(evento.documentoId()).stream()
                .filter(DocumentoFirmante::esParteExterna)
                .filter(f -> f.getEnlaceEmitidoEn() != null)
                .filter(f -> !DocumentoFirmante.ESTADO_RECHAZADO.equals(f.getEstado()))
                .forEach(f -> avisar(f.getNombreCapturado(), correoDe(f), "Proceso de firma sin efecto - " + documento,
                        "El proceso de firma del documento \"" + documento + "\" quedó sin efecto. " + causa,
                        "No necesitas hacer nada: los enlaces anteriores ya no funcionan. Si tienes dudas, "
                                + "comunícate con nosotros."));

        // El rechazo ya alerta a gerencia (DocumentoFirmaRechazadaAlertaListener) y la cancelación la
        // hace gerencia; el vencimiento ocurre solo y nadie se enteraba.
        if (evento.causa() == ProcesoFirmaCerradoEvent.Causa.EXPIRADO) {
            usuarioInternoRepository.findByRolAndActivoTrue(RolUsuario.ADMIN_GENERAL).forEach(admin ->
                    avisar(admin.getNombre(), admin.getCorreo(), "Proceso de firma vencido - " + documento,
                            "El documento \"" + documento + "\" venció sin que todas las partes firmaran.",
                            "Puedes reactivarlo desde el panel, en Documentos, con \"Reenviar enlace de firma\"."));
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    public void alFaltarFirmaDeStaff(FirmaStaffFaltanteEvent evento) {
        String documento = nombre(evento.documentoId());
        firmantes(evento.documentoId()).stream()
                .filter(DocumentoFirmante::esStaff)
                .filter(f -> f.getStaff().getFirmaPng() == null)
                .forEach(f -> avisar(f.getNombreCapturado(), correoDe(f), "Falta tu firma - " + documento,
                        "El documento \"" + documento + "\" no puede avanzar porque aún no has cargado tu firma.",
                        "Ingresa al panel, en tu perfil, y cárgala. Las partes recibirán su enlace automáticamente."));
    }

    private List<DocumentoFirmante> firmantes(java.util.UUID documentoId) {
        return documentoFirmanteRepository.findByDocumentoIdOrderByOrdenAsc(documentoId);
    }

    private String nombre(java.util.UUID documentoId) {
        return documentoFirmaRepository.findById(documentoId).orElseThrow().getNombre();
    }

    static String correoDe(DocumentoFirmante firmante) {
        if (firmante.esStaff()) {
            return firmante.getStaff().getCorreo();
        }
        return firmante.getClienteCrm() != null ? firmante.getClienteCrm().getCorreo() : null;
    }

    private void avisar(String nombre, String correo, String asunto, String mensaje, String detalle) {
        if (correo != null && !correo.isBlank()) {
            emailService.enviarAvisoProcesoFirma(nombre, correo, asunto, mensaje, detalle);
        }
    }
}
