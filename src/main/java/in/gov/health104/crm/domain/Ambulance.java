package in.gov.health104.crm.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;

/** An ambulance based at a health care center (facility). */
@Entity
@Table(name = "ambulance")
@Getter @Setter
public class Ambulance {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String vehicleNo;
    private String ambulanceType;
    private Long facilityId;
    private String driverName;
    private String driverPhone;
    @Enumerated(EnumType.STRING)
    private AmbulanceStatus status = AmbulanceStatus.ACTIVE;
    private String remarks;
    private LocalDateTime createdAt = LocalDateTime.now();
    private LocalDateTime updatedAt = LocalDateTime.now();
}
