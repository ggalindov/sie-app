package sie.siejuridicos.ayuda;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import sie.siejuridicos.common.exception.LimiteChatbotExcedidoException;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AyudaServiceTest {

    private final AyudaUsoRepository uso = mock(AyudaUsoRepository.class);
    private final ChatClient chatClient = mock(ChatClient.class, Mockito.RETURNS_DEEP_STUBS);

    private AyudaService servicio(String apiKey, long presupuesto, int porHora, String respuestaIa) throws Exception {
        ChatClient.Builder builder = mock(ChatClient.Builder.class, Mockito.RETURNS_DEEP_STUBS);
        when(builder.defaultSystem(anyString()).build()).thenReturn(chatClient);
        when(chatClient.prompt().messages(anyList()).options(Mockito.any()).call().chatResponse())
                .thenReturn(new ChatResponse(List.of(new Generation(new AssistantMessage(respuestaIa)))));
        return new AyudaService(builder, uso, "claude-haiku-5-5", 450, presupuesto, 1, 5, porHora, "573126029742", apiKey);
    }

    private static AyudaRequest pregunta(String texto) {
        return new AyudaRequest(texto, List.of());
    }

    @Test
    void unaRespuestaNormalNoDerivaASoporte() throws Exception {
        var r = servicio("key", 3_000_000, 40, "1. Entra a Documentos para firma.").responder(1L, pregunta("¿Cómo envío a firmar?"));
        assertFalse(r.derivarSoporte());
        assertEquals("1. Entra a Documentos para firma.", r.respuesta());
        assertEquals("573126029742", r.whatsappSoporte());
    }

    @Test
    void laMarcaDeSoporteSeQuitaDelTextoYActivaLaDerivacion() throws Exception {
        var r = servicio("key", 3_000_000, 40, "Eso es un error técnico.\n[[SOPORTE]]").responder(1L, pregunta("No carga"));
        assertTrue(r.derivarSoporte());
        assertEquals("Eso es un error técnico.", r.respuesta());
    }

    @Test
    void sinPresupuestoDerivaSinLlamarALaApi() throws Exception {
        when(uso.costoMesActualMicroUsd()).thenReturn(3_000_000L);
        var servicio = servicio("key", 3_000_000, 40, "no se usa");
        Mockito.clearInvocations(chatClient); // preparar el simulador también cuenta como llamada
        var r = servicio.responder(1L, pregunta("¿cómo creo un caso?"));
        assertTrue(r.derivarSoporte());
        verify(chatClient, never()).prompt();
    }

    @Test
    void sinLlaveDerivaASoporte() throws Exception {
        assertTrue(servicio("", 3_000_000, 40, "x").responder(1L, pregunta("¿cómo creo un caso?")).derivarSoporte());
    }

    @Test
    void ponerUnTopeDeMensajesPorHoraYUsuario() throws Exception {
        var servicio = servicio("key", 3_000_000, 2, "ok");
        servicio.responder(7L, pregunta("uno"));
        servicio.responder(7L, pregunta("dos"));
        assertThrows(LimiteChatbotExcedidoException.class, () -> servicio.responder(7L, pregunta("tres")));
        // Otro usuario no se ve afectado.
        assertFalse(servicio.responder(8L, pregunta("uno")).derivarSoporte());
    }

    @Test
    void unSaludoYUnAgradecimientoSeResuelvenSinLlamarAlModelo() throws Exception {
        var servicio = servicio("key", 3_000_000, 40, "no se usa");
        Mockito.clearInvocations(chatClient);
        assertFalse(servicio.responder(1L, pregunta("¡Hola!")).derivarSoporte());
        assertTrue(servicio.responder(1L, pregunta("Muchas gracias")).respuesta().startsWith("¡Con gusto"));
        verify(chatClient, never()).prompt();
    }

    @Test
    void laMismaPreguntaSueltaSeSirveDesdeMemoriaSinPagarDeNuevo() throws Exception {
        var servicio = servicio("key", 3_000_000, 40, "1. Entra a Mi perfil.");
        Mockito.clearInvocations(chatClient);
        servicio.responder(1L, pregunta("¿Cómo subo mi firma?"));
        int llamadas = Mockito.mockingDetails(chatClient).getInvocations().size();
        // Otra persona, con tildes y signos distintos: misma pregunta.
        var r = servicio.responder(2L, pregunta("como subo mi firma"));
        assertEquals("1. Entra a Mi perfil.", r.respuesta());
        assertEquals(llamadas, Mockito.mockingDetails(chatClient).getInvocations().size());
    }

    @Test
    void normalizarIgnoraTildesSignosYMayusculas() {
        assertEquals("como envio un documento", AyudaService.normalizar("¿Cómo envío un documento?"));
    }
}
