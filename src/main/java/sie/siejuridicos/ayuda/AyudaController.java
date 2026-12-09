package sie.siejuridicos.ayuda;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import sie.siejuridicos.security.UsuarioInternoPrincipal;

// Asistente de ayuda del panel: soporte 24/7 para el equipo interno sobre cómo usar el
// sistema. Solo usuarios internos autenticados (a diferencia del chatbot público).
@RestController
@RequestMapping("/api/admin/ayuda")
@PreAuthorize("hasAnyRole('ADMIN_GENERAL', 'ABOGADO')")
public class AyudaController {

    private final AyudaService ayudaService;

    public AyudaController(AyudaService ayudaService) {
        this.ayudaService = ayudaService;
    }

    @PostMapping("/mensaje")
    public ResponseEntity<AyudaResponse> mensaje(@Valid @RequestBody AyudaRequest request,
                                                  @AuthenticationPrincipal UsuarioInternoPrincipal principal) {
        return ResponseEntity.ok(ayudaService.responder(principal.getId(), request));
    }
}
