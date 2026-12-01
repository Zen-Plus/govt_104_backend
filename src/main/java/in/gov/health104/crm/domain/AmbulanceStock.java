package in.gov.health104.crm.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;

/** Quantity of one product currently carried by one ambulance. */
@Entity
@Table(name = "ambulance_stock")
@Getter @Setter
public class AmbulanceStock {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long ambulanceId;
    private Long productId;
    private int quantity;
    private LocalDateTime updatedAt = LocalDateTime.now();
}
