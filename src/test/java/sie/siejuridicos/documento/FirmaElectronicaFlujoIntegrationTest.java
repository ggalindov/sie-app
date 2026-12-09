package sie.siejuridicos.documento;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import sie.siejuridicos.common.exception.ConflictoNegocioException;
import sie.siejuridicos.common.exception.EntidadInvalidaException;
import sie.siejuridicos.crm.CrmService;
import sie.siejuridicos.crm.TipoClienteCrm;
import sie.siejuridicos.crm.dto.CrearClienteCrmRequest;
import sie.siejuridicos.documento.dto.AsignarParteRequest;
import sie.siejuridicos.documento.dto.ConsentimientoRequest;
import sie.siejuridicos.documento.dto.GeolocalizacionRequest;
import sie.siejuridicos.documento.events.DocumentoListoParaFirmarEvent;
import sie.siejuridicos.documento.events.OtpGeneradoEvent;
import sie.siejuridicos.usuario.UsuarioInternoRepository;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Flujo completo de firma de una parte externa contra la base real, SIN transacción de prueba
// envolvente: varios de los fallos corregidos solo se ven con commits y rollbacks de verdad.
@SpringBootTest(properties = {
        "app.bloqueo-total-clientes=true",
        "app.documento.rfc3161.habilitado=false",
        "app.documento.otp.reenvio-cooldown-segundos=0",
        "app.admin-bootstrap.correo=gerente.firma@sie.local",
        "app.admin-bootstrap.contrasena=ClaveSoloDePrueba2026!",
})
@Import(FirmaElectronicaFlujoIntegrationTest.Capturas.class)
class FirmaElectronicaFlujoIntegrationTest {

    static final Map<UUID, String> TOKENS = new ConcurrentHashMap<>();
    static final Map<UUID, String> CODIGOS = new ConcurrentHashMap<>();
    static final Map<UUID, String> CORREOS = new ConcurrentHashMap<>();
    static final Map<UUID, Long> IDS = new ConcurrentHashMap<>();

    @TestConfiguration
    static class Capturas {
        @Bean
        Escucha escucha() {
            return new Escucha();
        }
    }

    static class Escucha {
        @EventListener
        void enlace(DocumentoListoParaFirmarEvent e) {
            TOKENS.put(e.firmante().getDocumento().getId(), e.urlFirma().substring(e.urlFirma().lastIndexOf('/') + 1));
        }

        @EventListener
        void codigo(OtpGeneradoEvent e) {
            CODIGOS.put(e.firmante().getDocumento().getId(), e.codigoPlano());
        }
    }

    @Autowired private DocumentoAdminService documentoAdminService;
    @Autowired private PublicSignatureService publicSignatureService;
    @Autowired private CrmService crmService;
    @Autowired private UsuarioInternoRepository usuarios;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private sie.siejuridicos.crm.ClienteCrmRepository clientes;
    @Autowired private sie.siejuridicos.registro.RegistroEnvioRepository registros;
    @Autowired private ReenvioEnlaceFirmaService reenvio;
    @Autowired private FirmaRecordatorioService recordatorios;

    private Long gerenteId;
    @Autowired private sie.siejuridicos.usuario.AuthService authService;

    @BeforeEach
    void gerenteConFirma() throws Exception {
        var gerente = usuarios.findAll().stream()
                .filter(u -> "gerente.firma@sie.local".equals(u.getCorreo()))
                .findFirst().orElseThrow();
        gerente.actualizarFirma(png(), "image/png");
        usuarios.save(gerente);
        gerenteId = gerente.getId();
    }

    @Test
    void losIntentosFallidosDeDocumentoQuedanContados() throws Exception {
        UUID documento = emitir("1010101010");
        String token = TOKENS.get(documento);

        for (int i = 0; i < 5; i++) {
            assertThrows(IdentidadInvalidaException.class,
                    () -> publicSignatureService.verificarIdentidad(token, "999", "1.1.1.1", "Mobi"));
        }
        assertEquals(5, entero(documento, "intentos_identidad"));
        // Agotados los intentos, ni siquiera el número correcto entra.
        assertThrows(IdentidadInvalidaException.class,
                () -> publicSignatureService.verificarIdentidad(token, "1010101010", "1.1.1.1", "Mobi"));
    }

