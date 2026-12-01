package in.gov.health104.crm.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;

/** Append-only stock ledger entry, with balances after the movement. */
@Entity
@Table(name = "inventory_txn")
@Getter @Setter
public class InventoryTxn {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long productId;
    private Long ambulanceId;
    @Enumerated(EnumType.STRING)
    private InventoryTxnType txnType;
    private int quantity;
    private int masterAfter;
    private Integer ambulanceAfter;
    private String remarks;
    private String createdBy;
    private LocalDateTime createdAt = LocalDateTime.now();
}
