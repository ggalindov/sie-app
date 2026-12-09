package sie.siejuridicos.ayuda;

// derivarSoporte: el asistente no pudo resolverlo (o no está disponible) y el panel debe
// ofrecer el botón para escribir a soporte por WhatsApp.
public record AyudaResponse(String respuesta, boolean derivarSoporte, String whatsappSoporte) {
}
