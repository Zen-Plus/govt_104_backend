package in.gov.health104.crm.repository;

import in.gov.health104.crm.domain.AmbulanceStock;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface AmbulanceStockRepository extends JpaRepository<AmbulanceStock, Long> {
    Optional<AmbulanceStock> findByAmbulanceIdAndProductId(Long ambulanceId, Long productId);
    List<AmbulanceStock> findByAmbulanceIdAndQuantityGreaterThan(Long ambulanceId, int quantity);
    List<AmbulanceStock> findByProductIdAndQuantityGreaterThan(Long productId, int quantity);

    /** [productId, totalAssigned] for the given products. */
    @Query("SELECT s.productId, SUM(s.quantity) FROM AmbulanceStock s WHERE s.productId IN :ids GROUP BY s.productId")
    List<Object[]> assignedTotals(Collection<Long> ids);

    /** [ambulanceId, distinct items, total units] for the given ambulances. */
    @Query("""
        SELECT s.ambulanceId, COUNT(s), SUM(s.quantity) FROM AmbulanceStock s
         WHERE s.ambulanceId IN :ids AND s.quantity > 0 GROUP BY s.ambulanceId
        """)
    List<Object[]> ambulanceTotals(Collection<Long> ids);
}