    @Test
    void losIntentosFallidosDelCodigoQuedanContados() throws Exception {
        UUID documento = emitir("2020202020");
        String token = TOKENS.get(documento);
        publicSignatureService.verificarIdentidad(token, "2.020.202.020", "1.1.1.1", "Mobi");
        String correcto = CODIGOS.get(documento);
        String errado = correcto.equals("000000") ? "111111" : "000000";

        for (int i = 0; i < 5; i++) {
            assertThrows(OtpInvalidoException.class, () -> publicSignatureService.verificarOtp(token, errado));
        }
        assertThrows(OtpInvalidoException.class, () -> publicSignatureService.verificarOtp(token, correcto));
    }

    @Test
    void unRechazoDeUbicacionNoSaltaElPasoYSePuedeReintentarHastaFirmarYSellar() throws Exception {
        UUID documento = emitir("3030303030");
        String token = TOKENS.get(documento);
        // User-agent de navegador embebido, mucho más largo que la columna.
        String userAgent = "Mozilla/5.0 (iPhone) Mobile " + "x".repeat(600);
        publicSignatureService.verificarIdentidad(token, "3030303030", "1.1.1.1", userAgent);
        publicSignatureService.verificarOtp(token, CODIGOS.get(documento));
        publicSignatureService.registrarConsentimiento(token, new ConsentimientoRequest("Acepto", true));

        publicSignatureService.registrarGeolocalizacion(token, new GeolocalizacionRequest(null, null, null, true));
        assertFalse(publicSignatureService.resumen(token).geolocalizacionRegistrada());

        assertThrows(EntidadInvalidaException.class, () -> publicSignatureService.registrarGeolocalizacion(token,
                new GeolocalizacionRequest(new BigDecimal("999"), BigDecimal.ONE, BigDecimal.ONE, false)));
        publicSignatureService.registrarGeolocalizacion(token, new GeolocalizacionRequest(
                new BigDecimal("4.7109886543"), new BigDecimal("-74.0720920001"), new BigDecimal("50000000"), false));
        assertTrue(publicSignatureService.resumen(token).geolocalizacionRegistrada());

        publicSignatureService.aceptarAdvertenciaSuplantacionIdentidad(token, true);
        publicSignatureService.registrarIdentidad(token, png(), "image/png");
        publicSignatureService.aceptarAdvertenciaSuplantacionVerificacion(token, true);
        publicSignatureService.registrarVerificacionHumana(token, png(), "image/png");
        publicSignatureService.firmar(token, png(), "1.1.1.1", userAgent, "a".repeat(64), "{}", null, "[]");

        assertTrue(publicSignatureService.resumen(token).firmado());
        assertTrue(publicSignatureService.resumen(token).documentoFinalDisponible());
        // Sellado inmediato, sin esperar al reintento programado.
        assertEquals("ENCRIPTADO", estadoDocumento(documento));
        var descarga = publicSignatureService.documentoFinal(token, "1.1.1.1", userAgent);
        assertTrue(descarga.nombreArchivo().endsWith(".pdf"));
        // El sello digital existe, cubre todo el documento y verifica.
        var campos = new com.lowagie.text.pdf.PdfReader(descarga.contenido()).getAcroFields();
        assertEquals(1, campos.getSignedFieldNames().size());
        String campo = (String) campos.getSignedFieldNames().get(0);
        assertTrue(campos.signatureCoversWholeDocument(campo));
        assertTrue(campos.verifySignature(campo).verify());
        assertTrue(publicSignatureService.certificadoEvidencia(token, "1.1.1.1", userAgent).length > 0);
        var seguimiento = documentoAdminService.seguimiento(documento);
        var parte = seguimiento.firmantes().stream().filter(f -> "PARTE".equals(f.tipoFirmante())).findFirst().orElseThrow();
        // Trazabilidad: la parte ya firmó, su imagen y su foto de verificación quedan visibles.
        assertTrue(parte.firmaImagenDisponible());
        assertTrue(parte.fotoVerificacionCapturada());
        assertTrue(documentoAdminService.firmaDeFirmante(documento, UUID.fromString(parte.id())).length > 0);
        // Un firmante no se puede pedir por el id de otro documento.
        assertThrows(sie.siejuridicos.common.exception.RecursoNoEncontradoException.class,
                () -> documentoAdminService.firmaDeFirmante(UUID.randomUUID(), UUID.fromString(parte.id())));
    }

