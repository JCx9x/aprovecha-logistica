package logistica.juncan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import logistica.juncan.bookings.CancellationPolicy;
import org.junit.jupiter.api.Test;

/** Política de cancelación (E9-4) sin Spring: plazo gratuito, penalización y quién cancela. */
class CancellationPolicyTest {

    static final OffsetDateTime PICKUP = OffsetDateTime.parse("2026-12-10T08:00:00Z");
    final CancellationPolicy policy = new CancellationPolicy(24, new BigDecimal("20"));

    @Test
    void elCargadorCancelaGratisHastaVeinticuatroHorasAntes() {
        assertThat(policy.freeUntil(PICKUP)).isEqualTo(OffsetDateTime.parse("2026-12-09T08:00:00Z"));
        assertThat(policy.feeCents(19000, PICKUP, false, PICKUP.minusHours(25))).isZero();
        assertThat(policy.feeCents(19000, PICKUP, false, PICKUP.minusHours(24))).isEqualTo(3800);
        assertThat(policy.feeCents(19001, PICKUP, false, PICKUP.minusHours(2))).isEqualTo(3800); // redondeo
    }

    @Test
    void elTransportistaNuncaPagaPenalizacion() {
        assertThat(policy.feeCents(19000, PICKUP, true, PICKUP.minusHours(1))).isZero();
    }

    @Test
    void laPenalizacionTieneQueSerUnPorcentajeValido() {
        assertThatThrownBy(() -> new CancellationPolicy(24, new BigDecimal("120")))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
