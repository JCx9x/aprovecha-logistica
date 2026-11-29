package logistica.juncan.matching;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OfferRepository extends JpaRepository<Offer, UUID> {

    List<Offer> findByMatchIdOrderByCreatedAt(UUID matchId);

    Optional<Offer> findByIdAndMatchId(UUID id, UUID matchId);

    Optional<Offer> findByMatchIdAndStatus(UUID matchId, OfferStatus status);

    /** Caducidad perezosa: se aplica cada vez que se lee o escribe la negociación de una coincidencia. */
    @Modifying(flushAutomatically = true)
    @Query(value = """
            update offers set status = 'expired'
            where match_id = :matchId and status = 'pending' and expires_at <= now()
            """, nativeQuery = true)
    int expirePending(@Param("matchId") UUID matchId);
}
