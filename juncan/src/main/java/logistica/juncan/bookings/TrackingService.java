package logistica.juncan.bookings;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import logistica.juncan.bookings.BookingDtos.DriverSessionResponse;
import logistica.juncan.bookings.BookingDtos.PingRequest;
import logistica.juncan.bookings.BookingDtos.PingsResult;
import logistica.juncan.bookings.BookingDtos.PositionResponse;
import logistica.juncan.bookings.BookingDtos.TrackingResponse;
import logistica.juncan.organizations.CurrentUserService;
import logistica.juncan.settings.Setting;
import logistica.juncan.settings.SettingsService;
import logistica.juncan.shared.BusinessRuleException;
import logistica.juncan.shared.GeoPoint;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Seguimiento GPS acotado a la operación (E11-1, E11-2). Una sesión por reserva: empieza cuando
 * el conductor da su consentimiento (al recoger o después) y termina en la entrega o cuando él la
 * detiene. Las posiciones solo se guardan dentro de una sesión activa y solo las ven las dos
 * partes de esa reserva mientras dura.
 */
@Service
@Transactional(readOnly = true)
public class TrackingService {

    /** Margen para posiciones con la hora del móvil algo adelantada. */
    private static final Duration CLOCK_SKEW = Duration.ofMinutes(5);

    private final BookingService bookings;
    private final TrackingSessionRepository sessions;
    private final BookingRepository bookingRepository;
    private final CurrentUserService currentUser;
    private final JdbcTemplate jdbc;
    private final SettingsService settings;
    private final Clock clock = Clock.systemUTC();

    public TrackingService(BookingService bookings, TrackingSessionRepository sessions,
            BookingRepository bookingRepository, CurrentUserService currentUser, JdbcTemplate jdbc,
            SettingsService settings) {
        this.bookings = bookings;
        this.sessions = sessions;
        this.bookingRepository = bookingRepository;
        this.currentUser = currentUser;
        this.jdbc = jdbc;
        this.settings = settings;
    }

    /** El conductor activa el seguimiento de una reserva con la mercancía a bordo. */
    @Transactional
    public TrackingResponse start(UUID orgId, UUID bookingId, boolean consent) {
        Booking booking = bookings.requireCarrierForUpdate(orgId, bookingId);
        if (!consent) {
            throw new BusinessRuleException("Hace falta el consentimiento del conductor para compartir su ubicación");
        }
        if (!booking.getStatus().isOnBoard()) {
            throw new BusinessRuleException("El seguimiento solo se activa entre la recogida y la entrega");
        }
        startFor(booking);
        return status(orgId, bookingId);
    }

    /** Abre la sesión si no hay una activa (la llama también el registro de la recogida). */
    void startFor(Booking booking) {
        if (sessions.findByBookingIdAndEndedAtIsNull(booking.getId()).isEmpty()) {
            sessions.save(new TrackingSession(booking.getTripId(), booking.getId(), currentUser.currentUserId(),
                    now(), retention()));
        }
    }

    /** El conductor detiene el seguimiento (retira su consentimiento). */
    @Transactional
    public TrackingResponse stop(UUID orgId, UUID bookingId) {
        Booking booking = bookings.requireCarrierForUpdate(orgId, bookingId);
        endFor(booking);
        return status(orgId, bookingId);
    }

    /** Cierra las sesiones activas de la reserva (al entregar o al detenerlo el conductor). */
    void endFor(Booking booking) {
        OffsetDateTime now = now();
        Duration retention = retention();
        sessions.findByBookingIdAndEndedAtIsNull(booking.getId()).forEach(s -> s.end(now, retention));
    }

    /** Estado del seguimiento para cualquiera de las dos partes; la posición, solo con la sesión activa. */
    public TrackingResponse status(UUID orgId, UUID bookingId) {
        bookings.requireParty(orgId, bookingId);
        return sessions.findFirstByBookingIdOrderByStartedAtDesc(bookingId)
                .map(s -> new TrackingResponse(s.isActive() ? "active" : "ended", s.getStartedAt(), s.getEndedAt(),
                        s.isActive() ? lastPosition(s.getId()) : null))
                .orElse(new TrackingResponse("none", null, null, null));
    }

