package logistica.juncan.verification;

import java.util.List;
import java.util.UUID;
import logistica.juncan.organizations.VerificationStatus;
import logistica.juncan.verification.VerificationDtos.DocumentResponse;
import logistica.juncan.verification.VerificationDtos.OperatorDocumentResponse;
import logistica.juncan.verification.VerificationDtos.RejectDocumentRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/operator/verification-documents")
public class OperatorVerificationController {

    private final VerificationService service;

    public OperatorVerificationController(VerificationService service) {
        this.service = service;
    }

    @GetMapping
    public List<OperatorDocumentResponse> list(
            @RequestParam(defaultValue = "pending") String status) {
        VerificationStatus parsed = VerificationStatus.valuesByValue(status);
        return service.listForOperator(parsed).stream()
                .map(view -> OperatorDocumentResponse.from(view.document(), view.organization()))
                .toList();
    }

    @PostMapping("/{id}/approve")
    public DocumentResponse approve(@PathVariable UUID id) {
        return DocumentResponse.from(service.approve(id));
    }

    @PostMapping("/{id}/reject")
    public DocumentResponse reject(@PathVariable UUID id, @Valid @RequestBody RejectDocumentRequest request) {
        return DocumentResponse.from(service.reject(id, request.reason()));
    }
}
