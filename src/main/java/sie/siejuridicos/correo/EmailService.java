package sie.siejuridicos.correo;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import sie.siejuridicos.articulo.Articulo;
import sie.siejuridicos.articulo.TipoContenido;
import sie.siejuridicos.configuracion.ClaveConfiguracionEnvio;
import sie.siejuridicos.configuracion.ConfiguracionEnviosService;
import sie.siejuridicos.marketing.SuscriptorMarketing;
import sie.siejuridicos.registro.CanalEnvio;
import sie.siejuridicos.registro.RegistroEnvioService;
import sie.siejuridicos.registro.TipoEnvio;
import sie.siejuridicos.solicitud.Solicitud;
import sie.siejuridicos.solicitud.TipoReunion;
import sie.siejuridicos.usuario.UsuarioInterno;

import java.io.UnsupportedEncodingException;
import java.time.Year;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

// Cada método es @Async y atrapa sus propios errores: el envío de correo es un efecto
// secundario, nunca debe hacer fallar la operación principal (crear solicitud, agendar
// cita) ni bloquear la respuesta HTTP mientras se conecta al servidor SMTP.
//
// Todos los correos pasan por plantilla(): encabezado con el logo real de la firma,
// cuerpo específico de cada método, y pie de marca con sello e información de contacto.
// El logo y el sello se cargan una sola vez al construir el servicio (no en cada envío)
// y se embeben como imágenes inline (Content-ID), no como enlaces a una URL externa: así
// se ven desde el primer segundo en clientes de correo que bloquean imágenes remotas por
// defecto (Outlook, Gmail en la vista previa), en vez de mostrar un hueco roto hasta que
// el destinatario decide "mostrar imágenes".
@Service
public class EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailService.class);
    private static final DateTimeFormatter FORMATO_FECHA_CITA =
            DateTimeFormatter.ofPattern("EEEE d 'de' MMMM 'de' yyyy 'a las' h:mm a", Locale.of("es", "CO"));

    private static final String CID_LOGO = "logoFirma";
    private static final String CID_SELLO = "selloFirma";
    private static final String COLOR_DORADO = "#D9A925";
    private static final String COLOR_FONDO_PAGINA = "#EDE9E0";
    private static final String COLOR_TEXTO = "#2B2620";
    private static final String COLOR_PIE_FONDO = "#181611";
    private static final String COLOR_PIE_TEXTO_SUAVE = "#B9B2A2";
    private static final String COLOR_PIE_TEXTO_TENUE = "#736C5C";

    private final JavaMailSender mailSender;
    private final String remitente;
    private final String correoAdmin;
    private final String correoGerencia;
    private final String correoAvisoRedes;
    private final String nombreFirma;
    private final String sitioWeb;
    private final String whatsappUrl;
    private final String telefono;
    private final String ciudad;
    private final Resource logoResource;
    private final Resource selloResource;
    private final boolean bloqueoTotalClientes;
    private final RegistroEnvioService registroEnvioService;
    private final ConfiguracionEnviosService configuracionEnviosService;

    public EmailService(JavaMailSender mailSender,
                         RegistroEnvioService registroEnvioService,
                         ConfiguracionEnviosService configuracionEnviosService,
                         @Value("${app.correo.remitente}") String remitente,
                         @Value("${app.correo.admin}") String correoAdmin,
                         @Value("${app.correo.gerencia}") String correoGerencia,
                         @Value("${app.redes-sociales.correo-aviso}") String correoAvisoRedes,
                         @Value("${app.firma.nombre}") String nombreFirma,
                         @Value("${app.firma.sitio-web}") String sitioWeb,
                         @Value("${app.firma.whatsapp:}") String whatsappUrl,
                         @Value("${app.firma.telefono:}") String telefono,
                         @Value("${app.firma.ciudad:}") String ciudad,
                         @Value("${app.bloqueo-total-clientes:true}") boolean bloqueoTotalClientes) {
        this.mailSender = mailSender;
        this.registroEnvioService = registroEnvioService;
        this.configuracionEnviosService = configuracionEnviosService;
        this.remitente = remitente;
        this.correoAdmin = correoAdmin;
        this.correoGerencia = correoGerencia;
        this.correoAvisoRedes = correoAvisoRedes;
        this.nombreFirma = nombreFirma;
        this.sitioWeb = sitioWeb;
        this.whatsappUrl = whatsappUrl;
        this.telefono = telefono;
        this.ciudad = ciudad;
        this.logoResource = new ClassPathResource("correo/logo.png");
        this.selloResource = new ClassPathResource("correo/sello.png");
        this.bloqueoTotalClientes = bloqueoTotalClientes;
        if (bloqueoTotalClientes) {
            log.warn("==========================================================================");
            log.warn(" [SEGURIDAD ACTIVA] app.bloqueo-total-clientes=true");
            log.warn(" EmailService QUEDA 100% BLOQUEADO: Cero correos a clientes reales.");
            log.warn("==========================================================================");
        }
    }

    @Async
    public void enviarConfirmacionYPromocionSolicitud(Solicitud solicitud) {
        String cuerpo = """
                <p style="margin:0 0 16px;">Hola %s,</p>
                <p style="margin:0 0 16px;">Gracias por escribirnos. Hemos recibido tu solicitud y uno de
                nuestros abogados la revisará a la brevedad para ponerse en contacto contigo.</p>
                <table role="presentation" cellpadding="0" cellspacing="0" style="width:100%%;margin:0 0 16px;background-color:#F7F4EC;border-left:3px solid {{DORADO}};">
                <tr><td style="padding:14px 18px;">
                <p style="margin:0 0 4px;font-size:11px;text-transform:uppercase;letter-spacing:0.6px;color:{{DORADO}};font-family:Arial,Helvetica,sans-serif;">Mensaje recibido</p>
                <p style="margin:0;">%s</p>
                </td></tr>
                </table>
                %s
                <p style="margin:0 0 8px;">Mientras tanto, te contamos que en %s acompañamos a nuestros
                clientes en:</p>
                <ul style="margin:0 0 16px;padding-left:20px;">
                    <li>Derecho Laboral</li>
                    <li>Derecho de Familia</li>
                    <li>Derecho Civil</li>
                    <li>Derecho Mercantil</li>
                    <li>Derecho Administrativo</li>
                    <li>Derecho Constitucional</li>
                </ul>
                <p style="margin:0 0 20px;">Puedes conocer más sobre nuestro trabajo en
                <a href="%s" style="color:{{DORADO}};">%s</a>.</p>
                %s
                """.replace("{{DORADO}}", COLOR_DORADO)
                .formatted(
                        escaparHtml(solicitud.getNombre()),
                        escaparHtml(solicitud.getMensaje()),
                        botonWhatsapp(),
                        nombreFirma, sitioWeb, sitioWeb,
                        firmaCierre()
                );
        boolean exito = enviarHtml(solicitud.getCorreo(), "Hemos recibido tu solicitud - " + nombreFirma, cuerpo);
        registroEnvioService.registrar(CanalEnvio.EMAIL, TipoEnvio.SOLICITUD_CONFIRMACION,
                solicitud.getNombre(), solicitud.getCorreo(), "Confirmación de solicitud recibida", exito);
    }

    @Async
    public void enviarNotificacionAdminNuevaSolicitud(Solicitud solicitud) {
        String cuerpo = """
                <p style="margin:0 0 12px;">Llegó una nueva solicitud desde <strong>%s</strong>.</p>
                <table role="presentation" cellpadding="0" cellspacing="0" style="width:100%%;margin:0 0 16px;border-collapse:collapse;">
                    <tr><td style="padding:6px 0;border-bottom:1px solid #E4DFD1;color:#736C5C;width:120px;">Nombre</td><td style="padding:6px 0;border-bottom:1px solid #E4DFD1;">%s</td></tr>
                    <tr><td style="padding:6px 0;border-bottom:1px solid #E4DFD1;color:#736C5C;">Correo</td><td style="padding:6px 0;border-bottom:1px solid #E4DFD1;">%s</td></tr>
                    <tr><td style="padding:6px 0;border-bottom:1px solid #E4DFD1;color:#736C5C;">Teléfono</td><td style="padding:6px 0;border-bottom:1px solid #E4DFD1;">%s</td></tr>
                    <tr><td style="padding:6px 0;color:#736C5C;vertical-align:top;">Mensaje</td><td style="padding:6px 0;">%s</td></tr>
                </table>
                <p style="margin:0;">Revísala en el panel administrativo para darle seguimiento.</p>
                """.formatted(
                solicitud.getOrigen(),
                escaparHtml(solicitud.getNombre()),
                escaparHtml(solicitud.getCorreo()),
                solicitud.getTelefono() == null ? "(no proporcionado)" : escaparHtml(solicitud.getTelefono()),
                escaparHtml(solicitud.getMensaje())
        );
        boolean exito = enviarHtml(correoAdmin, "Nueva solicitud: " + solicitud.getNombre(), cuerpo);
        registroEnvioService.registrar(CanalEnvio.EMAIL, TipoEnvio.NOTIFICACION_INTERNA,
                null, correoAdmin, "Nueva solicitud recibida", exito);
    }

    // Respuesta manual que un abogado/admin manda desde el "buzón" de una solicitud en el
    // panel (POST /api/admin/solicitudes/{id}/responder): a diferencia de los correos
    // automáticos de arriba, el asunto y el cuerpo los escribe la persona en el panel -- igual
    // pasa por la misma plantilla() de marca (logo, sello, pie) para que el cliente reciba algo
    // con la misma identidad visual que el resto de correos de la firma, no un mailto: en texto
    // plano suelto. Siempre va con copia a gerencia (ver app.correo.gerencia) -- pedido
    // explícito del usuario, para que gerencia quede al tanto de toda respuesta que se le
    // manda a un cliente sin que quien responde tenga que acordarse de copiarla a mano.
    // Síncrono (no @Async) porque el panel necesita saber de inmediato si de verdad se envió,
    // para no mostrarle "enviado" al abogado cuando en realidad el SMTP falló.
    public boolean enviarRespuestaSolicitud(Solicitud solicitud, String asunto, String cuerpoMensaje) {
        if (asunto == null || asunto.isBlank() || cuerpoMensaje == null || cuerpoMensaje.isBlank()) {
            log.warn("Se intentó responder la solicitud {} sin asunto o sin mensaje -- se canceló el envío.",
                    solicitud.getId());
            return false;
        }
        // Insignia + nota de cierre que identifican este correo como una respuesta personal
        // de Gerencia, escrita a mano -- pedido explícito del usuario: el cliente debe poder
        // distinguir esto de inmediato de los correos automáticos de arriba (confirmación,
        // recordatorio, etc.), que nunca llevan esta insignia.
        String insignia = """
                <table role="presentation" cellpadding="0" cellspacing="0" style="width:100%%;margin:0 0 18px;">
                <tr><td style="border-left:3px solid %s;padding:2px 0 2px 16px;">
                <p style="margin:0;font-size:11px;text-transform:uppercase;letter-spacing:0.6px;color:%s;font-family:Arial,Helvetica,sans-serif;">Respuesta personal de Gerencia</p>
                </td></tr>
                </table>
                """.formatted(COLOR_DORADO, COLOR_DORADO);
        String notaFirmadaAMano = """
                <p style="margin:20px 0 0;padding-top:14px;border-top:1px solid #E4DFD1;font-size:12px;color:#736C5C;">
                Este mensaje fue redactado personalmente por Gerencia en atención a tu solicitud -- no es una
                respuesta automática.</p>
                """;
        String cuerpo = """
                <p style="margin:0 0 16px;">Hola %s,</p>
                %s
                %s
                %s
                %s
                """.formatted(
                escaparHtml(solicitud.getNombre()),
                insignia,
                escaparHtmlConParrafos(cuerpoMensaje),
                firmaCierreGerencia(),
                notaFirmadaAMano
        );
        boolean exito = enviarHtml(solicitud.getCorreo(), correoGerencia, asunto, cuerpo, false);
        registroEnvioService.registrar(CanalEnvio.EMAIL, TipoEnvio.SOLICITUD_RESPUESTA,
                solicitud.getNombre(), solicitud.getCorreo(), asunto, exito);
        return exito;
    }

    // true solo si de verdad hay algo que mostrar para el tipo de reunión guardado: una
    // reunión creada antes de que existiera este campo podría no tener ni link ni lugar --
    // se prefiere degradar con gracia (omitir el bloque) a que un correo transaccional falle
    // por un NullPointerException en formatted().
    private boolean hayDetalleDeAcceso(Solicitud solicitud) {
        if (solicitud.getTipoReunion() == TipoReunion.PRESENCIAL) {
            return solicitud.getLugarReunion() != null && !solicitud.getLugarReunion().isBlank();
        }
        return solicitud.getLinkReunion() != null && !solicitud.getLinkReunion().isBlank();
    }

    // Bloque de acceso a la reunión dentro del cuerpo del correo al cliente: un botón dorado
    // con el link (Meet o Zoom) si es VIRTUAL, o un bloque con la dirección si es PRESENCIAL
    // -- mismo estilo de "cita" con filo dorado que ya usa enviarConfirmacionYPromocionSolicitud
    // para el mensaje recibido, así el lugar no queda como texto plano suelto en medio del correo.
    private String bloqueAccesoReunion(Solicitud solicitud) {
        if (!hayDetalleDeAcceso(solicitud)) {
            return "";
        }
        if (solicitud.getTipoReunion() == TipoReunion.PRESENCIAL) {
            return """
                    <table role="presentation" cellpadding="0" cellspacing="0" style="width:100%%;margin:0 0 20px;background-color:#F7F4EC;border-left:3px solid %s;">
                    <tr><td style="padding:14px 18px;">
                    <p style="margin:0 0 4px;font-size:11px;text-transform:uppercase;letter-spacing:0.6px;color:%s;font-family:Arial,Helvetica,sans-serif;">Lugar de la reunión</p>
                    <p style="margin:0;">%s</p>
                    </td></tr>
                    </table>
                    """.formatted(COLOR_DORADO, COLOR_DORADO, escaparHtml(solicitud.getLugarReunion()));
        }
        return botonCta("Unirme a la reunión", solicitud.getLinkReunion());
    }

    @Async
    public void enviarConfirmacionCita(Solicitud solicitud) {
        String cuerpo = """
                <p style="margin:0 0 16px;">Hola %s,</p>
                <p style="margin:0 0 16px;">Confirmamos tu reunión con %s para el
                <strong>%s</strong></p>
                %s
                <p style="margin:0 0 20px;">Si necesitas reprogramarla, por favor contáctanos respondiendo
                este correo%s.</p>
                %s
                """.formatted(
                escaparHtml(solicitud.getNombre()),
                nombreFirma,
                solicitud.getFechaCita().format(FORMATO_FECHA_CITA),
                bloqueAccesoReunion(solicitud),
                whatsappUrl.isBlank() ? "" : " o escribiéndonos por WhatsApp",
                firmaCierre()
        );
        boolean exito = enviarHtml(solicitud.getCorreo(), "Confirmación de tu reunión - " + nombreFirma, cuerpo);
        registroEnvioService.registrar(CanalEnvio.EMAIL, TipoEnvio.CONFIRMACION_CITA,
                solicitud.getNombre(), solicitud.getCorreo(),
                "Reunión el " + solicitud.getFechaCita().format(FORMATO_FECHA_CITA), exito);
    }

    @Async
    public void enviarNotificacionAdminNuevaCita(Solicitud solicitud) {
        boolean esVirtual = solicitud.getTipoReunion() == TipoReunion.VIRTUAL;
        boolean hayDetalle = hayDetalleDeAcceso(solicitud);
        boolean hayResponsable = !solicitud.getResponsables().isEmpty();
        String cuerpo = """
                <p style="margin:0 0 12px;">Se agendó una nueva reunión %s para el
                <strong>%s</strong></p>
                <table role="presentation" cellpadding="0" cellspacing="0" style="width:100%%;border-collapse:collapse;">
                    <tr><td style="padding:6px 0;border-bottom:1px solid #E4DFD1;color:#736C5C;width:140px;">Cliente</td><td style="padding:6px 0;border-bottom:1px solid #E4DFD1;">%s</td></tr>
                    <tr><td style="padding:6px 0;border-bottom:1px solid #E4DFD1;color:#736C5C;">Correo</td><td style="padding:6px 0;border-bottom:1px solid #E4DFD1;">%s</td></tr>
                    <tr><td style="padding:6px 0;border-bottom:1px solid #E4DFD1;color:#736C5C;">Teléfono</td><td style="padding:6px 0;border-bottom:1px solid #E4DFD1;">%s</td></tr>
                    <tr><td style="padding:6px 0;border-bottom:1px solid #E4DFD1;color:#736C5C;">Responsable</td><td style="padding:6px 0;border-bottom:1px solid #E4DFD1;">%s</td></tr>
                    <tr><td style="padding:6px 0;color:#736C5C;vertical-align:top;">%s</td><td style="padding:6px 0;word-break:break-all;">%s</td></tr>
                </table>
                """.formatted(
                esVirtual ? "virtual" : "presencial",
                solicitud.getFechaCita().format(FORMATO_FECHA_CITA),
                escaparHtml(solicitud.getNombre()),
                escaparHtml(solicitud.getCorreo()),
                solicitud.getTelefono() == null ? "(no proporcionado)" : escaparHtml(solicitud.getTelefono()),
                hayResponsable
                        ? escaparHtml(solicitud.getResponsables().stream()
                                .map(UsuarioInterno::getNombre)
                                .collect(Collectors.joining(", ")))
                        : "(sin asignar)",
                esVirtual ? "Link de la reunión" : "Lugar de la reunión",
                !hayDetalle
                        ? "(no proporcionado)"
                        : esVirtual
                                ? "<a href=\"%s\" style=\"color:%s;\">%s</a>".formatted(
                                        solicitud.getLinkReunion(), COLOR_DORADO, escaparHtml(solicitud.getLinkReunion()))
                                : escaparHtml(solicitud.getLugarReunion())
        );
        boolean exito = enviarHtml(correoAdmin, "Nueva reunión agendada: " + solicitud.getNombre(), cuerpo);
        registroEnvioService.registrar(CanalEnvio.EMAIL, TipoEnvio.NOTIFICACION_INTERNA,
                null, correoAdmin, "Nueva reunión agendada con " + solicitud.getNombre(), exito);
    }

    @Async
    public void enviarRecordatorioCitaDiaAntes(Solicitud solicitud) {
        // La fecha va completa (dia y hora) en vez de decir "manana": el aviso sale cuando faltan
        // entre 24 y 1 h, y asi el texto es correcto aunque cruce la medianoche o el envio se
        // retrase por una caida del servidor.
        String cuando = solicitud.getFechaCita().format(
                DateTimeFormatter.ofPattern("EEEE d 'de' MMMM 'a las' h:mm a", Locale.of("es", "CO")));
        String cuerpo = """
                <p style="margin:0 0 16px;">Hola %s,</p>
                <p style="margin:0 0 20px;">Te recordamos que tu reunión con %s es <strong>%s</strong>.</p>
                %s
                %s
                %s
                """.formatted(
                escaparHtml(solicitud.getNombre()),
                nombreFirma,
                escaparHtml(cuando),
                bloqueAccesoReunion(solicitud),
                botonWhatsapp(),
                firmaCierre()
        );
        boolean exito = enviarHtml(solicitud.getCorreo(), "Recordatorio: tu reunión es pronto - " + nombreFirma, cuerpo);
        registroEnvioService.registrar(CanalEnvio.EMAIL, TipoEnvio.RECORDATORIO_CITA,
                solicitud.getNombre(), solicitud.getCorreo(), "Recordatorio de reunión un día antes", exito);
    }

    @Async
    public void enviarRecordatorioCita(Solicitud solicitud) {
        String cuerpo = """
                <p style="margin:0 0 16px;">Hola %s,</p>
                <p style="margin:0 0 20px;">Este es un recordatorio de tu reunión <strong>en aproximadamente una
                hora</strong> con %s, a las <strong>%s</strong></p>
                %s
                %s
                %s
                """.formatted(
                escaparHtml(solicitud.getNombre()),
                nombreFirma,
                solicitud.getFechaCita().format(DateTimeFormatter.ofPattern("h:mm a", Locale.of("es", "CO"))),
                bloqueAccesoReunion(solicitud),
                botonWhatsapp(),
                firmaCierre()
        );
        boolean exito = enviarHtml(solicitud.getCorreo(), "Recordatorio: tu reunión es en una hora - " + nombreFirma, cuerpo);
        registroEnvioService.registrar(CanalEnvio.EMAIL, TipoEnvio.RECORDATORIO_CITA,
                solicitud.getNombre(), solicitud.getCorreo(), "Recordatorio de reunión en una hora", exito);
    }

    // Boletín automático (ver ArticuloService.notificarPublicacion): se dispara de inmediato
    // en la transición BORRADOR -> PUBLICADO, nunca en ediciones posteriores de un artículo
    // ya publicado. Recibe una lista (hoy siempre de un solo artículo/noticia) en vez de un
    // único Articulo para poder reutilizar la misma plantilla si en el futuro se agrupa más
    // de una publicación en un solo envío.
    @Async
    public void enviarNotificacionPublicacion(List<Articulo> publicaciones, List<SuscriptorMarketing> suscriptores) {
        if (!configuracionEnviosService.estaActivo(ClaveConfiguracionEnvio.MARKETING_CORREO)) {
            log.info("Aviso de publicación por correo omitido: MARKETING_CORREO está apagado desde el panel.");
            return;
        }
        StringBuilder listado = new StringBuilder();
        for (Articulo articulo : publicaciones) {
            String urlArticulo = sitioWeb + "/blog/" + articulo.getSlug();
            String etiqueta = articulo.getTipoContenido() == TipoContenido.NOTICIA ? "Noticia" : "Blog";
            listado.append("""
                    <table role="presentation" cellpadding="0" cellspacing="0" style="width:100%%;margin:0 0 18px;">
                    <tr><td style="border-left:3px solid %s;padding:2px 0 2px 16px;">
                    <p style="margin:0;font-size:11px;text-transform:uppercase;letter-spacing:0.6px;color:%s;font-family:Arial,Helvetica,sans-serif;">%s</p>
                    <p style="margin:4px 0 6px;font-size:17px;font-weight:bold;color:%s;">%s</p>
                    <p style="margin:0 0 8px;">%s</p>
                    <a href="%s" style="color:%s;font-weight:bold;">Leer artículo completo &rarr;</a>
                    </td></tr>
                    </table>
                    """.formatted(
                    COLOR_DORADO, COLOR_DORADO,
                    etiqueta,
                    COLOR_TEXTO, escaparHtml(articulo.getTitulo()),
                    articulo.getResumen() == null ? "" : escaparHtml(articulo.getResumen()),
                    urlArticulo, COLOR_DORADO
            ));
        }

        String asunto = publicaciones.size() == 1
                ? "Nueva publicación en " + nombreFirma
                : publicaciones.size() + " publicaciones nuevas en " + nombreFirma;

        for (SuscriptorMarketing suscriptor : suscriptores) {
            String cuerpo = """
                    <p style="margin:0 0 16px;">Hola %s,</p>
                    <p style="margin:0 0 20px;">Acabamos de publicar esto en %s:</p>
                    %s
                    %s
                    """.formatted(escaparHtml(suscriptor.getNombre()), nombreFirma, listado, firmaCierre());
            boolean exito = enviarHtml(suscriptor.getCorreo(), asunto, cuerpo, true);
            registroEnvioService.registrar(CanalEnvio.EMAIL, TipoEnvio.PUBLICACION_BLOG,
                    suscriptor.getNombre(), suscriptor.getCorreo(), asunto, exito);
        }
    }

    // Pedido explícito del usuario: aparte del boletín a los suscriptores (arriba), un aviso
    // aparte a la persona encargada de redes sociales de la firma -- dispara desde el mismo
    // punto (ArticuloService.notificarPublicacion, la transición real BORRADOR -> PUBLICADO),
    // pero es un correo propio, no una copia del boletín: el destinatario es interno (ver
    // app.redes-sociales.correo-aviso), no un suscriptor público, y el llamado a la acción es
    // "sube esto a redes", no "lee el artículo".
    @Async
    public void enviarAvisoRedesSociales(Articulo publicado) {
        String urlArticulo = sitioWeb + "/blog/" + publicado.getSlug();
        String etiqueta = publicado.getTipoContenido() == TipoContenido.NOTICIA ? "una noticia" : "un blog";
        String cuerpo = """
                <p style="margin:0 0 16px;">Hola,</p>
                <p style="margin:0 0 16px;">Se acaba de publicar %s nuevo en %s:</p>
                <table role="presentation" cellpadding="0" cellspacing="0" style="width:100%%;margin:0 0 18px;">
                <tr><td style="border-left:3px solid %s;padding:2px 0 2px 16px;">
                <p style="margin:0 0 6px;font-size:17px;font-weight:bold;color:%s;">%s</p>
                <a href="%s" style="color:%s;font-weight:bold;">Ver artículo &rarr;</a>
                </td></tr>
                </table>
                <p style="margin:0 0 20px;">Recuerda subirlo a las redes sociales de la firma.</p>
                %s
                """.formatted(
                etiqueta, nombreFirma,
                COLOR_DORADO,
                COLOR_TEXTO, escaparHtml(publicado.getTitulo()),
                urlArticulo, COLOR_DORADO,
                firmaCierre()
        );
        boolean exito = enviarHtml(correoAvisoRedes, "Nueva publicación para subir a redes: " + publicado.getTitulo(), cuerpo);
        registroEnvioService.registrar(CanalEnvio.EMAIL, TipoEnvio.AVISO_REDES_SOCIALES,
                null, correoAvisoRedes, publicado.getTitulo(), exito);
    }

    // Se dispara solo cuando la fila de suscriptores_marketing es realmente nueva (ver
    // SuscriptorMarketingService.suscribir), sin importar si la persona llegó desde el
    // formulario de "Newsletter" del home o desde el checkbox aceptaMarketing del
    // formulario de Agendar asesoría: mismo destino, mismo correo de bienvenida.
    @Async
    public void enviarBienvenidaBoletin(String nombre, String correo) {
        if (!configuracionEnviosService.estaActivo(ClaveConfiguracionEnvio.MARKETING_CORREO)) {
            log.info("Correo de bienvenida al boletín omitido: MARKETING_CORREO está apagado desde el panel.");
            return;
        }
        String cuerpo = """
                <p style="margin:0 0 16px;">Hola %s,</p>
                <p style="margin:0 0 16px;">Gracias por suscribirte al boletín de %s. A partir de ahora te
                avisaremos por este medio cuando publiquemos artículos nuevos en nuestro blog jurídico y
                cuando haya cambios normativos relevantes para tu empresa o tu caso.</p>
                <p style="margin:0 0 16px;">Como agradecimiento por suscribirte, tienes acceso a un
                descuento especial en tu primera consulta con nosotros. En los próximos días te
                escribiremos a este mismo correo con los detalles.</p>
                <p style="margin:0 0 20px;">Si en algún momento deseas dejar de recibir estos correos,
                escríbenos y con gusto te damos de baja.</p>
                <p style="margin:0 0 20px;">Puedes conocer más sobre nuestro trabajo en
                <a href="%s" style="color:%s;">%s</a>.</p>
                %s
                """.formatted(
                escaparHtml(nombre),
                nombreFirma, sitioWeb, COLOR_DORADO, sitioWeb,
                firmaCierre()
        );
        boolean exito = enviarHtml(correo, "Bienvenido al boletín de " + nombreFirma, cuerpo, true);
        registroEnvioService.registrar(CanalEnvio.EMAIL, TipoEnvio.BIENVENIDA_BOLETIN,
                nombre, correo, "Bienvenida al boletín", exito);
    }

    // Boletín mensual con resumen de cambios normativos (compuesto por el admin desde el
    // panel, ver BoletinService): el cuerpo llega como texto plano desde un textarea, se
    // escapa y se parte en párrafos por línea en blanco, igual que cualquier otro correo
    // HTML de este servicio. Un correo por destinatario, todos en el mismo hilo async: la
    // lista de suscriptores es pequeña (mismo razonamiento que enviarNotificacionPublicacion).
    @Async
    public void enviarBoletin(String asunto, String cuerpoTexto, List<SuscriptorMarketing> destinatarios) {
        if (!configuracionEnviosService.estaActivo(ClaveConfiguracionEnvio.MARKETING_CORREO)) {
            log.info("Envío de boletín de marketing omitido: MARKETING_CORREO está apagado desde el panel.");
            return;
        }
        String cuerpoHtml = escaparHtmlConParrafos(cuerpoTexto);
        for (SuscriptorMarketing suscriptor : destinatarios) {
            String cuerpo = """
                    <p style="margin:0 0 16px;">Hola %s,</p>
                    %s
                    <p style="margin:24px 0 0;font-size:12px;color:%s;">Recibes este boletín porque estás
                    suscrito a las novedades de %s. Si deseas dejar de recibirlo, escríbenos y con gusto te
                    damos de baja.</p>
                    """.formatted(escaparHtml(suscriptor.getNombre()), cuerpoHtml, COLOR_PIE_TEXTO_TENUE, nombreFirma);
            boolean exito = enviarHtml(suscriptor.getCorreo(), asunto, cuerpo, true);
            registroEnvioService.registrar(CanalEnvio.EMAIL, TipoEnvio.BOLETIN,
                    suscriptor.getNombre(), suscriptor.getCorreo(), asunto, exito);
        }
    }

    private String escaparHtmlConParrafos(String texto) {
        String[] parrafos = texto.trim().split("\\n\\s*\\n");
        StringBuilder html = new StringBuilder();
        for (String parrafo : parrafos) {
            html.append("<p style=\"margin:0 0 14px;\">")
                    .append(escaparHtml(parrafo.trim()).replace("\n", "<br>"))
                    .append("</p>");
        }
        return html.toString();
    }

    // Se envía una sola vez, al crear el caso desde el panel (ver CasoService.crear). Es la
    // única forma en que el cliente recibe su radicado: no hay cuenta ni login, solo esta
    // consulta por radicado en /consulta-caso. El estado real se lee en vivo del Google
    // Sheets de la firma (ver HojaCalculoService), por eso el correo ya no menciona un "tipo
    // de caso": ese dato ahora vive en la hoja, no se captura al registrar el caso.
    @Async
    public void enviarCodigoCaso(String nombreCliente, String correo, String radicadoId) {
        enviarCodigoCasoSincrono(nombreCliente, correo, radicadoId);
    }

    // Variante síncrona (devuelve si de verdad se envió) para el envío masivo controlado de
    // CasoService.enviarCorreosPendientes(): ese método necesita saber el resultado real de
    // cada envío -- uno por uno, con una pausa entre cada uno -- para no marcar como
    // "notificado" a alguien que en realidad nunca recibió nada, y para no disparar todos los
    // correos en paralelo (eso fue justo lo que hizo que Gmail bloqueara la cuenta a mitad de
    // un envío masivo real). La versión @Async de arriba sigue existiendo para el único caso
    // que la necesita como "dispara y olvida": crear un caso manual desde el panel, un envío
    // aislado que no debe bloquear la respuesta HTTP.
    public boolean enviarCodigoCasoSincrono(String nombreCliente, String correo, String radicadoId) {
        // Última barrera antes de mandar nada, sin importar quién llame este método: jamás se
        // envía un correo de "tu radicado es..." sin un radicado real (CasoService ya filtra
        // esto antes de llegar aquí, pero un correo con un radicado vacío/roto sería peor que
        // no mandarlo -- confundiría al cliente).
        if (radicadoId == null || radicadoId.isBlank()) {
            log.warn("Se intentó enviar el correo de radicado sin un radicado real -- se canceló el envío.");
            return false;
        }
        // Pedido explícito del usuario: interruptor independiente por categoría/canal desde
        // el panel (ver sie.siejuridicos.configuracion), además de app.bloqueo-total-clientes.
        if (!configuracionEnviosService.estaActivo(ClaveConfiguracionEnvio.NOTIFICACIONES_CORREO)) {
            log.info("Envío de correo de radicado omitido: NOTIFICACIONES_CORREO está apagado desde el panel.");
            return false;
        }
        String cuerpo = """
                <p style="margin:0 0 16px;">Hola %s,</p>
                <p style="margin:0 0 16px;">Registramos tu caso en %s. Puedes consultar el estado de tu
                proceso en cualquier momento, sin necesidad de crear una cuenta, con tu número de
                radicado:</p>
                <table role="presentation" cellpadding="0" cellspacing="0" style="width:100%%;margin:0 0 18px;">
                <tr><td align="center" style="background-color:#F7F4EC;border:1px dashed %s;padding:16px;">
                <span style="font-size:24px;font-weight:bold;letter-spacing:3px;color:%s;font-family:Arial,Helvetica,sans-serif;">%s</span>
                </td></tr>
                </table>
                <p style="margin:0 0 8px;">Ingresa tu radicado en
                <a href="%s" style="color:%s;">%s/consulta-caso</a> para ver el estado
                actual de tu proceso.</p>
                <p style="margin:0 0 20px;">Guarda este radicado en un lugar seguro: lo necesitarás para
                futuras consultas.</p>
                %s
                """.formatted(
                escaparHtml(nombreCliente),
                nombreFirma,
                COLOR_DORADO, COLOR_TEXTO, escaparHtml(radicadoId),
                enlaceConsultaDirecto(radicadoId), COLOR_DORADO, sitioWeb,
                firmaCierre()
        );
        boolean exito = enviarHtml(correo, "Tu número de radicado para consultar tu caso - " + nombreFirma, cuerpo, false);
        registroEnvioService.registrar(CanalEnvio.EMAIL, TipoEnvio.CODIGO_CASO,
                nombreCliente, correo, "Radicado " + radicadoId, exito);
        return exito;
    }

    // Reporte semanal de caso (pedido explícito del usuario: "1 vez a la semana un reporte
    // de cómo va su caso... quizás en esa semana hubo actualización"). NUNCA se envía el
    // reporte con el estado ya resuelto adentro: la información real vive en la hoja de la
    // firma (ver HojaCalculoService) y consultarla aquí, una por una, para cientos de casos
    // cada semana, sería lento y le pegaría fuerte a la cuota de la API de Google Sheets. En
    // vez de eso el correo/WhatsApp es un empujón para que el cliente mismo entre a
    // /consulta-caso con su radicado -- misma filosofía que el aviso inicial de radicado,
    // solo que recurrente y con el texto orientado a "puede haber novedades esta semana".
    // Variante síncrona desde el inicio (a diferencia de enviarCodigoCaso, no existe versión
    // @Async): este reporte SIEMPRE se manda en lote (ver
    // CasoService.enviarReporteSemanal()), nunca de forma aislada, así que no hace falta la
    // variante "dispara y olvida".
    public boolean enviarReporteSemanalCasoSincrono(String nombreCliente, String correo, String radicadoId) {
        if (radicadoId == null || radicadoId.isBlank()) {
            log.warn("Se intentó enviar el reporte semanal de caso sin un radicado real -- se canceló el envío.");
            return false;
        }
        if (!configuracionEnviosService.estaActivo(ClaveConfiguracionEnvio.REPORTE_PERIODICO_CORREO)) {
            log.info("Envío de reporte periódico omitido: REPORTE_PERIODICO_CORREO está apagado desde el panel.");
            return false;
        }
        boolean exito = enviarHtml(correo, "Reporte semanal de tu caso - " + nombreFirma,
                cuerpoReporteSemanal(nombreCliente, radicadoId, false), false);
        registroEnvioService.registrar(CanalEnvio.EMAIL, TipoEnvio.REPORTE_CASO,
                nombreCliente, correo, "Radicado " + radicadoId, exito);
        return exito;
    }

    // Pedido explícito del usuario (2026-11-09): "que caso que se finalice... se envie un
    // correo que agradezca su confianza con nosotros y que su caso fue cerrado" -- disparado
    // una sola vez desde CasoService.finalizar(), nunca en el ciclo automático (un caso
    // finalizado deja de recibir cualquier otro correo recurrente, ver CasoRepository.
    // listarPendientesReporte y BoletinJudicialCacheRepository.
    // listarIdsCasosConPendientesCliente, ambos corregidos el mismo día para excluir
    // finalizado = true).
    @Async
    public void enviarCasoFinalizado(String nombreCliente, String correo, String radicadoId) {
        if (!configuracionEnviosService.estaActivo(ClaveConfiguracionEnvio.NOTIFICACIONES_CORREO)) {
            log.info("Correo de caso finalizado omitido: NOTIFICACIONES_CORREO está apagado desde el panel.");
            return;
        }
        String asunto = radicadoId != null && !radicadoId.isBlank()
                ? "Tu proceso " + radicadoId + " ha finalizado - " + nombreFirma
                : "Tu proceso con " + nombreFirma + " ha finalizado";
        boolean exito = enviarHtml(correo, asunto, cuerpoCasoFinalizado(nombreCliente, radicadoId));
        registroEnvioService.registrar(CanalEnvio.EMAIL, TipoEnvio.CASO_FINALIZADO,
                nombreCliente, correo, radicadoId != null ? "Radicado " + radicadoId : "Sin radicado", exito);
    }

    private String cuerpoCasoFinalizado(String nombreCliente, String radicadoId) {
        String lineaRadicado = radicadoId != null && !radicadoId.isBlank()
                ? " con radicado <strong>%s</strong>".formatted(escaparHtml(radicadoId))
                : "";
        return """
                <p style="margin:0 0 16px;">Hola %s,</p>
                <p style="margin:0 0 16px;">Queremos agradecerte por la confianza que depositaste en %s durante
                este proceso. Te confirmamos que tu caso%s ha sido cerrado en nuestro sistema de seguimiento.</p>
                <p style="margin:0 0 16px;">Si en el futuro necesitas nuestra asesoría nuevamente, o si surge
                cualquier inquietud relacionada con este proceso, nuestro equipo estará disponible para
                ayudarte.</p>
                %s
                """.formatted(escaparHtml(nombreCliente), nombreFirma, lineaRadicado, firmaCierre());
    }

    // Variante de prueba pedida por el usuario: "reporte periodico + boletin adjunto" -- el
    // mismo cuerpo de arriba, pero con el boletín más reciente del caso anexado, y un aviso
    // explícito en el texto de que viene adjunto (para que se note la diferencia al leerlo,
    // no solo al ver el adjunto). Reutiliza enviarHtmlConAdjunto (ya existente) en vez de
    // enviarHtml -- no toca el flujo automático de arriba.
    public boolean enviarReporteSemanalCasoConBoletinSincrono(
            String nombreCliente, String correo, String radicadoId, Adjunto adjunto) {
        if (radicadoId == null || radicadoId.isBlank()) {
            log.warn("Se intentó enviar el reporte semanal con boletín sin un radicado real -- se canceló el envío.");
            return false;
        }
        boolean exito = enviarHtmlConAdjunto(correo, "Reporte semanal de tu caso - " + nombreFirma,
                cuerpoReporteSemanal(nombreCliente, radicadoId, true), adjunto.nombreArchivo(), adjunto.datos());
        registroEnvioService.registrar(CanalEnvio.EMAIL, TipoEnvio.REPORTE_CASO,
                nombreCliente, correo, "Radicado " + radicadoId + " (con boletín adjunto)", exito);
        return exito;
    }

    private String cuerpoReporteSemanal(String nombreCliente, String radicadoId, boolean conBoletinAdjunto) {
        return """
                <p style="margin:0 0 16px;">Hola %s,</p>
                <p style="margin:0 0 16px;">Seguimos trabajando activamente en tu caso en %s. Puede que esta
                semana haya novedades en tu proceso -- te recomendamos consultar el estado actual con tu
                número de radicado:</p>
                <table role="presentation" cellpadding="0" cellspacing="0" style="width:100%%;margin:0 0 18px;">
                <tr><td align="center" style="background-color:#F7F4EC;border:1px dashed %s;padding:16px;">
                <span style="font-size:24px;font-weight:bold;letter-spacing:3px;color:%s;font-family:Arial,Helvetica,sans-serif;">%s</span>
                </td></tr>
                </table>
                %s
                <p style="margin:0 0 20px;">Ingresa tu radicado en
                <a href="%s" style="color:%s;">%s/consulta-caso</a> para ver el estado
                actual de tu proceso.</p>
                %s
                """.formatted(
                escaparHtml(nombreCliente),
                nombreFirma,
                COLOR_DORADO, COLOR_TEXTO, escaparHtml(radicadoId),
                conBoletinAdjunto
                        ? "<p style=\"margin:0 0 18px;\">Te adjuntamos el boletín más reciente de tu proceso.</p>"
                        : "",
                enlaceConsultaDirecto(radicadoId), COLOR_DORADO, sitioWeb,
                firmaCierre()
        );
    }

    // Recordatorio mensual de cobro (ver cobro.CobroService.enviarRecordatorios(), disparado
    // el día 1 de cada mes o manualmente desde el panel). "Tipo tirilla": destaca el monto
    // como el correo de radicado destaca el código, y a propósito reafirma que el caso sigue
    // activo -- pedido explícito del usuario: "indicandoles que su proceso sigue siendo
    // trabajado por SIE".
    @Async
    public void enviarTirillaCobro(String nombreCliente, String correo, String honorariosTexto) {
        enviarTirillaCobroSincrono(nombreCliente, correo, honorariosTexto);
    }

    // Variante síncrona (devuelve si de verdad se envió), misma razón que
    // enviarCodigoCasoSincrono(): la usa el envío masivo controlado de
    // CobroService.enviarRecordatorios(), uno por uno con pausa entre cada uno.
    public boolean enviarTirillaCobroSincrono(String nombreCliente, String correo, String honorariosTexto) {
        String cuerpo = """
                <p style="margin:0 0 16px;">Hola %s,</p>
                <p style="margin:0 0 16px;">Te recordamos el valor pendiente correspondiente a los
                honorarios de tu proceso con %s este mes:</p>
                <table role="presentation" cellpadding="0" cellspacing="0" style="width:100%%;margin:0 0 18px;">
                <tr><td align="center" style="background-color:#F7F4EC;border:1px dashed %s;padding:16px;">
                <span style="font-size:26px;font-weight:bold;color:%s;font-family:Arial,Helvetica,sans-serif;">%s</span>
                </td></tr>
                </table>
                <p style="margin:0 0 16px;">Queremos que sepas que seguimos trabajando activamente en tu
                proceso: nuestro equipo continúa haciéndole seguimiento con el mismo compromiso de
                siempre.</p>
                <p style="margin:0 0 16px;font-size:13px;color:#736C5C;background-color:#F5F3ED;padding:10px 14px;border-radius:4px;border-left:3px solid %s;">
                <em>Si ya realizaste el pago, por favor haz caso omiso a este mensaje.</em>
                </p>
                <p style="margin:0 0 20px;">Si tienes alguna duda al respecto,
                por favor contáctanos respondiendo este correo%s.</p>
                %s
                """.formatted(
                escaparHtml(nombreCliente),
                nombreFirma,
                COLOR_DORADO, COLOR_TEXTO, escaparHtml(honorariosTexto),
                COLOR_DORADO,
                whatsappUrl.isBlank() ? "" : " o escribiéndonos por WhatsApp",
                firmaCierre()
        );
        boolean exito = enviarHtml(correo, "Recordatorio de pago pendiente - " + nombreFirma, cuerpo, false);
        registroEnvioService.registrar(CanalEnvio.EMAIL, TipoEnvio.RECORDATORIO_COBRO,
                nombreCliente, correo, honorariosTexto, exito);
        return exito;
    }

    // PQRS (Peticiones, Quejas, Reclamos y Sugerencias): confirmación inmediata con el
    // radicado, mismo "tipo tirilla" que enviarCodigoCaso -- es la única forma en que el
    // remitente recupera su radicado si lo pierde antes de anotarlo.
    @Async
    public void enviarRadicadoPqrs(sie.siejuridicos.pqrs.Pqrs pqrs) {
        String cuerpo = """
                <p style="margin:0 0 16px;">Hola %s,</p>
                <p style="margin:0 0 16px;">Registramos tu %s en %s. Puedes consultar el estado en
                cualquier momento, sin necesidad de crear una cuenta, con tu número de radicado:</p>
                <table role="presentation" cellpadding="0" cellspacing="0" style="width:100%%;margin:0 0 18px;">
                <tr><td align="center" style="background-color:#F7F4EC;border:1px dashed %s;padding:16px;">
                <span style="font-size:24px;font-weight:bold;letter-spacing:3px;color:%s;font-family:Arial,Helvetica,sans-serif;">%s</span>
                </td></tr>
                </table>
                <table role="presentation" cellpadding="0" cellspacing="0" style="width:100%%;margin:0 0 16px;background-color:#F7F4EC;border-left:3px solid %s;">
                <tr><td style="padding:14px 18px;">
                <p style="margin:0 0 4px;font-size:11px;text-transform:uppercase;letter-spacing:0.6px;color:%s;font-family:Arial,Helvetica,sans-serif;">Asunto</p>
                <p style="margin:0;">%s</p>
                </td></tr>
                </table>
                <p style="margin:0 0 8px;">Ingresa tu radicado en
                <a href="%s/pqrs" style="color:%s;">%s/pqrs</a> para ver el estado actual.</p>
                <p style="margin:0 0 20px;">Guarda este radicado en un lugar seguro: lo necesitarás para
                futuras consultas.</p>
                %s
                """.formatted(
                escaparHtml(pqrs.getNombre()),
                pqrs.getTipo().getNombreVisible().toLowerCase(Locale.of("es", "CO")),
                nombreFirma,
                COLOR_DORADO, COLOR_TEXTO, escaparHtml(pqrs.getRadicado()),
                COLOR_DORADO, COLOR_DORADO, escaparHtml(pqrs.getAsunto()),
                sitioWeb, COLOR_DORADO, sitioWeb,
                firmaCierre()
        );
        boolean exito = enviarHtml(pqrs.getCorreo(), "Tu radicado de " + pqrs.getTipo().getNombreVisible() + " - " + nombreFirma, cuerpo, false);
        registroEnvioService.registrar(CanalEnvio.EMAIL, TipoEnvio.RADICADO_PQRS,
                pqrs.getNombre(), pqrs.getCorreo(), "Radicado " + pqrs.getRadicado(), exito);
    }

    @Async
    public void enviarNotificacionAdminNuevaPqrs(sie.siejuridicos.pqrs.Pqrs pqrs) {
        String cuerpo = """
                <p style="margin:0 0 12px;">Llegó una nueva <strong>%s</strong> desde el sitio público.</p>
                <table role="presentation" cellpadding="0" cellspacing="0" style="width:100%%;border-collapse:collapse;">
                    <tr><td style="padding:6px 0;border-bottom:1px solid #E4DFD1;color:#736C5C;width:120px;">Radicado</td><td style="padding:6px 0;border-bottom:1px solid #E4DFD1;">%s</td></tr>
                    <tr><td style="padding:6px 0;border-bottom:1px solid #E4DFD1;color:#736C5C;">Nombre</td><td style="padding:6px 0;border-bottom:1px solid #E4DFD1;">%s</td></tr>
                    <tr><td style="padding:6px 0;border-bottom:1px solid #E4DFD1;color:#736C5C;">Correo</td><td style="padding:6px 0;border-bottom:1px solid #E4DFD1;">%s</td></tr>
                    <tr><td style="padding:6px 0;border-bottom:1px solid #E4DFD1;color:#736C5C;">Asunto</td><td style="padding:6px 0;border-bottom:1px solid #E4DFD1;">%s</td></tr>
                    <tr><td style="padding:6px 0;color:#736C5C;vertical-align:top;">Descripción</td><td style="padding:6px 0;">%s</td></tr>
                </table>
                <p style="margin:12px 0 0;">Revísala en el panel administrativo para responderla.</p>
                """.formatted(
                pqrs.getTipo().getNombreVisible(),
                escaparHtml(pqrs.getRadicado()),
                escaparHtml(pqrs.getNombre()),
                escaparHtml(pqrs.getCorreo()),
                escaparHtml(pqrs.getAsunto()),
                escaparHtml(pqrs.getDescripcion())
        );
        boolean exito = enviarHtml(correoAdmin, "Nueva " + pqrs.getTipo().getNombreVisible() + ": " + pqrs.getRadicado(), cuerpo);
        registroEnvioService.registrar(CanalEnvio.EMAIL, TipoEnvio.NOTIFICACION_INTERNA,
                null, correoAdmin, "Nueva PQRS " + pqrs.getRadicado(), exito);
    }

    // Respuesta que un abogado/admin escribe desde el panel para una PQRS -- mismo patrón
    // de insignia que enviarRespuestaSolicitud, adaptado a "Gerencia" genérico (quien
    // responde puede ser cualquier abogado, no solo gerencia).
    @Async
    public void enviarRespuestaPqrs(sie.siejuridicos.pqrs.Pqrs pqrs) {
        String insignia = """
                <table role="presentation" cellpadding="0" cellspacing="0" style="width:100%%;margin:0 0 18px;">
                <tr><td style="border-left:3px solid %s;padding:2px 0 2px 16px;">
                <p style="margin:0;font-size:11px;text-transform:uppercase;letter-spacing:0.6px;color:%s;font-family:Arial,Helvetica,sans-serif;">Respuesta a tu %s</p>
                </td></tr>
                </table>
                """.formatted(COLOR_DORADO, COLOR_DORADO, pqrs.getTipo().getNombreVisible().toLowerCase(Locale.of("es", "CO")));
        String cuerpo = """
                <p style="margin:0 0 16px;">Hola %s,</p>
                %s
                <table role="presentation" cellpadding="0" cellspacing="0" style="width:100%%;margin:0 0 16px;background-color:#F7F4EC;border-left:3px solid %s;">
                <tr><td style="padding:14px 18px;">
                <p style="margin:0 0 4px;font-size:11px;text-transform:uppercase;letter-spacing:0.6px;color:%s;font-family:Arial,Helvetica,sans-serif;">Radicado %s</p>
                <p style="margin:0;">%s</p>
                </td></tr>
                </table>
                %s
                %s
                """.formatted(
                escaparHtml(pqrs.getNombre()),
                insignia,
                COLOR_DORADO, COLOR_DORADO, escaparHtml(pqrs.getRadicado()), escaparHtml(pqrs.getAsunto()),
                escaparHtmlConParrafos(pqrs.getRespuesta()),
                firmaCierre()
        );
        boolean exito = enviarHtml(pqrs.getCorreo(), "Respuesta a tu " + pqrs.getTipo().getNombreVisible() + " " + pqrs.getRadicado() + " - " + nombreFirma, cuerpo);
        registroEnvioService.registrar(CanalEnvio.EMAIL, TipoEnvio.RESPUESTA_PQRS,
                pqrs.getNombre(), pqrs.getCorreo(), "Respuesta a " + pqrs.getRadicado(), exito);
    }

    // Motor de firma electrónica (ver sie.siejuridicos.documento.DocumentIntegrityGuard):
    // alerta a un administrador general en cuanto un documento se marca ALTERADO -- un
    // escenario grave (manipulación directa de datos o un fallo real de integridad), por
    // eso se envía a TODO administrador activo, uno por uno, nunca se agrupa en una sola
    // copia/CC.
    @Async
    public void enviarAlertaDocumentoAlterado(String nombreAdmin, String correoAdmin, String nombreDocumento, String motivo) {
        String cuerpo = """
                <p style="margin:0 0 16px;">Hola %s,</p>
                <p style="margin:0 0 16px;"><strong>El documento "%s" fue marcado ALTERADO</strong> por el motor
                de firma electrónica.</p>
                <table role="presentation" cellpadding="0" cellspacing="0" style="width:100%%;margin:0 0 18px;background-color:#F7F4EC;border-left:3px solid %s;">
                <tr><td style="padding:14px 18px;">
                <p style="margin:0 0 4px;font-size:11px;text-transform:uppercase;letter-spacing:0.6px;color:%s;font-family:Arial,Helvetica,sans-serif;">Motivo</p>
                <p style="margin:0;">%s</p>
                </td></tr>
                </table>
                <p style="margin:0 0 20px;">Revisa el documento en el panel administrativo para más detalle.</p>
                %s
                """.formatted(
                escaparHtml(nombreAdmin), escaparHtml(nombreDocumento),
                COLOR_DORADO, COLOR_DORADO, escaparHtml(motivo),
                firmaCierre()
        );
        boolean exito = enviarHtml(correoAdmin, "ALERTA: documento marcado ALTERADO - " + nombreDocumento, cuerpo);
        registroEnvioService.registrar(CanalEnvio.EMAIL, TipoEnvio.ALERTA_INTEGRIDAD_DOCUMENTO,
                nombreAdmin, correoAdmin, nombreDocumento + ": " + motivo, exito);
    }

    // Alerta de máxima severidad del motor de firma electrónica (pedido explícito del
    // usuario, auditoría 2026-11-06: "cualquier cambio sea automaticamente detectado... de
    // ninguna forma se pueda vulnerar"): el ancla diaria sellada con RFC 3161 ya no coincide
    // con el estado actual de los checkpoints de auditoría -- a diferencia de
    // enviarAlertaDocumentoAlterado (un documento puntual), esto es evidencia de
    // manipulación DIRECTA de la base de datos, sin pasar por ningún endpoint de la
    // aplicación, y no señala un documento específico (ver AnclaIntegridadComprometidaEvent).
    public void enviarAlertaIntegridadAnclaComprometida(String nombreAdmin, String correoAdmin,
                                                          java.time.LocalDate fecha, String detalle) {
        String cuerpo = """
                <p style="margin:0 0 16px;">Hola %s,</p>
                <p style="margin:0 0 16px;"><strong>Alerta crítica de seguridad:</strong> el ancla diaria de
                integridad del %s, sellada externamente con un timestamp RFC 3161 el mismo día, ya no coincide
                con el estado actual de los registros de auditoría del sistema.</p>
                <table role="presentation" cellpadding="0" cellspacing="0" style="width:100%%;margin:0 0 18px;background-color:#FDECEC;border-left:3px solid #C0392B;">
                <tr><td style="padding:14px 18px;">
                <p style="margin:0 0 4px;font-size:11px;text-transform:uppercase;letter-spacing:0.6px;color:#C0392B;font-family:Arial,Helvetica,sans-serif;">Qué significa esto</p>
                <p style="margin:0;">%s</p>
                </td></tr>
                </table>
                <p style="margin:0 0 20px;">Esto solo puede ocurrir por un acceso directo de escritura a la base
                de datos, nunca por un uso normal del sistema. Esta alerta no identifica un documento específico
                (el sello cubre el conjunto de ese día) -- se recomienda una revisión manual inmediata de los
                accesos a la base de datos y de los documentos firmados ese día.</p>
                %s
                """.formatted(
                escaparHtml(nombreAdmin), fecha, escaparHtml(detalle), firmaCierre()
        );
        boolean exito = enviarHtml(correoAdmin, "ALERTA CRÍTICA: posible manipulación de la base de datos - " + fecha, cuerpo);
        registroEnvioService.registrar(CanalEnvio.EMAIL, TipoEnvio.ALERTA_INTEGRIDAD_ANCLA_DIARIA,
                nombreAdmin, correoAdmin, fecha + ": " + detalle, exito);
    }

    // Motor de firma electrónica: una parte rechazó firmar -- el proceso completo del
    // documento queda ANULADO de inmediato (ver DocumentoFirmaService#registrarRechazoDeParte),
    // gerencia necesita saberlo para decidir qué sigue (volver a emitir, contactar a la
    // parte, etc.), no es algo que deba descubrirse solo revisando el panel.
    public void enviarAlertaFirmaRechazada(String nombreAdmin, String correoAdmin, String nombreDocumento,
                                            String nombreFirmante, String motivo) {
        String cuerpo = """
                <p style="margin:0 0 16px;">Hola %s,</p>
                <p style="margin:0 0 16px;"><strong>%s rechazó firmar el documento "%s"</strong>. El proceso de
                firma quedó anulado de inmediato.</p>
                <table role="presentation" cellpadding="0" cellspacing="0" style="width:100%%;margin:0 0 18px;background-color:#F7F4EC;border-left:3px solid %s;">
                <tr><td style="padding:14px 18px;">
                <p style="margin:0 0 4px;font-size:11px;text-transform:uppercase;letter-spacing:0.6px;color:%s;font-family:Arial,Helvetica,sans-serif;">Motivo indicado</p>
                <p style="margin:0;">%s</p>
                </td></tr>
                </table>
                <p style="margin:0 0 20px;">Revisa el documento en el panel administrativo para decidir cómo continuar.</p>
                %s
                """.formatted(
                escaparHtml(nombreAdmin), escaparHtml(nombreFirmante), escaparHtml(nombreDocumento),
                COLOR_DORADO, COLOR_DORADO, escaparHtml(motivo == null || motivo.isBlank() ? "No se indicó un motivo." : motivo),
                firmaCierre()
        );
        boolean exito = enviarHtml(correoAdmin, "Firma rechazada - " + nombreDocumento, cuerpo);
        registroEnvioService.registrar(CanalEnvio.EMAIL, TipoEnvio.ALERTA_FIRMA_RECHAZADA,
                nombreAdmin, correoAdmin, nombreDocumento + ": rechazado por " + nombreFirmante, exito);
    }

    // Auditoría de SIE-Vigilancia (pedido explícito del usuario: "implementa... alertas,
    // anuncios de caidas") -- disparado por VigilanciaCaidaAlertaListener cuando
    // RamaJudicialCpnuClient/PublicacionesProcesalesClient/SamaiClient "pareceCaido()" tras
    // un paso del ciclo nocturno de VigilanciaExternaOrquestador. @Async: esto nunca debe
    // retrasar ni el ciclo de vigilancia que lo dispara ni la respuesta a quien lo haya
    // disparado manualmente desde el panel.
    @Async
    public void enviarAlertaVigilanciaCaida(String nombreAdmin, String correoAdmin, String nombreServicio, String detalle) {
        String cuerpo = """
                <p style="margin:0 0 16px;">Hola %s,</p>
                <p style="margin:0 0 16px;"><strong>%s parece estar caído o bloqueando nuestras consultas</strong>
                durante la última corrida del sistema de vigilancia judicial.</p>
                <table role="presentation" cellpadding="0" cellspacing="0" style="width:100%%;margin:0 0 18px;background-color:#F7F4EC;border-left:3px solid %s;">
                <tr><td style="padding:14px 18px;">
                <p style="margin:0 0 4px;font-size:11px;text-transform:uppercase;letter-spacing:0.6px;color:%s;font-family:Arial,Helvetica,sans-serif;">Detalle</p>
                <p style="margin:0;">%s</p>
                </td></tr>
                </table>
                <p style="margin:0 0 20px;">Es normal que esto se resuelva solo en minutos u horas (suele ser un
                bloqueo temporal del propio portal contra tráfico automatizado). El ciclo automático lo vuelve a
                intentar en la próxima corrida programada sin que tengas que hacer nada -- este correo es solo
                para que lo sepas si notas que algún caso lleva más tiempo del esperado sin actualizarse. Revisa
                /admin/registro (filtro "Sincronización de datos") para el detalle completo.</p>
                %s
                """.formatted(
                escaparHtml(nombreAdmin), escaparHtml(nombreServicio),
                COLOR_DORADO, COLOR_DORADO, escaparHtml(detalle),
                firmaCierre()
        );
        boolean exito = enviarHtml(correoAdmin, "Aviso: " + nombreServicio + " no está respondiendo", cuerpo);
        registroEnvioService.registrar(CanalEnvio.EMAIL, TipoEnvio.ALERTA_VIGILANCIA_CAIDA,
                nombreAdmin, correoAdmin, nombreServicio + ": " + detalle, exito);
    }

    // Motor de firma electrónica: enlace único de firma para una parte que eligió (o para la
    // que quedó forzado, si es empresa) el canal correo -- ver DocumentoFirmaService. El motor
    // de WhatsApp tiene su propio método equivalente en WhatsAppService.
    @Async
    public void enviarEnlaceFirmaDocumento(String nombreParte, String correo, String nombreDocumento, String enlaceFirma) {
        String cuerpo = """
                <p style="margin:0 0 16px;">Hola %s,</p>
                <p style="margin:0 0 16px;">%s te invita a firmar electrónicamente el siguiente documento:</p>
                <table role="presentation" cellpadding="0" cellspacing="0" style="width:100%%;margin:0 0 18px;background-color:#F7F4EC;border-left:3px solid %s;">
                <tr><td style="padding:14px 18px;">
                <p style="margin:0;font-size:17px;font-weight:bold;color:%s;">%s</p>
                </td></tr>
                </table>
                %s
                <p style="margin:0 0 20px;">El enlace es personal e intransferible, y vence en unos días. Ábrelo desde
                tu celular; si has recibido varios correos, usa el más reciente. Si no esperabas este mensaje, puedes
                ignorarlo con tranquilidad.</p>
                %s
                """.formatted(
                escaparHtml(nombreParte), nombreFirma,
                COLOR_DORADO, COLOR_TEXTO, escaparHtml(nombreDocumento),
                botonCta("Firmar documento", enlaceFirma),
                firmaCierre()
        );
        boolean exito = enviarHtml(correo, "Tienes un documento para firmar - " + nombreFirma, cuerpo);
        registroEnvioService.registrar(CanalEnvio.EMAIL, TipoEnvio.ENLACE_FIRMA_DOCUMENTO,
                nombreParte, correo, nombreDocumento, exito);
    }

    // Código de verificación (OTP) para completar la firma -- viaja por el MISMO canal que
    // el enlace (pedido explícito del usuario, mejora sobre el motor de referencia, que
    // siempre usaba correo para el OTP sin importar el canal del enlace).
    @Async
    public void enviarCodigoOtpFirma(String nombreParte, String correo, String codigo) {
        String cuerpo = """
                <p style="margin:0 0 16px;">Hola %s,</p>
                <p style="margin:0 0 16px;">Este es tu código de verificación para firmar el documento:</p>
                <table role="presentation" cellpadding="0" cellspacing="0" style="width:100%%;margin:0 0 18px;">
                <tr><td align="center" style="background-color:#F7F4EC;border:1px dashed %s;padding:16px;">
                <span style="font-size:28px;font-weight:bold;letter-spacing:6px;color:%s;font-family:Arial,Helvetica,sans-serif;">%s</span>
                </td></tr>
                </table>
                <p style="margin:0 0 20px;">El código vence en pocos minutos. Si no lo solicitaste tú, ignora este
                correo.</p>
                %s
                """.formatted(
                escaparHtml(nombreParte),
                COLOR_DORADO, COLOR_TEXTO, escaparHtml(codigo),
                firmaCierre()
        );
        boolean exito = enviarHtml(correo, "Tu código de verificación - " + nombreFirma, cuerpo);
        registroEnvioService.registrar(CanalEnvio.EMAIL, TipoEnvio.OTP_FIRMA_DOCUMENTO,
                nombreParte, correo, "Código de verificación", exito);
    }

    // Avisos de avance y cierre del proceso de firma (ver AvisosProcesoFirmaListener).
    @Async
    public void enviarAvisoProcesoFirma(String nombre, String correo, String asunto, String mensaje, String detalle) {
        String cuerpo = """
                <p style="margin:0 0 16px;">Hola %s,</p>
                <p style="margin:0 0 16px;">%s</p>
                <p style="margin:0 0 20px;">%s</p>
                %s
                """.formatted(escaparHtml(nombre), escaparHtml(mensaje), escaparHtml(detalle), firmaCierre());
        boolean exito = enviarHtml(correo, asunto + " - " + nombreFirma, cuerpo);
        registroEnvioService.registrar(CanalEnvio.EMAIL, TipoEnvio.AVISO_PROCESO_FIRMA, nombre, correo, asunto, exito);
    }

    // Documento ya sellado y firmado por todas las partes, adjunto en PDF -- SIEMPRE por
    // correo (WhatsApp no puede llevar un adjunto generado dinámicamente, solo plantillas
    // con archivos pre-cargados en Meta), sin importar el canal que se usó para el enlace.
    public boolean enviarDocumentoFirmadoFinal(String nombreParte, String correo, String nombreDocumento, byte[] pdfFinal) {
        String cuerpo = """
                <p style="margin:0 0 16px;">Hola %s,</p>
                <p style="margin:0 0 16px;">Adjunto encontrarás el documento "%s", ya firmado por todas las
                partes y sellado electrónicamente.</p>
                %s
                """.formatted(escaparHtml(nombreParte), escaparHtml(nombreDocumento), firmaCierre());
        // Es el único envío automático del documento final: ante un fallo pasajero del SMTP se reintenta.
        String asunto = "Documento firmado: " + nombreDocumento + " - " + nombreFirma;
        boolean exito = enviarHtmlConAdjunto(correo, asunto, cuerpo, nombreDocumento + ".pdf", pdfFinal);
        for (int intento = 1; !exito && intento < 3 && esperarAntesDeReintentar(intento); intento++) {
            exito = enviarHtmlConAdjunto(correo, asunto, cuerpo, nombreDocumento + ".pdf", pdfFinal);
        }
        registroEnvioService.registrar(CanalEnvio.EMAIL, TipoEnvio.DOCUMENTO_FIRMADO_FINAL,
                nombreParte, correo, nombreDocumento, exito);
        return exito;
    }

    // Última providencia de fondo de un proceso (ver sie.siejuridicos.vigilancia), remitida
    // al cliente a pedido EXPRESO de un abogado desde el panel -- nunca automático, siempre
    // una decisión manual sobre un documento candidato ya revisado (ver
    // EnvioDocumentoJudicialService, único llamador). El PDF llega descargado en memoria
    // desde Publicaciones Procesales (la propia Rama Judicial) y nunca se guarda en disco
    // antes ni después de este envío.
    public boolean enviarProvidenciaJudicial(String nombreCliente, String correo, String radicadoId,
                                              String nombreActuacion, String nombreArchivo, byte[] pdf) {
        String cuerpo = """
                <p style="margin:0 0 16px;">Hola %s,</p>
                <p style="margin:0 0 16px;">Te remitimos la providencia más reciente de tu proceso con radicado
                <strong>%s</strong>: "%s". Adjuntamos el documento oficial expedido por el despacho para tu
                archivo personal.</p>
                %s
                """.formatted(escaparHtml(nombreCliente), escaparHtml(radicadoId), escaparHtml(nombreActuacion), firmaCierre());
        boolean exito = enviarHtmlConAdjunto(correo, "Novedad en tu proceso " + radicadoId + " - " + nombreFirma,
                cuerpo, nombreArchivo, pdf);
        registroEnvioService.registrar(CanalEnvio.EMAIL, TipoEnvio.PROVIDENCIA_JUDICIAL,
                nombreCliente, correo, nombreActuacion, exito);
        return exito;
    }

    // Pedido explícito del usuario (2026-11-04, replicando el flujo real de LUPA Jurídica):
    // correo automático al correo OFICIAL del despacho judicial solicitando la pieza
    // procesal de una actuación que ningún canal (CPNU exacto ni heurístico de boletines)
    // pudo resolver -- ver sie.siejuridicos.vigilancia.CorreoDespachoJudicialService, único
    // llamador. Va SIEMPRE con el documento de presentación y autorización del sistema
    // adjunto (cita el artículo 123 del CGP y la Ley 1712 de 2014): es lo que sustenta la
    // solicitud ante el despacho, nunca se envía sin él. replyTo = correoAdmin (igual que
    // el resto de este servicio) para que una eventual respuesta del despacho llegue a una
    // bandeja que el staff sí revisa.
    public boolean enviarSolicitudDocumentoDespacho(String nombreCliente, String correoDespacho,
                                                     String radicadoId, String despachoJudicial,
                                                     String nombreActuacion, byte[] pdfAutorizacion) {
        if (!configuracionEnviosService.estaActivo(ClaveConfiguracionEnvio.CORREO_DESPACHO_JUDICIAL)) {
            log.info("Correo a despacho judicial omitido: CORREO_DESPACHO_JUDICIAL está apagado desde el panel.");
            return false;
        }
        return enviarSolicitudDocumentoDespachoInterno(nombreCliente, correoDespacho, radicadoId,
                despachoJudicial, nombreActuacion, pdfAutorizacion);
    }

    // Mismo envío de arriba, pero ignorando a propósito el interruptor CORREO_DESPACHO_JUDICIAL
    // -- pedido explícito del usuario: "mandame una prueba de como se enviaria a
    // juagdg12@gmail.com" (el mismo contacto de prueba autorizado que ya usa
    // VigilanciaAdminController para el resto de "pruebas de envío"). El interruptor sigue
    // APAGADO en el panel a propósito (ver V82): esto demuestra el formato real sin activar el
    // flujo automático que le escribiría a despachos judiciales reales en el próximo ciclo de
    // vigilancia. Solo accesible vía el endpoint de prueba, nunca desde el flujo automático.
    public boolean probarSolicitudDocumentoDespacho(String nombreCliente, String correoDespacho,
                                                      String radicadoId, String despachoJudicial,
                                                      String nombreActuacion, byte[] pdfAutorizacion) {
        return enviarSolicitudDocumentoDespachoInterno(nombreCliente, correoDespacho, radicadoId,
                despachoJudicial, nombreActuacion, pdfAutorizacion);
    }

    private boolean enviarSolicitudDocumentoDespachoInterno(String nombreCliente, String correoDespacho,
                                                              String radicadoId, String despachoJudicial,
                                                              String nombreActuacion, byte[] pdfAutorizacion) {
        // Bug real encontrado en la auditoría de correos (2026-11-09, "mejora y revisa todos
        // los correos que se despachen perfectamente"): nombreCliente llegaba a este método
        // pero solo se usaba en el registro interno de auditoría -- la carta que de verdad
        // recibe el despacho judicial nunca decía a nombre de quién se pedía el documento,
        // solo "SIE Jurídicos actúa como apoderado judicial dentro del proceso...", sin
        // identificar la parte representada. En un proceso con varias partes eso deja al
        // secretario sin forma de verificar la legitimación de la solicitud.
        String nombreClienteSeguro = (nombreCliente == null || nombreCliente.isBlank())
                ? "la parte que representa en este proceso" : escaparHtml(nombreCliente);
        String cuerpo = """
                <p style="margin:0 0 16px;">Señor(a) Juez / Secretario(a),</p>
                <p style="margin:0 0 16px;">%s, en representación de <strong>%s</strong>, actúa como apoderado
                judicial dentro del proceso con radicado
                <strong>%s</strong>%s, y solicita respetuosamente copia de la pieza procesal correspondiente a
                la siguiente actuación, de la cual el despacho reportó la existencia de documento sin que este
                se encuentre disponible en el portal público de la Rama Judicial:</p>
                <table role="presentation" cellpadding="0" cellspacing="0" style="width:100%%;margin:0 0 16px;background-color:#F7F4EC;border-left:3px solid %s;">
                <tr><td style="padding:14px 18px;">
                <p style="margin:0;">%s</p>
                </td></tr>
                </table>
                <p style="margin:0 0 16px;">La presente solicitud se formula al amparo del artículo 123 del Código
                General del Proceso y de la Ley 1712 de 2014, en los términos del documento de presentación y
                autorización adjunto, expedido por el sistema de gestión judicial de %s.</p>
                <p style="margin:0 0 20px;">Agradecemos remitir el documento solicitado a este mismo correo
                electrónico.</p>
                %s
                """.formatted(
                nombreFirma, nombreClienteSeguro, escaparHtml(radicadoId),
                despachoJudicial != null && !despachoJudicial.isBlank() ? " (" + escaparHtml(despachoJudicial) + ")" : "",
                COLOR_DORADO, escaparHtml(nombreActuacion),
                nombreFirma,
                firmaCierre()
        );
        boolean exito = enviarHtmlConAdjunto(correoDespacho,
                "Solicitud de pieza procesal - Radicado " + radicadoId + " - " + nombreFirma,
                cuerpo, "Autorizacion_" + radicadoId + ".pdf", pdfAutorizacion);
        registroEnvioService.registrar(CanalEnvio.EMAIL, TipoEnvio.CORREO_DESPACHO_JUDICIAL,
                nombreCliente, correoDespacho, "Radicado " + radicadoId + " - " + nombreActuacion, exito);
        return exito;
    }

    // Gap real detectado en la auditoría del plan de desarrollo: digest automático de
    // boletines judiciales nuevos (gerente diario, abogado diario, cliente semanal, ver
    // sie.siejuridicos.vigilancia.BoletinJudicialDigestService) -- un solo correo puede
    // traer VARIOS PDFs (varios casos/actuaciones a la vez), a diferencia de
    // enviarProvidenciaJudicial (un solo documento, envío manual puntual).
    public record Adjunto(String nombreArchivo, byte[] datos) {
    }

    // Gap real detectado en la auditoría del plan de desarrollo: "quiero que todos los
    // boletines nuevos... se envien tanto al gerente, como los boletines de cada caso al
    // cliente" -- digest diario a TODOS los casos para el gerente.
    //
    // ANCHO_DIGEST_INTERNO (960px, no los 600px del resto de correos de marca) -- pedido
    // explícito del usuario (2026-10-31), comparando contra el correo real de Lupa Jurídica:
    // "mandalo como lupa... haz mas ancho el correo". Esto es una tabla operativa densa para
    // gerencia/abogados, no un correo de marca que alguien lea cómodo en el teléfono.
    // Subido de 960 a 1400 (2026-10-31): "no importa que ocupe todo el horizontal, necesito
    // que sea grande" -- en la práctica, casi ningún panel de lectura de correo real supera
    // los ~1200-1300px, así que este tope alto equivale a "ocupa todo el ancho disponible"
    // sin forzar un correo absurdamente ancho en una pantalla gigante.
    private static final int ANCHO_DIGEST_INTERNO = 1400;

    @Async
    public void enviarDigestBoletinGerente(String correoGerente, String cuerpoHtml, List<Adjunto> adjuntos) {
        if (!configuracionEnviosService.estaActivo(ClaveConfiguracionEnvio.BOLETIN_JUDICIAL_CORREO)) {
            log.info("Digest de boletín judicial al gerente omitido: BOLETIN_JUDICIAL_CORREO está apagado desde el panel.");
            return;
        }
        String asunto = "REPORTE DE MOVIMIENTO PROCESAL - GERENCIA GENERAL";
        boolean exito = enviarHtmlConAdjuntos(correoGerente, asunto, cuerpoHtml, adjuntos, ANCHO_DIGEST_INTERNO);
        registroEnvioService.registrar(CanalEnvio.EMAIL, TipoEnvio.BOLETIN_JUDICIAL,
                "Gerencia", correoGerente, adjuntos.size() + " boletín(es)", exito);
    }

    // Pedido explícito del usuario (2026-11-09): "todos los lunes de la semana a las 8 am que
    // le mande a la gerencia un reporte de casos con fallos, radicados no correctos o
    // invalidos, correos y numeros de telefono fallidos o que simplemente no han tenido
    // reportes correctos en las ramas" -- ver ReporteCalidadDatosCasosScheduler/
    // ReporteCalidadDatosCasosService, que arman el cuerpoHtml completo (tablas por
    // categoría de problema) y solo le piden a este método el envío, igual patrón que el
    // resto de digests de este servicio.
    @Async
    public void enviarReporteCalidadDatosGerencia(String correoGerente, String cuerpoHtml, int totalCasosConProblema) {
        if (!configuracionEnviosService.estaActivo(ClaveConfiguracionEnvio.REPORTE_CALIDAD_DATOS_CORREO)) {
            log.info("Reporte semanal de calidad de datos omitido: REPORTE_CALIDAD_DATOS_CORREO está apagado desde el panel.");
            return;
        }
        String asunto = "REPORTE SEMANAL DE CALIDAD DE DATOS - GERENCIA GENERAL";
        boolean exito = enviarHtmlConAdjuntos(correoGerente, asunto, cuerpoHtml, List.of(), ANCHO_DIGEST_INTERNO);
        registroEnvioService.registrar(CanalEnvio.EMAIL, TipoEnvio.REPORTE_CALIDAD_DATOS,
                "Gerencia", correoGerente, totalCasosConProblema + " caso(s) con algún problema detectado", exito);
    }

    // Mismo digest, pero solo con los casos asignados a ESE abogado puntual (pedido
    // explícito del usuario: "a los abogados y sus casos asignados a las 7am").
    @Async
    public void enviarDigestBoletinAbogado(String nombreAbogado, String correoAbogado, String cuerpoHtml, List<Adjunto> adjuntos) {
        if (!configuracionEnviosService.estaActivo(ClaveConfiguracionEnvio.BOLETIN_JUDICIAL_CORREO)) {
            log.info("Digest de boletín judicial a '{}' omitido: BOLETIN_JUDICIAL_CORREO está apagado desde el panel.", nombreAbogado);
            return;
        }
        String asunto = "REPORTE DE MOVIMIENTO PROCESAL - " + (nombreAbogado != null ? nombreAbogado.toUpperCase() : "ABOGADO");
        boolean exito = enviarHtmlConAdjuntos(correoAbogado, asunto, cuerpoHtml, adjuntos, ANCHO_DIGEST_INTERNO);
        registroEnvioService.registrar(CanalEnvio.EMAIL, TipoEnvio.BOLETIN_JUDICIAL,
                nombreAbogado, correoAbogado, adjuntos.size() + " boletín(es)", exito);
    }

    // Digest semanal al CLIENTE de un caso puntual -- SOLO boletines que coinciden por
    // nombre con la actuación esperada (ver BoletinJudicialCache.coincideNombreActuacion):
    // nunca se le manda a un cliente real un documento ambiguo sin que un humano lo
    // confirme primero, a diferencia del gerente/abogado (revisores con criterio propio).
    //
    // REDISEÑADO el 2026-10-31 -- pedido explícito del usuario, inspirado en el correo
    // diario de Lupa Jurídica: "mas que enviar radicado... es que muestre cual es la ultima
    // actualizacion y todos los ultimos documentos de la semana con descripcion". Antes
    // construía su propio cuerpo genérico aquí mismo, sin mostrar ni la última actualización
    // ni describir los documentos -- ahora recibe el cuerpo YA ARMADO (igual que gerente/
    // abogado, ver BoletinJudicialDigestService.construirCuerpoDigest()), que si incluye
    // esa tabla con última actualización, documentos con descripción y el link directo a
    // la consulta de caso.
    // Pedido explícito del usuario (2026-11-09): "hazlo mas ancho" -- antes se quedaba en el
    // ancho por defecto de 600px (pensado para un correo de texto simple de una columna);
    // 680px sigue siendo un ancho seguro para clientes de correo (Outlook, Gmail, Apple Mail)
    // pero deja más aire a la tarjeta de última actuación y a la lista de documentos.
    private static final int ANCHO_DIGEST_CLIENTE = 680;

    public boolean enviarDigestBoletinCliente(String nombreCliente, String correo, String radicadoId, String cuerpoHtml,
                                               List<Adjunto> adjuntos) {
        if (!configuracionEnviosService.estaActivo(ClaveConfiguracionEnvio.BOLETIN_JUDICIAL_CORREO)) {
            log.info("Digest de boletín judicial al cliente omitido: BOLETIN_JUDICIAL_CORREO está apagado desde el panel.");
            return false;
        }
        boolean exito = enviarHtmlConAdjuntos(correo, "Novedades de tu proceso " + radicadoId + " - " + nombreFirma, cuerpoHtml,
                adjuntos, ANCHO_DIGEST_CLIENTE);
        registroEnvioService.registrar(CanalEnvio.EMAIL, TipoEnvio.BOLETIN_JUDICIAL,
                nombreCliente, correo, "Radicado " + radicadoId + " (" + adjuntos.size() + " documento(s))", exito);
        return exito;
    }

    // Mismo criterio que WhatsAppService.enlaceConsultaDirecto (pedido explícito del
    // usuario de que el link ya lleve el radicado embebido, no obligar a escribirlo a
    // mano) -- ver consulta-caso/page.tsx en el frontend, que lo lee y consulta solo al
    // cargar. Público desde el 2026-10-31: BoletinJudicialDigestService.
    // construirCuerpoDigest() lo necesita para mostrar el link directo en el digest de
    // boletines (gerente/abogado/cliente), no solo en el cuerpo armado aquí mismo.
    public String enlaceConsultaDirecto(String radicadoId) {
        return sitioWeb + "/consulta-caso?radicado="
                + java.net.URLEncoder.encode(radicadoId, java.nio.charset.StandardCharsets.UTF_8);
    }

    private String firmaCierre() {
        return """
                <p style="margin:24px 0 0;">Atentamente,<br><strong>Equipo %s</strong></p>
                """.formatted(nombreFirma);
    }

    // Firma propia de enviarRespuestaSolicitud() -- "Gerencia", no "Equipo", para que coincida
    // con la insignia "Respuesta personal de Gerencia" del cuerpo del correo.
    private String firmaCierreGerencia() {
        return """
                <p style="margin:24px 0 0;">Atentamente,<br><strong>Gerencia de %s</strong></p>
                """.formatted(nombreFirma);
    }

    private String botonWhatsapp() {
        if (whatsappUrl.isBlank()) {
            return "";
        }
        return botonCta("Escríbenos por WhatsApp", whatsappUrl);
    }

    // Botón dorado genérico (mismo "sello" visual que .cta-boton del sitio público, ver
    // CLAUDE.md): usado tanto para el enlace de WhatsApp como para el link de acceso a una
    // reunión (ver enviarConfirmacionCita/enviarRecordatorioCita) -- un solo lugar define
    // cómo se ve un botón de acción en un correo, en vez de repetir la tabla HTML por cada uso.
    private String botonCta(String texto, String url) {
        return """
                <table role="presentation" cellpadding="0" cellspacing="0" style="margin:0 0 20px;">
                <tr><td style="background-color:%s;border-radius:4px;">
                <a href="%s" style="display:inline-block;padding:12px 22px;color:#181611;font-family:Arial,Helvetica,sans-serif;font-size:14px;font-weight:bold;text-decoration:none;">%s</a>
                </td></tr>
                </table>
                """.formatted(COLOR_DORADO, url, escaparHtml(texto));
    }

    // Encabezado con el logo real (vía cid:, embebido, no un enlace externo), cuerpo
    // específico de cada correo y pie con el sello de marca, datos de contacto reales y
    // año dinámico. Tabla anidada en vez de flexbox/grid: es el único enfoque que se
    // renderiza de forma consistente en Outlook de escritorio (motor de Word) además de
    // los clientes basados en WebKit/Blink.
    private String plantilla(String tituloInterno, String contenidoHtml) {
        return plantilla(tituloInterno, contenidoHtml, 600);
    }

    // Pedido explícito del usuario (2026-10-31): "haz mas ancho el correo" -- el digest de
    // boletines a gerencia/abogados es una tabla operativa densa (varias columnas, estilo
    // Lupa Jurídica), no un correo de marca/marketing para leer en el teléfono. anchoPx
    // sobrescribe el 600px fijo que SÍ sigue siendo correcto para el resto de correos del
    // sistema (confirmaciones, boletín de marketing, firma electrónica...), que nunca llevan
    // una tabla ancha de verdad.
    private String plantilla(String tituloInterno, String contenidoHtml, int anchoPx) {
        int anioActual = Year.now().getValue();
        boolean hayTelefono = telefono != null && !telefono.isBlank();
        boolean hayCiudad = ciudad != null && !ciudad.isBlank();
        // Se escapa cada dato antes de unirlo: escaparHtml(contacto) completo habría
        // convertido la entidad &middot; en &amp;middot; (texto literal roto).
        String contacto = (hayTelefono ? escaparHtml(telefono) : "")
                + (hayTelefono && hayCiudad ? " &middot; " : "")
                + (hayCiudad ? escaparHtml(ciudad) : "");

        return """
                <!DOCTYPE html>
                <html lang="es">
                <head>
                <meta charset="UTF-8">
                <meta name="viewport" content="width=device-width, initial-scale=1.0">
                <meta name="color-scheme" content="light">
                <title>{{TITULO}}</title>
                </head>
                <body style="margin:0;padding:0;background-color:{{FONDO}};">
                <table role="presentation" width="100%" cellpadding="0" cellspacing="0" style="background-color:{{FONDO}};padding:32px 16px;">
                <tr>
                <td align="center">
                <table role="presentation" width="{{ANCHO}}" cellpadding="0" cellspacing="0" style="max-width:{{ANCHO}}px;width:100%;background-color:#FFFFFF;">
                <tr>
                <td align="center" style="padding:30px 24px 24px;border-bottom:3px solid {{DORADO}};">
                <img src="cid:{{CID_LOGO}}" width="150" alt="{{FIRMA}}" style="display:block;max-width:150px;height:auto;border:0;">
                </td>
                </tr>
                <tr>
                <td style="padding:34px 36px;color:{{TEXTO}};font-size:15px;line-height:1.65;font-family:Georgia,'Times New Roman',serif;">
                {{CONTENIDO}}
                </td>
                </tr>
                <tr>
                <td style="background-color:{{PIE_FONDO}};padding:28px 36px;">
                <table role="presentation" width="100%" cellpadding="0" cellspacing="0">
                <tr><td style="padding-bottom:12px;"><img src="cid:{{CID_SELLO}}" width="42" alt="" style="display:block;border:0;"></td></tr>
                <tr><td style="font-family:Arial,Helvetica,sans-serif;font-size:13px;color:{{DORADO}};font-weight:bold;letter-spacing:0.6px;padding-bottom:6px;">{{FIRMA_MAYUS}}</td></tr>
                <tr><td style="font-family:Arial,Helvetica,sans-serif;font-size:12px;color:{{PIE_SUAVE}};line-height:1.7;padding-bottom:14px;">
                {{CONTACTO}}<br>
                <a href="{{SITIO}}" style="color:{{DORADO}};text-decoration:none;">{{SITIO_SIN_PROTOCOLO}}</a>
                </td></tr>
                <tr><td style="font-family:Arial,Helvetica,sans-serif;font-size:11px;color:{{PIE_TENUE}};border-top:1px solid #33301F;padding-top:14px;">
                &copy; {{ANIO}} {{FIRMA}}. Todos los derechos reservados.
                </td></tr>
                </table>
                </td>
                </tr>
                </table>
                </td>
                </tr>
                </table>
                </body>
                </html>
                """
                .replace("{{TITULO}}", escaparHtml(tituloInterno))
                .replace("{{CONTENIDO}}", contenidoHtml)
                .replace("{{ANCHO}}", String.valueOf(anchoPx))
                .replace("{{FONDO}}", COLOR_FONDO_PAGINA)
                .replace("{{DORADO}}", COLOR_DORADO)
                .replace("{{TEXTO}}", COLOR_TEXTO)
                .replace("{{PIE_FONDO}}", COLOR_PIE_FONDO)
                .replace("{{PIE_SUAVE}}", COLOR_PIE_TEXTO_SUAVE)
                .replace("{{PIE_TENUE}}", COLOR_PIE_TEXTO_TENUE)
                .replace("{{FIRMA}}", escaparHtml(nombreFirma))
                .replace("{{FIRMA_MAYUS}}", escaparHtml(nombreFirma.toUpperCase(Locale.of("es", "CO"))))
                .replace("{{CONTACTO}}", contacto)
                .replace("{{SITIO}}", sitioWeb)
                .replace("{{SITIO_SIN_PROTOCOLO}}", sitioWeb.replaceFirst("^https?://", ""))
                .replace("{{ANIO}}", String.valueOf(anioActual))
                .replace("{{CID_LOGO}}", CID_LOGO)
                .replace("{{CID_SELLO}}", CID_SELLO);
    }

    private boolean enviarHtml(String destinatario, String asunto, String cuerpoHtml) {
        return enviarHtml(destinatario, asunto, cuerpoHtml, false);
    }

    // Bug real encontrado con datos reales: varias celdas de correo en las hojas de la firma
    // traen más de un destinatario separado por ";" (ej. "a@x.com; b@y.com") -- eso es texto
    // libre de una hoja de cálculo, no una dirección RFC 5322 válida. Pasárselo tal cual a
    // MimeMessageHelper.setTo(String) revienta con "Illegal semicolon, not in group" y el
    // correo nunca sale (confirmado: 41 de 89 fallos de un envío real fueron por esto). Se
    // separa por ";" o "," y cada trozo se manda como un destinatario propio de la lista "to"
    // -- todos reciben el mismo correo, como cabría esperar de una celda con varios contactos.
    private static String[] separarCorreos(String correoCrudo) {
        if (correoCrudo == null || correoCrudo.isBlank()) {
            return new String[0];
        }
        return sie.siejuridicos.common.ContactoSanitizer.extraerCorreos(correoCrudo).toArray(String[]::new);
    }

    // esBoletin=true agrega la cabecera List-Unsubscribe: Gmail y otros proveedores
    // aplican reglas de "remitente masivo" a cualquier correo con apariencia de boletín
    // (HTML con plantilla repetida, mismo remitente, múltiples destinatarios similares) y
    // penalizan en la bandeja de spam a quien no la incluya. Solo aplica a los envíos que
    // de verdad son boletín/novedades (enviarBoletin, enviarNotificacionPublicacion,
    // enviarBienvenidaBoletin): un correo transaccional 1:1 (confirmación de solicitud,
    // de cita, código de caso) no la necesita y no se beneficia de ella.
    //
    // Devuelve si el correo se le entregó de verdad al servidor SMTP del destinatario (lo más
    // cerca de "llegó" que se puede confirmar sin un proveedor con webhooks de entrega tipo
    // SES/SendGrid): antes este método no devolvía nada y quien llamaba marcaba "enviado" con
    // solo haberlo intentado, sin saber si en realidad había fallado.
    private boolean enviarHtml(String destinatario, String asunto, String cuerpoHtml, boolean esBoletin) {
        return enviarHtml(destinatario, null, asunto, cuerpoHtml, esBoletin);
    }

    // Variante con copia (CC) -- usada por enviarRespuestaSolicitud() para que gerencia quede
    // copiada en toda respuesta manual, sin duplicar el resto de la lógica de envío (plantilla,
    // alternativa de texto plano, cabeceras de boletín, etc.).
    private boolean enviarHtml(String destinatario, String copiaA, String asunto, String cuerpoHtml, boolean esBoletin) {
        if (bloqueoTotalClientes) {
            log.warn("[SEGURIDAD ACTIVA] Envío de correo CANCELADO hacia '{}' con asunto '{}' (app.bloqueo-total-clientes=true). Cero correos a clientes reales.",
                    destinatario, asunto);
            return true;
        }
        String[] destinatarios = separarCorreos(destinatario);
        if (destinatarios.length == 0) {
            log.warn("No se pudo enviar el correo '{}': '{}' no tiene ninguna dirección válida.", asunto, destinatario);
            return false;
        }
        try {
            MimeMessage mensaje = mailSender.createMimeMessage();
            // MULTIPART_MODE_MIXED_RELATED, no MULTIPART_MODE_RELATED: el modo "related" a
            // secas solo admite UN cuerpo (HTML) más los recursos inline (el logo/sello por
            // cid:) -- no dos versiones alternativas del mismo mensaje. "mixed_related" es
            // el que hace falta para que setText(textoPlano, html) más abajo arme la
            // estructura MIME correcta (multipart/alternative con texto plano + HTML,
            // envuelto en el multipart/related que trae las imágenes inline).
            MimeMessageHelper helper = new MimeMessageHelper(mensaje, MimeMessageHelper.MULTIPART_MODE_MIXED_RELATED, "UTF-8");
            // Nombre del remitente fijado explícitamente aquí, codificado en UTF-8 por
            // MimeMessageHelper (RFC 2047): así el correo siempre muestra "SIE Jurídicos"
            // bien acentuado sin importar qué nombre tenga guardado la cuenta de Gmail en
            // sí (se detectó que esa cuenta tenía el nombre guardado con una codificación
            // rota, mostrando "SIE JURÃ­DICOS" en la bandeja del destinatario).
            helper.setFrom(remitente, nombreFirma);
            helper.setTo(destinatarios);
            if (copiaA != null && !copiaA.isBlank()) {
                String[] copias = separarCorreos(copiaA);
                if (copias.length > 0) {
                    helper.setCc(copias);
                }
            }
            // Un remitente coherente entre "From" y "Reply-To" (misma cuenta ya usada
            // para las notificaciones al admin) es una señal más de legitimidad para los
            // filtros de spam, además de ser simplemente lo correcto: si alguien responde,
            // la respuesta debe llegar a una bandeja que sí se revisa.
            helper.setReplyTo(correoAdmin);
            helper.setSubject(asunto);
            String htmlCompleto = plantilla(asunto, cuerpoHtml);
            // Bug real de entregabilidad encontrado en esta revisión (reportado por el
            // usuario: los correos a Hotmail/Outlook no llegaban): SPF, DKIM y el alineamiento
            // From/Reply-To ya estaban correctos (MAIL_FROM = la misma cuenta de Gmail
            // autenticada), así que no era un fallo de configuración -- Gmail nunca rechazaba
            // el envío (cero errores en los logs del servidor). Un correo enviado SOLO en HTML,
            // sin una alternativa de texto plano, es justo el patrón que los filtros de
            // Microsoft penalizan como señal de spam/phishing, incluso cuando la autenticación
            // es perfecta -- da igual cuán legítimo sea el remitente si el mensaje en sí tiene
            // esa forma. Toda la plantilla ya pasa por htmlAPlano() para generar esa versión
            // automáticamente, sin duplicar el contenido de cada correo por separado.
            helper.setText(htmlAPlano(htmlCompleto), htmlCompleto);
            helper.addInline(CID_LOGO, logoResource, "image/png");
            helper.addInline(CID_SELLO, selloResource, "image/png");
            if (esBoletin) {
                // El par List-Unsubscribe + List-Unsubscribe-Post (no uno sin el otro) es lo
                // que Gmail/Yahoo exigen desde 2024 para remitentes masivos, y Microsoft
                // también lo trata como señal de legitimidad: sin el "-Post", algunos clientes
                // de correo ni siquiera muestran el botón de "darse de baja" de un clic.
                mensaje.addHeader("List-Unsubscribe", "<mailto:" + correoAdmin + "?subject=Baja%20del%20bolet%C3%ADn>");
                mensaje.addHeader("List-Unsubscribe-Post", "List-Unsubscribe=One-Click");
            }
            mailSender.send(mensaje);
            return true;
        } catch (MessagingException | UnsupportedEncodingException | MailException ex) {
            log.warn("No se pudo enviar el correo '{}' a {}: {}", asunto, destinatario, ex.getMessage());
            return false;
        }
    }

    // Variante con adjunto binario (ver enviarDocumentoFirmadoFinal): mismo
    // MULTIPART_MODE_MIXED_RELATED que enviarHtml ya usa, que admite adjuntos sin cambiar de
    // modo -- "mixed" es justamente el nivel que agrupa el adjunto junto al cuerpo
    // "related" (HTML + imágenes inline).
    private static boolean esperarAntesDeReintentar(int intento) {
        try {
            Thread.sleep(2_000L * intento);
            return true;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    private boolean enviarHtmlConAdjunto(String destinatario, String asunto, String cuerpoHtml,
                                          String nombreAdjunto, byte[] datosAdjunto) {
        if (bloqueoTotalClientes) {
            log.warn("[SEGURIDAD ACTIVA] Envío de correo con adjunto CANCELADO hacia '{}' con asunto '{}' (app.bloqueo-total-clientes=true).",
                    destinatario, asunto);
            return true;
        }
        String[] destinatarios = separarCorreos(destinatario);
        if (destinatarios.length == 0) {
            log.warn("No se pudo enviar el correo '{}': '{}' no tiene ninguna dirección válida.", asunto, destinatario);
            return false;
        }
        try {
            MimeMessage mensaje = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mensaje, MimeMessageHelper.MULTIPART_MODE_MIXED_RELATED, "UTF-8");
            helper.setFrom(remitente, nombreFirma);
            helper.setTo(destinatarios);
            helper.setReplyTo(correoAdmin);
            helper.setSubject(asunto);
            String htmlCompleto = plantilla(asunto, cuerpoHtml);
            helper.setText(htmlAPlano(htmlCompleto), htmlCompleto);
            helper.addInline(CID_LOGO, logoResource, "image/png");
            helper.addInline(CID_SELLO, selloResource, "image/png");
            helper.addAttachment(nombreAdjunto, new org.springframework.core.io.ByteArrayResource(datosAdjunto), "application/pdf");
            mailSender.send(mensaje);
            return true;
        } catch (MessagingException | UnsupportedEncodingException | MailException ex) {
            log.warn("No se pudo enviar el correo con adjunto '{}' a {}: {}", asunto, destinatario, ex.getMessage());
            return false;
        }
    }

    // Igual que enviarHtmlConAdjunto, pero con VARIOS documentos en el mismo correo (ver
    // Adjunto) -- los digest de boletín judicial pueden traer varios PDFs de casos/
    // actuaciones distintas en un solo envío, a diferencia del resto de este servicio.
    private boolean enviarHtmlConAdjuntos(String destinatario, String asunto, String cuerpoHtml, List<Adjunto> adjuntos) {
        return enviarHtmlConAdjuntos(destinatario, asunto, cuerpoHtml, adjuntos, 600);
    }

    // anchoPx: ver el comentario de plantilla(titulo, contenido, anchoPx) -- el digest a
    // gerencia/abogados lo usa con 960, el resto (cliente) se queda en el 600 por defecto.
    private boolean enviarHtmlConAdjuntos(String destinatario, String asunto, String cuerpoHtml, List<Adjunto> adjuntos, int anchoPx) {
        if (bloqueoTotalClientes) {
            log.warn("[SEGURIDAD ACTIVA] Envío de correo con {} adjunto(s) CANCELADO hacia '{}' con asunto '{}' (app.bloqueo-total-clientes=true).",
                    adjuntos.size(), destinatario, asunto);
            return true;
        }
        String[] destinatarios = separarCorreos(destinatario);
        if (destinatarios.length == 0) {
            log.warn("No se pudo enviar el correo '{}': '{}' no tiene ninguna dirección válida.", asunto, destinatario);
            return false;
        }
        try {
            MimeMessage mensaje = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mensaje, MimeMessageHelper.MULTIPART_MODE_MIXED_RELATED, "UTF-8");
            helper.setFrom(remitente, nombreFirma);
            helper.setTo(destinatarios);
            helper.setReplyTo(correoAdmin);
            helper.setSubject(asunto);
            String htmlCompleto = plantilla(asunto, cuerpoHtml, anchoPx);
            helper.setText(htmlAPlano(htmlCompleto), htmlCompleto);
            helper.addInline(CID_LOGO, logoResource, "image/png");
            helper.addInline(CID_SELLO, selloResource, "image/png");
            for (Adjunto adjunto : adjuntos) {
                helper.addAttachment(adjunto.nombreArchivo(),
                        new org.springframework.core.io.ByteArrayResource(adjunto.datos()), "application/pdf");
            }
            mailSender.send(mensaje);
            return true;
        } catch (MessagingException | UnsupportedEncodingException | MailException ex) {
            log.warn("No se pudo enviar el correo con {} adjunto(s) '{}' a {}: {}",
                    adjuntos.size(), asunto, destinatario, ex.getMessage());
            return false;
        }
    }

    private String escaparHtml(String texto) {
        return texto == null ? "" : texto
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;");
    }

    // Genera la alternativa de texto plano exigida por enviarHtml() (ver el comentario ahí:
    // un correo solo-HTML es en sí mismo una señal de spam para Microsoft, sin importar la
    // autenticación). No es una conversión HTML->texto de propósito general, sino la mínima
    // necesaria para ESTA plantilla propia (nunca procesa HTML de terceros ni contenido de
    // usuarios sin escapar primero, ver escaparHtml): quita <head> completo, convierte los
    // enlaces a "texto (URL)" para no perder el destino, convierte saltos de bloque en saltos
    // de línea reales, quita cualquier etiqueta restante, decodifica las entidades que esta
    // misma plantilla usa, y colapsa líneas en blanco repetidas.
    private static final Pattern HTML_HEAD = Pattern.compile("(?is)<head\\b.*?</head>");
    private static final Pattern HTML_ENLACE = Pattern.compile("(?is)<a\\s+[^>]*href=\"([^\"]*)\"[^>]*>(.*?)</a>");
    private static final Pattern HTML_SALTO_BLOQUE = Pattern.compile(
            "(?i)<br\\s*/?>|</p>|</tr>|</table>|</div>|</h[1-6]>|</li>");
    private static final Pattern HTML_ETIQUETA = Pattern.compile("<[^>]+>");
    private static final Pattern LINEAS_EN_BLANCO_REPETIDAS = Pattern.compile("\\n{3,}");

    // Sin "private" (paquete), a propósito, solo para que EmailServiceHtmlAPlanoTest pueda
    // probarlo directamente en vez de tener que armar un MimeMessage completo para inspeccionar
    // la parte de texto plano.
    static String htmlAPlano(String html) {
        String texto = HTML_HEAD.matcher(html).replaceAll("");
        texto = HTML_ENLACE.matcher(texto).replaceAll(mr -> {
            String destino = mr.group(1).strip();
            String etiqueta = mr.group(2).replaceAll("(?i)<[^>]+>", "").strip();
            return etiqueta.equals(destino) ? destino : etiqueta + " (" + destino + ")";
        });
        texto = HTML_SALTO_BLOQUE.matcher(texto).replaceAll("\n");
        texto = HTML_ETIQUETA.matcher(texto).replaceAll("");
        texto = texto
                .replace("&nbsp;", " ")
                .replace("&middot;", "-")
                .replace("&copy;", "(c)")
                .replace("&rarr;", "->")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&amp;", "&");
        texto = Arrays.stream(texto.split("\n"))
                .map(String::strip)
                .collect(Collectors.joining("\n"));
        texto = LINEAS_EN_BLANCO_REPETIDAS.matcher(texto).replaceAll("\n\n");
        return texto.strip();
    }
}
