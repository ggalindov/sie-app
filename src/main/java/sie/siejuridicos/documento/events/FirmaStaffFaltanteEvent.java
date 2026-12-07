package sie.siejuridicos.documento.events;

import java.util.UUID;

// Se emitió un documento y algún gerente o abogado firmante no ha cargado su firma: la orden no
// avanza hasta que lo haga.
public record FirmaStaffFaltanteEvent(UUID documentoId) {
}
