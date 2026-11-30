package logistica.juncan.bookings;

import java.util.List;
import java.util.UUID;
import logistica.juncan.bookings.BookingDtos.BookingResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Reservas de la empresa (E9). Solo las ven sus dos partes; para cualquier otra, {@code 404}. */
@RestController
@RequestMapping("/api/organizations/{orgId}/bookings")
public class BookingController {

    private final BookingService service;

    public BookingController(BookingService service) {
        this.service = service;
    }

    @GetMapping
    public List<BookingResponse> list(@PathVariable UUID orgId,
            @RequestParam(required = false) BookingStatus status, @RequestParam(required = false) UUID matchId) {
        return service.findByParty(orgId, status, matchId);
    }

    @GetMapping("/{bookingId}")
    public BookingResponse get(@PathVariable UUID orgId, @PathVariable UUID bookingId) {
        return service.get(orgId, bookingId);
    }
}
