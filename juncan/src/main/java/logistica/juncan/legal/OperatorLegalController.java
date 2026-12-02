package logistica.juncan.legal;

import jakarta.validation.Valid;
import java.util.List;
import logistica.juncan.legal.LegalDtos.PublishRequest;
import logistica.juncan.legal.LegalDtos.PublishedDocumentResponse;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Versiones de las condiciones legales para el operador. Sin ser operador, {@code 403}. */
@RestController
@RequestMapping("/api/operator/legal/documents")
public class OperatorLegalController {

    private final LegalService service;

    public OperatorLegalController(LegalService service) {
        this.service = service;
    }

    @GetMapping
    public List<PublishedDocumentResponse> history() {
        return service.history();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PublishedDocumentResponse publish(@Valid @RequestBody PublishRequest request) {
        return service.publish(request);
    }
}
