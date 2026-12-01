package in.gov.health104.crm.repository;

import in.gov.health104.crm.domain.InventoryTxn;
import in.gov.health104.crm.domain.InventoryTxnType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InventoryTxnRepository extends JpaRepository<InventoryTxn, Long> {
    @Query("""
        SELECT t FROM InventoryTxn t
         WHERE (:productId IS NULL OR t.productId = :productId)
           AND (:ambulanceId IS NULL OR t.ambulanceId = :ambulanceId)
           AND (:type IS NULL OR t.txnType = :type)
           AND (:facilityId IS NULL OR t.productId IN
                 (SELECT p.id FROM InventoryProduct p WHERE p.facilityId = :facilityId))
         ORDER BY t.createdAt DESC, t.id DESC
        """)
    Page<InventoryTxn> search(@Param("facilityId") Long facilityId,
                              @Param("productId") Long productId,
                              @Param("ambulanceId") Long ambulanceId,
                              @Param("type") InventoryTxnType type,
                              Pageable pageable);
}
