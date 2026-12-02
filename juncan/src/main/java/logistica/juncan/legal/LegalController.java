package logistica.juncan.legal;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import logistica.juncan.legal.LegalDtos.AcceptRequest;
import logistica.juncan.legal.LegalDtos.LegalStatusResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Condiciones legales vigentes y su aceptación por la persona de la petición. */
@RestController
@RequestMapping("/api/legal")
public class LegalController {

    private final LegalService service;

    public LegalController(LegalService service) {
        this.service = service;
    }

    @GetMapping("/status")
    public LegalStatusResponse status() {
        return service.status();
    }

    @PostMapping("/acceptances")
    public LegalStatusResponse accept(@Valid @RequestBody AcceptRequest body, HttpServletRequest request) {
        return service.accept(body.documentIds(), request.getRemoteAddr(), request.getHeader(HttpHeaders.USER_AGENT));
    }
}
