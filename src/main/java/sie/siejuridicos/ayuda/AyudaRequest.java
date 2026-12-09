package sie.siejuridicos.ayuda;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import sie.siejuridicos.chatbot.dto.TurnoChatDto;

import java.util.List;

public record AyudaRequest(
        @NotBlank(message = "Escribe tu pregunta")
        @Size(max = 1000, message = "La pregunta no puede superar los 1000 caracteres")
        String mensaje,

        @Valid
        @Size(max = 20, message = "El historial de la conversación es demasiado largo")
        List<TurnoChatDto> historial
) {
}
