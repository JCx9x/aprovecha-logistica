package logistica.juncan.fleet;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;
import java.util.UUID;

public final class VehicleDtos {

    private VehicleDtos() {
    }

    public record CreateVehicleRequest(
            @NotBlank String plate,
            @NotNull @Positive Integer payloadKg,
            @NotNull @DecimalMin("0.01") @Digits(integer = 4, fraction = 2) BigDecimal volumeM3,
            @Positive Integer innerLengthMm,
            @Positive Integer innerWidthMm,
            @Positive Integer innerHeightMm,
            @Positive Integer palletPositions) {
    }

    public record VehicleResponse(
            UUID id,
            UUID orgId,
            String plate,
            VehicleType type,
            int innerLengthMm,
            int innerWidthMm,
            int innerHeightMm,
            int payloadKg,
            int palletPositions,
            BigDecimal volumeM3,
            boolean active) {

        static VehicleResponse from(Vehicle v) {
            return new VehicleResponse(v.getId(), v.getOrgId(), v.getPlate(), v.getType(), v.getInnerLengthMm(),
                    v.getInnerWidthMm(), v.getInnerHeightMm(), v.getPayloadKg(), v.getPalletPositions(),
                    v.getVolumeM3(), v.isActive());
        }
    }
}
