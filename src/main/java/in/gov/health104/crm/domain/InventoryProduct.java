package in.gov.health104.crm.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;

/**
 * A stock item owned by a health care center. masterQuantity is what is left in the
 * center store; quantities issued to ambulances live in {@link AmbulanceStock}.
 * masterQuantity is only changed by InventoryService movements, never by a plain edit.
 */
@Entity
@Table(name = "inventory_product")
@Getter @Setter
public class InventoryProduct {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String code;
    private String name;
    private String category;
    private String unit;
    private Long facilityId;
    private int masterQuantity;
    private int reorderLevel;
    private boolean active = true;
    private LocalDateTime createdAt = LocalDateTime.now();
    private LocalDateTime updatedAt = LocalDateTime.now();
}
