package logistica.juncan.pricing;

import java.util.UUID;
import logistica.juncan.pricing.PricingDtos.PriceEstimateResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** Precio recomendado de aprovechamiento de una coincidencia, con su explicación (E8-1). */
@RestController
public class PricingController {

    private final PricingService service;

    public PricingController(PricingService service) {
        this.service = service;
    }

    @GetMapping("/api/organizations/{orgId}/matches/{matchId}/price-estimate")
    public PriceEstimateResponse estimate(@PathVariable UUID orgId, @PathVariable UUID matchId) {
        return service.estimate(orgId, matchId);
    }
}