    @Test
    void archivarUnProcesoEnCursoLoInterrumpeYAlDesarchivarContinua() throws Exception {
        UUID documento = emitir("4040404040");
        String tokenViejo = TOKENS.get(documento);

        assertTrue(documentoAdminService.archivar(documento, gerenteId).archivado());
        // Se interrumpe, pero no se anula: sigue en firma de partes.
        assertEquals("EN_FIRMA_PARTES", estadoDocumento(documento));
        assertThrows(TokenFirmaInvalidoException.class, () -> publicSignatureService.resumen(tokenViejo));
        assertThrows(TokenFirmaInvalidoException.class,
                () -> publicSignatureService.verificarIdentidad(tokenViejo, "4040404040", "1.1.1.1", "Mobi"));
        // Sin recordatorios y sin que corra el plazo de vencimiento mientras está archivado.
        assertFalse(recordatorios.procesarDocumento(documento, java.time.LocalDateTime.now().plusDays(60)));
        assertEquals("EN_FIRMA_PARTES", estadoDocumento(documento));
        // No se puede reenviar el enlace de un documento archivado.
        UUID parte = UUID.fromString(documentoAdminService.seguimiento(documento).firmantes().stream()
                .filter(f -> "PARTE".equals(f.tipoFirmante())).findFirst().orElseThrow().id());
        assertThrows(sie.siejuridicos.common.exception.ConflictoNegocioException.class,
                () -> reenvio.reenviar(documento, parte, gerenteId));

        String id = documento.toString();
        assertTrue(documentoAdminService.listar(null, false).stream().noneMatch(d -> d.id().equals(id)));
        assertTrue(documentoAdminService.listar(null, true).stream().anyMatch(d -> d.id().equals(id)));
        var seguimiento = documentoAdminService.seguimiento(documento);
        assertTrue(seguimiento.archivado());
        assertTrue(seguimiento.eventos().stream().anyMatch(e -> "DOCUMENTO_ARCHIVADO".equals(e.tipoEvento())));

        // Al desarchivar, continúa: la parte recibe un enlace nuevo y el anterior queda sin efecto.
        assertFalse(documentoAdminService.desarchivar(documento, gerenteId).archivado());
        String tokenNuevo = TOKENS.get(documento);
        assertTrue(!tokenViejo.equals(tokenNuevo));
        assertThrows(TokenFirmaInvalidoException.class, () -> publicSignatureService.resumen(tokenViejo));
        assertTrue(publicSignatureService.resumen(tokenNuevo) != null);
        assertTrue(documentoAdminService.seguimiento(documento).eventos().stream()
                .anyMatch(e -> "DOCUMENTO_DESARCHIVADO".equals(e.tipoEvento())));
        firmarCompleto(documento, "4040404040");
        assertEquals("ENCRIPTADO", estadoDocumento(documento));
    }

    @Test
    void unDocumentoFirmadoArchivadoNoSePuedeDescargarNiAbrirHastaDesarchivarlo() throws Exception {
        UUID documento = emitir("5050505050");
        String token = TOKENS.get(documento);
        firmarCompleto(documento, "5050505050");
        assertEquals("ENCRIPTADO", estadoDocumento(documento));
        assertTrue(documentoAdminService.descargar(documento, false).length > 0);
        UUID parte = UUID.fromString(documentoAdminService.seguimiento(documento).firmantes().stream()
                .filter(f -> "PARTE".equals(f.tipoFirmante())).findFirst().orElseThrow().id());

        documentoAdminService.archivar(documento, gerenteId);
        var conflicto = sie.siejuridicos.common.exception.ConflictoNegocioException.class;
        assertThrows(conflicto, () -> documentoAdminService.descargar(documento, false));
        assertThrows(conflicto, () -> documentoAdminService.certificadoEvidencia(documento));
        assertThrows(conflicto, () -> documentoAdminService.firmaDeFirmante(documento, parte));
        assertThrows(TokenFirmaInvalidoException.class, () -> publicSignatureService.documentoFinal(token, "1.1.1.1", "Mobi"));
        assertThrows(TokenFirmaInvalidoException.class, () -> publicSignatureService.resumen(token));
        // Sigue siendo válido: su estado legal no cambia.
        assertEquals("ENCRIPTADO", estadoDocumento(documento));

        documentoAdminService.desarchivar(documento, gerenteId);
        assertTrue(documentoAdminService.descargar(documento, false).length > 0);
        assertTrue(publicSignatureService.documentoFinal(token, "1.1.1.1", "Mobi").contenido().length > 0);
    }

