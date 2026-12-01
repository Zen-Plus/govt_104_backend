package in.gov.health104.crm.web.dto;

import jakarta.validation.constraints.*;
import java.time.LocalDateTime;

/** Requests and views for the inventory module (ambulances, products, stock movements). */
public final class InventoryDtos {
    private InventoryDtos() {}

    // ---------- requests ----------
    public record AmbulanceRequest(
            @NotBlank @Size(max = 20) @Pattern(regexp = "[A-Za-z0-9 -]+", message = "Letters, digits, space or hyphen only") String vehicleNo,
            @NotBlank @Pattern(regexp = "BLS|ALS|PTV|NEONATAL", message = "Unknown ambulance type") String ambulanceType,
            @NotNull Long facilityId,
            @Size(max = 120) String driverName,
            @Pattern(regexp = "^$|[6-9]\\d{9}", message = "Must be a 10-digit mobile number") String driverPhone,
            @NotBlank @Pattern(regexp = "ACTIVE|MAINTENANCE|INACTIVE", message = "Unknown status") String status,
            @Size(max = 300) String remarks) {}

    public record ProductRequest(
            @NotBlank @Size(max = 30) @Pattern(regexp = "[A-Za-z0-9_-]+", message = "Letters, digits, _ or - only") String code,
            @NotBlank @Size(max = 150) String name,
            @NotBlank @Pattern(regexp = "MEDICINE|CONSUMABLE|EQUIPMENT|OXYGEN|OTHER", message = "Unknown category") String category,
            @NotBlank @Size(max = 20) String unit,
            @NotNull Long facilityId,
            @Min(0) @Max(1_000_000) int reorderLevel,
            /** Only used when creating: opening stock, recorded as a STOCK_IN entry. */
            @Min(0) @Max(1_000_000) Integer openingQuantity,
            boolean active) {}

    /** Store-level movement: STOCK_IN or WRITE_OFF. */
    public record StockRequest(
            @NotBlank @Pattern(regexp = "STOCK_IN|WRITE_OFF", message = "Type must be STOCK_IN or WRITE_OFF") String type,
            @Min(1) @Max(1_000_000) int quantity,
            @Size(max = 300) String remarks) {}

    /** Ambulance movement: ASSIGN, RETURN or CONSUME. */
    public record MovementRequest(
            @NotBlank @Pattern(regexp = "ASSIGN|RETURN|CONSUME", message = "Type must be ASSIGN, RETURN or CONSUME") String type,
            @NotNull Long ambulanceId,
            @NotNull Long productId,
            @Min(1) @Max(1_000_000) int quantity,
            @Size(max = 300) String remarks) {}

    // ---------- views ----------
    public record AmbulanceView(Long id, String vehicleNo, String ambulanceType, Long facilityId, String facilityName,
                                String driverName, String driverPhone, String status, String remarks,
                                long itemCount, long totalUnits, LocalDateTime updatedAt) {}

    public record ProductView(Long id, String code, String name, String category, String unit,
                              Long facilityId, String facilityName, int masterQuantity, long assignedQuantity,
                              int reorderLevel, boolean lowStock, boolean active, LocalDateTime updatedAt) {}

    public record StockLineView(Long productId, String code, String name, String category, String unit,
                                int quantity, int masterQuantity, LocalDateTime updatedAt) {}

    public record HolderView(Long ambulanceId, String vehicleNo, String status, int quantity) {}

    public record TxnView(Long id, String txnType, Long productId, String productCode, String productName, String unit,
                          Long ambulanceId, String vehicleNo, int quantity, int masterAfter, Integer ambulanceAfter,
                          String remarks, String createdBy, LocalDateTime createdAt) {}

    public record MovementResult(int masterQuantity, Integer ambulanceQuantity, TxnView txn) {}

    public record Summary(long products, long lowStock, long masterUnits, long assignedUnits,
                          long ambulances, long activeAmbulances) {}
}
