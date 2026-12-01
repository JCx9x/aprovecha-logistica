package logistica.juncan;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import logistica.juncan.pricing.PriceFormula;
import logistica.juncan.pricing.PriceFormula.Input;
import logistica.juncan.pricing.PriceFormula.Result;
import org.junit.jupiter.api.Test;

/** Fórmula del precio recomendado (E8-1) con los parámetros por defecto. */
class PriceFormulaTest {

    final PriceFormula formula = new PriceFormula(179, new BigDecimal("1.25"), 1500, new BigDecimal("10"), 5000, 70);

    @Test
    void sumaEspacioDesvioYManipulacionConMargen() {
        // 100 km en línea recta, 8 km de desvío, 5 de 33 posiciones y 2.500 de 24.000 kg
        Result r = formula.apply(new Input(100, 8, 5, 33, 2500, 24000, null));
        assertThat(r.carriedKm()).isEqualByComparingTo("125.0");
        assertThat(r.extraKm()).isEqualByComparingTo("10.0");
        assertThat(r.extraMin()).isEqualTo(9);
        assertThat(r.spaceShare()).isEqualByComparingTo("0.1515");
        assertThat(r.weightShare()).isEqualByComparingTo("0.1042");
        assertThat(r.lines()).extracting(PriceFormula.Line::cents).containsExactly(3390, 1790, 0, 3000, 818);
        assertThat(r.lines().getFirst().detail()).isEqualTo("15 % del tráiler (5 de 33 posiciones) durante 125 km");
        assertThat(r.recommendedCents()).isEqualTo(9000); // 89,98 € redondeado al euro
        assertThat(r.floorApplied()).isFalse();
    }

    @Test
    void elPesoMandaSiOcupaMasQueElEspacio() {
        Result r = formula.apply(new Input(100, 0, 2, 33, 12000, 24000, null));
        assertThat(r.lines().getFirst().detail()).contains("50 %").contains("12000 de 24000 kg");
    }

    @Test
    void nuncaPorDebajoDelSueloDelViajeNiDelMinimo() {
        assertThat(formula.apply(new Input(100, 8, 5, 33, 2500, 24000, 12000)).recommendedCents()).isEqualTo(12000);
        Result small = formula.apply(new Input(5, 0, 1, 33, 300, 24000, null));
        assertThat(small.floorApplied()).isTrue();
        assertThat(small.recommendedCents()).isEqualTo(5000);
    }
}
