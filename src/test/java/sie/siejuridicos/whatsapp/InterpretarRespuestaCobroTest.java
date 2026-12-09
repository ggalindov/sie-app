package sie.siejuridicos.whatsapp;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class InterpretarRespuestaCobroTest {

    private static void todas(String esperado, List<String> textos) {
        textos.forEach(t -> assertEquals(esperado, WhatsAppWebhookController.interpretarRespuesta(t), t));
    }

    @Test
    void lasAfirmacionesClarasSonSi() {
        todas("Sí", List.of("Sí", "si", "SI", "Sí, ya pagué", "Listo, ya pagué. Gracias", "Hola, ya pague", "ok",
                "De acuerdo", "Acepto", "Pagado"));
    }

    @Test
    void lasNegacionesSonNo() {
        todas("No", List.of("No", "no, aún no", "Todavía no", "Aún no he podido", "No he pagado", "Está pendiente"));
    }

    @Test
    void loDemasSeGuardaTalCualYNoMarcaPago() {
        List<String> dudosos = List.of("Saludos", "Solicito plazo", "Si me dan plazo pago el viernes", "¿Ya pagué?",
                "Necesito el recibo", "Señor, quién escribe?", "ok pero cuánto debo", "Sigo esperando la factura");
        dudosos.forEach(t -> assertEquals(t, WhatsAppWebhookController.interpretarRespuesta(t)));
    }
}
