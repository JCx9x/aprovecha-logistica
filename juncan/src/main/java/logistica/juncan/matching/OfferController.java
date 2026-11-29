package logistica.juncan.matching;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import logistica.juncan.matching.OfferDtos.CreateOfferRequest;
import logistica.juncan.matching.OfferDtos.OfferResponse;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/organizations/{orgId}/matches/{matchId}/offers")
public class OfferController {

    private final OfferService service;

    public OfferController(OfferService service) {
        this.service = service;
    }

    @GetMapping
    public List<OfferResponse> list(@PathVariable UUID orgId, @PathVariable UUID matchId) {
        return service.list(orgId, matchId).stream().map(o -> OfferResponse.from(o, orgId)).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public OfferResponse make(@PathVariable UUID orgId, @PathVariable UUID matchId,
            @Valid @RequestBody CreateOfferRequest request) {
        return OfferResponse.from(service.make(orgId, matchId, request), orgId);
    }

    @PostMapping("/{offerId}/accept")
    public OfferResponse accept(@PathVariable UUID orgId, @PathVariable UUID matchId, @PathVariable UUID offerId) {
        return OfferResponse.from(service.accept(orgId, matchId, offerId), orgId);
    }

    @PostMapping("/{offerId}/reject")
    public OfferResponse reject(@PathVariable UUID orgId, @PathVariable UUID matchId, @PathVariable UUID offerId) {
        return OfferResponse.from(service.reject(orgId, matchId, offerId), orgId);
    }

    @PostMapping("/{offerId}/withdraw")
    public OfferResponse withdraw(@PathVariable UUID orgId, @PathVariable UUID matchId,
            @PathVariable UUID offerId) {
        return OfferResponse.from(service.withdraw(orgId, matchId, offerId), orgId);
    }
}