    @Test
    void laFirmaPropiaSeVeYSuTamanoSePuedeAjustar() throws Exception {
        authService.actualizarFirma(gerenteId, png(), "image/png");
        assertTrue(authService.imagenFirma(gerenteId).length > 0);
        assertEquals(1.0f, authService.zoomFirma(gerenteId), 0.05f);

        authService.ajustarFirma(gerenteId, 0.6f);
        assertEquals(0.6f, authService.zoomFirma(gerenteId), 0.05f);
        // Se puede volver a agrandar partiendo de lo ya guardado, sin acumular pérdida.
        authService.ajustarFirma(gerenteId, 1.0f);
        assertEquals(1.0f, authService.zoomFirma(gerenteId), 0.05f);
        // Pasarse del máximo se acota para que el trazo no se corte.
        authService.ajustarFirma(gerenteId, 5f);
        assertEquals(1.25f, authService.zoomFirma(gerenteId), 0.05f);
        assertThrows(EntidadInvalidaException.class, () -> authService.ajustarFirma(gerenteId, Float.NaN));
    }

    @Test
    void sinPartesExternasSeSellaApenasSeEmite() throws Exception {
        var creado = documentoAdminService.crear(pdf(), "Solo firma interna", null, null, null, null, gerenteId);
        assertEquals("ENCRIPTADO", estadoDocumento(UUID.fromString(creado.id())));
    }

    @Test
    void ningunaFirmaInternaEsObligatoriaPeroDebeHaberAlMenosUnFirmante() throws Exception {
        // Sin nadie que firme: se rechaza.
        assertThrows(EntidadInvalidaException.class,
                () -> documentoAdminService.crear(pdf(), "Vacio", null, null, null, null, gerenteId, false));
        // Solo firma la parte externa: quien emite no firma y el proceso avanza igual.
        var cliente = crmService.crearCliente(new CrearClienteCrmRequest(TipoClienteCrm.PERSONA_NATURAL,
                "Solo Parte", "6060606060", "solo.parte." + UUID.randomUUID() + "@sie.local", "3000000000",
                null, null, null, null, null));
        var creado = documentoAdminService.crear(pdf(), "Solo la parte", null, null, null,
                java.util.List.of(new AsignarParteRequest(cliente.id(), DocumentoFirmante.CANAL_EMAIL)), gerenteId, false);
        UUID documento = UUID.fromString(creado.id());
        assertEquals("EN_FIRMA_PARTES", estadoDocumento(documento));
        assertTrue(documentoAdminService.seguimiento(documento).firmantes().stream()
                .noneMatch(f -> f.tipoFirmante().startsWith("STAFF")));
        firmarCompleto(documento, "6060606060");
        assertEquals("ENCRIPTADO", estadoDocumento(documento));
    }

    @Test
    void unMotivoDeRechazoLargoNoImpideRechazar() throws Exception {
        UUID documento = emitir("4040404040");
        publicSignatureService.rechazar(TOKENS.get(documento), "no estoy de acuerdo ".repeat(90), "1.1.1.1", "Mobi");
        assertEquals("ANULADO", estadoDocumento(documento));
    }

    @Test
    void laBaseAceptaElEventoDeSelladoFallido() {
        String definicion = jdbc.queryForObject("SELECT pg_get_constraintdef(oid) FROM pg_constraint "
                + "WHERE conname = 'documento_eventos_tipo_check'", String.class);
        assertTrue(definicion.contains(DocumentoEvento.TIPO_SELLADO_FALLIDO));
    }

    @Test
    void noSeAsignaUnaParteSinNumeroDeDocumento() {
        assertThrows(EntidadInvalidaException.class, () -> emitir(null));
    }

    @Test
    void reenviarElEnlaceInvalidaElAnteriorYDevuelveLosIntentos() throws Exception {
        UUID documento = emitir("5050505050");
        String anterior = TOKENS.get(documento);
        for (int i = 0; i < 5; i++) {
            assertThrows(IdentidadInvalidaException.class,
                    () -> publicSignatureService.verificarIdentidad(anterior, "999", "1.1.1.1", "Mobi"));
        }
        reenvio.reenviar(documento, parte(documento), gerenteId);

        String nuevo = TOKENS.get(documento);
        assertThrows(TokenFirmaInvalidoException.class, () -> publicSignatureService.resumen(anterior));
        publicSignatureService.verificarIdentidad(nuevo, "5050505050", "1.1.1.1", "Mobi");
        // Sin esperar un minuto no se repite.
        assertThrows(ConflictoNegocioException.class, () -> reenvio.reenviar(documento, parte(documento), gerenteId));
    }

