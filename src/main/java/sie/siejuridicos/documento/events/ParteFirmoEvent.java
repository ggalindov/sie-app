package sie.siejuridicos.documento.events;

import java.util.UUID;

public record ParteFirmoEvent(UUID documentoId, UUID firmanteId) {
}