    /** Sesiones activas del usuario en reservas de la empresa: la app envía posiciones mientras haya alguna. */
    public List<DriverSessionResponse> activeSessionsOfCurrentUser(UUID orgId) {
        return activeSessions(orgId).stream()
                .map(s -> new DriverSessionResponse(s.getId(), s.getBookingId(), s.getTripId(), s.getStartedAt()))
                .toList();
    }

    /**
     * Guarda un lote de posiciones en todas las sesiones activas del usuario en la empresa (un
     * camión con dos reservas a bordo comparte la misma posición con los dos cargadores). Se
     * ignoran las anteriores al inicio de cada sesión, las futuras y las repetidas.
     */
    @Transactional
    public PingsResult addPings(UUID orgId, List<PingRequest> pings) {
        List<TrackingSession> active = activeSessions(orgId);
        if (active.isEmpty()) {
            throw new BusinessRuleException("No tienes ningún seguimiento activo");
        }
        Instant latest = clock.instant().plus(CLOCK_SKEW);
        int accepted = 0;
        for (TrackingSession session : active) {
            Instant from = session.getStartedAt().toInstant();
            for (PingRequest ping : pings) {
                if (ping.recordedAt().isBefore(from) || ping.recordedAt().isAfter(latest)) continue;
                accepted += jdbc.update("""
                        insert into location_pings (session_id, recorded_at, position, speed_kmh, accuracy_m)
                        values (?, ?, ST_SetSRID(ST_MakePoint(?, ?), 4326)::geography, ?, ?)
                        on conflict do nothing
                        """, session.getId(), Timestamp.from(ping.recordedAt()), ping.location().lon(),
                        ping.location().lat(), ping.speedKmh(), ping.accuracyM());
            }
        }
        return new PingsResult(active.size(), accepted);
    }

    private List<TrackingSession> activeSessions(UUID orgId) {
        List<TrackingSession> mine = sessions.findByDriverIdAndEndedAtIsNull(currentUser.currentUserId());
        if (mine.isEmpty()) return mine;
        List<UUID> ofOrg = bookingRepository.findAllById(mine.stream().map(TrackingSession::getBookingId).toList())
                .stream().filter(b -> b.getCarrierOrgId().equals(orgId)).map(Booking::getId).toList();
        return mine.stream().filter(s -> ofOrg.contains(s.getBookingId())).toList();
    }

    private PositionResponse lastPosition(UUID sessionId) {
        return jdbc.query("""
                select recorded_at, ST_Y(position::geometry) as lat, ST_X(position::geometry) as lon,
                       speed_kmh, accuracy_m
                from location_pings where session_id = ? order by recorded_at desc limit 1
                """, rs -> rs.next()
                ? new PositionResponse(new GeoPoint(rs.getDouble("lat"), rs.getDouble("lon")),
                        rs.getObject("recorded_at", OffsetDateTime.class), rs.getBigDecimal("speed_kmh"),
                        rs.getBigDecimal("accuracy_m"))
                : null, sessionId);
    }

    /**
     * Borra las posiciones de las sesiones cerradas cuyo plazo de conservación ha pasado a fecha
     * de {@code now}: el que se fijó al cerrarlas ({@code purge_after}) o, si el operador lo ha
     * acortado después, el actual contado desde el cierre. Las sesiones (consentimiento, inicio y
     * fin) se quedan como registro, marcadas con {@code purged_at}. La prueba de entrega no se
     * toca: guarda su propia ubicación en {@code delivery_proofs}. Devuelve cuántas sesiones purgó.
     */
    @Transactional
    public int purgeExpired(OffsetDateTime now) {
        // Una sola sentencia: con varias instancias, la que llega segunda salta las filas bloqueadas
        return jdbc.update("""
                with due as (
                  select id from tracking_sessions
                  where purged_at is null and ended_at is not null and (purge_after <= ? or ended_at <= ?)
                  for update skip locked
                ), pings as (
                  delete from location_pings where session_id in (select id from due)
                )
                update tracking_sessions set purged_at = ? where id in (select id from due)
                """, now, now.minus(retention()), now);
    }

    private Duration retention() {
        return Duration.ofDays(settings.integer(Setting.TRACKING_RETENTION_DAYS));
    }

    private OffsetDateTime now() {
        return OffsetDateTime.now(clock).withOffsetSameInstant(ZoneOffset.UTC);
    }

}