    @Test
    void reenviarReactivaUnProcesoVencidoYReiniciaElPlazo() throws Exception {
        UUID documento = emitir("6060606060");
        recordatorios.procesarDocumento(documento, java.time.LocalDateTime.now().plusDays(11));
        assertEquals("ANULADO", estadoDocumento(documento));

        reenvio.reenviar(documento, parte(documento), gerenteId);

        assertEquals("EN_FIRMA_PARTES", estadoDocumento(documento));
        assertEquals("Contrato de prueba", publicSignatureService.resumen(TOKENS.get(documento)).documentoNombre());
        // El barrido siguiente no lo vuelve a anular aunque hayan pasado 10 días desde la emisión.
        jdbc.update("UPDATE documento_firmantes SET creado_en = creado_en - INTERVAL '30 days' WHERE documento_id = ?",
                documento);
        assertFalse(recordatorios.procesarDocumento(documento, java.time.LocalDateTime.now()));
        assertEquals("EN_FIRMA_PARTES", estadoDocumento(documento));
    }

    @Test
    void noSeReenviaUnProcesoRechazado() throws Exception {
        UUID documento = emitir("7070707070");
        publicSignatureService.rechazar(TOKENS.get(documento), "no", "1.1.1.1", "Mobi");
        assertThrows(ConflictoNegocioException.class, () -> reenvio.reenviar(documento, parte(documento), gerenteId));
    }

    @Test
    void cadaMomentoDelProcesoAvisaAQuienCorrespondeYEnOrden() throws Exception {
        UUID primero = crearCliente("8181000001", "uno." + UUID.randomUUID() + "@sie.local");
        UUID segundo = crearCliente("8181000002", "dos." + UUID.randomUUID() + "@sie.local");
        String correoUno = CORREOS.get(primero);
        String correoDos = CORREOS.get(segundo);
        UUID documento = UUID.fromString(documentoAdminService.crear(pdf(), "Orden " + primero, null, null, null,
                java.util.List.of(new AsignarParteRequest(IDS.get(primero), DocumentoFirmante.CANAL_EMAIL),
                        new AsignarParteRequest(IDS.get(segundo), DocumentoFirmante.CANAL_EMAIL)), gerenteId).id());
        // Firma secuencial: solo el primero recibe enlace.
        esperarEnvios(correoUno, "ENLACE_FIRMA_DOCUMENTO", 1);
        assertEquals(0, envios(correoDos, "ENLACE_FIRMA_DOCUMENTO"));

        firmarCompleto(documento, "8181000001");
        esperarEnvios(correoDos, "ENLACE_FIRMA_DOCUMENTO", 1);
        esperarEnvios(correoUno, "AVISO_PROCESO_FIRMA", 1);
        esperarEnvios("gerente.firma@sie.local", "AVISO_PROCESO_FIRMA", "Avance de firma - Orden " + primero, 1);
        assertEquals(0, envios(correoUno, "DOCUMENTO_FIRMADO_FINAL"));

        firmarCompleto(documento, "8181000002");
        esperarEnvios(correoUno, "DOCUMENTO_FIRMADO_FINAL", 1);
        esperarEnvios(correoDos, "DOCUMENTO_FIRMADO_FINAL", 1);
        esperarEnvios("gerente.firma@sie.local", "DOCUMENTO_FIRMADO_FINAL", "Orden " + primero, 1);
        // El último no recibe un "recibimos tu firma": le llega directamente el documento.
        assertEquals(0, envios(correoDos, "AVISO_PROCESO_FIRMA"));
    }

    @Test
    void alCancelarOVencerSeAvisaALasPartes() throws Exception {
        UUID cancelado = emitir("8282000001");
        documentoAdminService.cancelar(cancelado, "prueba", gerenteId);
        esperarEnvios(correoParte(cancelado), "AVISO_PROCESO_FIRMA", 1);

        UUID vencido = emitir("8282000002");
        recordatorios.procesarDocumento(vencido, java.time.LocalDateTime.now().plusDays(11));
        esperarEnvios(correoParte(vencido), "AVISO_PROCESO_FIRMA", 1);
    }

