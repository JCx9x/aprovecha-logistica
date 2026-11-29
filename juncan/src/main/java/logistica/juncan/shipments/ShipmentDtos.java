package logistica.juncan.shipments;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import logistica.juncan.shared.GeoPoint;

public final class ShipmentDtos {

    private ShipmentDtos() {
    }

    public record CreateShipmentRequest(
            @NotNull @Valid PlaceRequest pickup,
            @NotNull @Valid PlaceRequest dropoff,
            @NotNull @Size(min = 1, max = 50) List<@NotNull @Valid ItemRequest> items,
            @Positive Integer targetPriceCents,
            @Size(max = 2000) String notes) {
    }

    /** Lugar y ventana horaria {@code [from, to)}. */
    public record PlaceRequest(
            @NotNull @Valid GeoPoint location,
            @NotBlank String address,
            @NotNull OffsetDateTime from,
            @NotNull OffsetDateTime to) {
    }

    public record ItemRequest(
            PalletType pallet,
            @NotNull @Positive @Max(99) Integer quantity,
            @Positive @Max(13600) Integer lengthMm,
            @Positive @Max(2450) Integer widthMm,
            @NotNull @Positive @Max(3000) Integer heightMm,
            @NotNull @Positive Integer weightKg,
            Boolean stackable,
            Boolean fragile) {
    }

    public record PlaceResponse(GeoPoint location, String address, OffsetDateTime from, OffsetDateTime to) {
    }

    public record ShipmentSummaryResponse(
            UUID id,
            ShipmentStatus status,
            String pickupAddress,
            OffsetDateTime pickupFrom,
            String dropoffAddress,
            OffsetDateTime dropoffTo,
            int totalPositions,
            int totalWeightKg,
            BigDecimal totalVolumeM3,
            Integer targetPriceCents) {

        static ShipmentSummaryResponse from(Shipment s) {
            return new ShipmentSummaryResponse(s.getId(), s.getStatus(), s.getPickupAddress(), s.getPickupFrom(),
                    s.getDropoffAddress(), s.getDropoffTo(), s.getTotalPositions(), s.getTotalWeightKg(),
                    s.getTotalVolumeM3(), s.getTargetPriceCents());
        }
    }

    public record ShipmentResponse(
            UUID id,
            UUID orgId,
            UUID createdBy,
            ShipmentStatus status,
            GoodsCategory category,
            PlaceResponse pickup,
            PlaceResponse dropoff,
            int totalPositions,
            int totalWeightKg,
            BigDecimal totalVolumeM3,
            Integer targetPriceCents,
            String notes,
            OffsetDateTime createdAt,
            List<ItemResponse> items,
            List<String> warnings) {

        static ShipmentResponse from(Shipment s) {
            return new ShipmentResponse(s.getId(), s.getOrgId(), s.getCreatedBy(), s.getStatus(), s.getCategory(),
                    new PlaceResponse(GeoPoint.from(s.getPickupLocation()), s.getPickupAddress(), s.getPickupFrom(),
                            s.getPickupTo()),
                    new PlaceResponse(GeoPoint.from(s.getDropoffLocation()), s.getDropoffAddress(),
                            s.getDropoffFrom(), s.getDropoffTo()),
                    s.getTotalPositions(), s.getTotalWeightKg(), s.getTotalVolumeM3(), s.getTargetPriceCents(),
                    s.getNotes(), s.getCreatedAt(), s.getItems().stream().map(ItemResponse::from).toList(),
                    ShipmentTotals.warnings(s.getTotalPositions(), s.getTotalWeightKg(), s.getTotalVolumeM3()));
        }
    }

    public record ItemResponse(
            UUID id,
            PalletType pallet,
            int quantity,
            int lengthMm,
            int widthMm,
            int heightMm,
            int weightKg,
            boolean stackable,
            boolean fragile) {

        static ItemResponse from(ShipmentItem i) {
            return new ItemResponse(i.getId(), i.getPallet(), i.getQuantity(), i.getLengthMm(), i.getWidthMm(),
                    i.getHeightMm(), i.getWeightKg(), i.isStackable(), i.isFragile());
        }
    }
}
