package in.gov.health104.crm.repository;

import in.gov.health104.crm.domain.InventoryProduct;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;

public interface InventoryProductRepository extends JpaRepository<InventoryProduct, Long> {
    @Query("""
        SELECT p FROM InventoryProduct p
         WHERE (:facilityId IS NULL OR p.facilityId = :facilityId)
           AND (:q IS NULL OR LOWER(p.name) LIKE LOWER(:pattern) OR LOWER(p.code) LIKE LOWER(:pattern))
         ORDER BY p.name
        """)
    List<InventoryProduct> search(@Param("facilityId") Long facilityId,
                                  @Param("q") String q,
                                  @Param("pattern") String pattern);

    /** Row lock so concurrent movements on the same product are serialised. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM InventoryProduct p WHERE p.id = :id")
    Optional<InventoryProduct> lockById(@Param("id") Long id);

    boolean existsByFacilityIdAndCodeIgnoreCase(Long facilityId, String code);
    boolean existsByFacilityIdAndCodeIgnoreCaseAndIdNot(Long facilityId, String code, Long id);
}
