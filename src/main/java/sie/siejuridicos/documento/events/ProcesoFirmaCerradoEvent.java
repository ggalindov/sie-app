package sie.siejuridicos.documento.events;

import java.util.UUID;

// El proceso terminó sin completarse: las partes que ya tenían enlace deben saberlo.
public record ProcesoFirmaCerradoEvent(UUID documentoId, Causa causa) {

    public enum Causa { RECHAZADO, CANCELADO, EXPIRADO }
}