    private void firmarCompleto(UUID documento, String cedula) throws Exception {
        String token = TOKENS.get(documento);
        publicSignatureService.verificarIdentidad(token, cedula, "1.1.1.1", "Mobi");
        publicSignatureService.verificarOtp(token, CODIGOS.get(documento));
        publicSignatureService.registrarConsentimiento(token, new ConsentimientoRequest("Acepto", true));
        publicSignatureService.registrarGeolocalizacion(token,
                new GeolocalizacionRequest(BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE, false));
        publicSignatureService.aceptarAdvertenciaSuplantacionIdentidad(token, true);
        publicSignatureService.registrarIdentidad(token, png(), "image/png");
        publicSignatureService.aceptarAdvertenciaSuplantacionVerificacion(token, true);
        publicSignatureService.registrarVerificacionHumana(token, png(), "image/png");
        publicSignatureService.firmar(token, png(), "1.1.1.1", "Mobi", "a".repeat(64), "{}", null, "[]");
    }

    private UUID crearCliente(String cedula, String correo) {
        var cliente = crmService.crearCliente(new CrearClienteCrmRequest(TipoClienteCrm.PERSONA_NATURAL,
                "Parte " + cedula, cedula, correo, "3000000000", null, null, null, null, null));
        UUID clave = UUID.randomUUID();
        CORREOS.put(clave, correo);
        IDS.put(clave, cliente.id());
        return clave;
    }

    private String correoParte(UUID documento) {
        Long cliente = jdbc.queryForObject("SELECT cliente_crm_id FROM documento_firmantes WHERE documento_id = ? "
                + "AND tipo_firmante = 'PARTE'", Long.class, documento);
        return clientes.findById(cliente).orElseThrow().getCorreo();
    }

    // La bitácora cifra o no el contacto según configuración: se busca por el listado del servicio.
    private long envios(String correo, String tipo) {
        return envios(correo, tipo, null);
    }

    private long envios(String correo, String tipo, String resumen) {
        return registros.findAll().stream()
                .filter(r -> correo.equals(r.getDestinatarioContacto()) && tipo.equals(r.getTipo().name()))
                .filter(r -> resumen == null || resumen.equals(r.getResumen()))
                .count();
    }

    private void esperarEnvios(String correo, String tipo, int esperados) throws InterruptedException {
        esperarEnvios(correo, tipo, null, esperados);
    }

    private void esperarEnvios(String correo, String tipo, String resumen, int esperados) throws InterruptedException {
        for (int i = 0; i < 50 && envios(correo, tipo, resumen) < esperados; i++) {
            Thread.sleep(100);
        }
        assertEquals(esperados, envios(correo, tipo, resumen), tipo + " a " + correo);
    }

    private UUID parte(UUID documento) {
        return jdbc.queryForObject("SELECT id FROM documento_firmantes WHERE documento_id = ? "
                + "AND tipo_firmante = 'PARTE'", UUID.class, documento);
    }

    private UUID emitir(String cedula) throws Exception {
        var cliente = crmService.crearCliente(new CrearClienteCrmRequest(TipoClienteCrm.PERSONA_NATURAL,
                "Parte de Prueba", cedula, "parte." + UUID.randomUUID() + "@sie.local", "3000000000",
                null, null, null, null, null));
        var creado = documentoAdminService.crear(pdf(), "Contrato de prueba", null, null, null,
                java.util.List.of(new AsignarParteRequest(cliente.id(), DocumentoFirmante.CANAL_EMAIL)), gerenteId);
        return UUID.fromString(creado.id());
    }

    private int entero(UUID documento, String columna) {
        return jdbc.queryForObject("SELECT " + columna + " FROM documento_firmantes WHERE documento_id = ? "
                + "AND tipo_firmante = 'PARTE'", Integer.class, documento);
    }

    private String estadoDocumento(UUID documento) {
        return jdbc.queryForObject("SELECT estado_documento FROM documentos_firma WHERE id = ?", String.class, documento);
    }

    private static byte[] pdf() throws Exception {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream salida = new ByteArrayOutputStream()) {
            doc.addPage(new PDPage());
            doc.save(salida);
            return salida.toByteArray();
        }
    }

    private static byte[] png() throws Exception {
        BufferedImage imagen = new BufferedImage(300, 120, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = imagen.createGraphics();
        g.setColor(Color.BLACK);
        g.drawLine(20, 60, 280, 70);
        g.dispose();
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        ImageIO.write(imagen, "png", salida);
        return salida.toByteArray();
    }
}
