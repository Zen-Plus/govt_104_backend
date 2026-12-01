package in.gov.health104.crm.repository;

import in.gov.health104.crm.domain.Ambulance;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;

public interface AmbulanceRepository extends JpaRepository<Ambulance, Long> {
    @Query("SELECT a FROM Ambulance a WHERE (:facilityId IS NULL OR a.facilityId = :facilityId) ORDER BY a.vehicleNo")
    List<Ambulance> search(@Param("facilityId") Long facilityId);

    boolean existsByVehicleNoIgnoreCase(String vehicleNo);
    boolean existsByVehicleNoIgnoreCaseAndIdNot(String vehicleNo, Long id);
}
