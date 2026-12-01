package logistica.juncan.pricing;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PriceEstimateRepository extends JpaRepository<PriceEstimate, UUID> {

    /** Último cálculo de la coincidencia con esa versión de la fórmula. */
    Optional<PriceEstimate> findFirstByMatchIdAndFormulaVersionOrderByCreatedAtDesc(UUID matchId, String formulaVersion);
}
