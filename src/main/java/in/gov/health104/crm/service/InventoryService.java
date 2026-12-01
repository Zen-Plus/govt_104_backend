package in.gov.health104.crm.service;

import in.gov.health104.crm.config.ApiException;
import in.gov.health104.crm.domain.*;
import in.gov.health104.crm.repository.*;
import in.gov.health104.crm.security.CurrentUser;
import in.gov.health104.crm.web.dto.InventoryDtos.*;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Inventory rules:
 *  - Products and ambulances belong to a health care center (facility).
 *  - A product can only be assigned to an ambulance of the same center.
 *  - Assigning reduces the product's master quantity by the same amount; returning adds it back.
 *  - Quantities never go negative (checked here and by DB CHECK constraints).
 *  - The product row is locked for every movement, so concurrent issues cannot oversell.
 *  - Every movement writes an inventory_txn row and an audit event.
 */
@Service
public class InventoryService {

    private final InventoryProductRepository products;
    private final AmbulanceRepository ambulances;
    private final AmbulanceStockRepository stock;
    private final InventoryTxnRepository txns;
    private final FacilityRepository facilities;
    private final AuditService audit;

    public InventoryService(InventoryProductRepository products, AmbulanceRepository ambulances,
                            AmbulanceStockRepository stock, InventoryTxnRepository txns,
                            FacilityRepository facilities, AuditService audit) {
        this.products = products; this.ambulances = ambulances; this.stock = stock;
        this.txns = txns; this.facilities = facilities; this.audit = audit;
    }

    // ================= Ambulances =================

    @Transactional(readOnly = true)
    public List<AmbulanceView> listAmbulances(Long facilityId) {
        List<Ambulance> list = ambulances.search(facilityId);
        Map<Long, long[]> totals = new HashMap<>();
        if (!list.isEmpty()) {
            for (Object[] r : stock.ambulanceTotals(list.stream().map(Ambulance::getId).toList())) {
                totals.put((Long) r[0], new long[]{((Number) r[1]).longValue(), ((Number) r[2]).longValue()});
            }
        }
        Map<Long, String> names = facilityNames(list.stream().map(Ambulance::getFacilityId).toList());
        return list.stream().map(a -> toView(a, names, totals.getOrDefault(a.getId(), new long[]{0, 0}))).toList();
    }

    @Transactional(readOnly = true)
    public AmbulanceView getAmbulance(Long id) {
        return listAmbulances(ambulance(id).getFacilityId()).stream()
                .filter(a -> a.id().equals(id)).findFirst().orElseThrow(() -> ApiException.notFound("Ambulance"));
    }

    @Transactional
    public AmbulanceView saveAmbulance(Long id, AmbulanceRequest r) {
        String vehicleNo = r.vehicleNo().replaceAll("[\\s-]", "").toUpperCase();  // "cg04 ab-1234" -> "CG04AB1234"
        requireFacility(r.facilityId());
        Ambulance a;
        if (id == null) {
            if (ambulances.existsByVehicleNoIgnoreCase(vehicleNo)) throw ApiException.bad("Vehicle " + vehicleNo + " already exists");
            a = new Ambulance();
        } else {
            a = ambulance(id);
            if (ambulances.existsByVehicleNoIgnoreCaseAndIdNot(vehicleNo, id)) throw ApiException.bad("Vehicle " + vehicleNo + " already exists");
            boolean hasStock = !stock.findByAmbulanceIdAndQuantityGreaterThan(id, 0).isEmpty();
            if (hasStock && !a.getFacilityId().equals(r.facilityId()))
                throw ApiException.bad("Return all stock to the store before moving this ambulance to another center");
            if (hasStock && "INACTIVE".equals(r.status()))
                throw ApiException.bad("Return all stock to the store before marking this ambulance inactive");
        }
        a.setVehicleNo(vehicleNo);
        a.setAmbulanceType(r.ambulanceType());
        a.setFacilityId(r.facilityId());
        a.setDriverName(blank(r.driverName()));
        a.setDriverPhone(blank(r.driverPhone()));
        a.setStatus(AmbulanceStatus.valueOf(r.status()));
        a.setRemarks(blank(r.remarks()));
        a.setUpdatedAt(LocalDateTime.now());
        ambulances.save(a);
        audit.record(id == null ? "AMBULANCE_CREATE" : "AMBULANCE_UPDATE", "Ambulance", a.getId(),
                Map.of("vehicleNo", vehicleNo, "status", r.status()));
        return getAmbulance(a.getId());
    }

    @Transactional(readOnly = true)
    public List<StockLineView> ambulanceStock(Long ambulanceId) {
        ambulance(ambulanceId);
        List<AmbulanceStock> lines = stock.findByAmbulanceIdAndQuantityGreaterThan(ambulanceId, 0);
        Map<Long, InventoryProduct> byId = products.findAllById(lines.stream().map(AmbulanceStock::getProductId).toList())
                .stream().collect(Collectors.toMap(InventoryProduct::getId, Function.identity()));
        return lines.stream().map(s -> {
            InventoryProduct p = byId.get(s.getProductId());
            return new StockLineView(p.getId(), p.getCode(), p.getName(), p.getCategory(), p.getUnit(),
                    s.getQuantity(), p.getMasterQuantity(), s.getUpdatedAt());
        }).sorted(Comparator.comparing(StockLineView::name)).toList();
    }

    // ================= Products =================

    @Transactional(readOnly = true)
    public List<ProductView> listProducts(Long facilityId, String q, boolean lowStockOnly) {
        String term = blank(q);
        List<InventoryProduct> list = products.search(facilityId, term, term == null ? null : "%" + term + "%");
        Map<Long, Long> assigned = new HashMap<>();
        if (!list.isEmpty()) {
            for (Object[] r : stock.assignedTotals(list.stream().map(InventoryProduct::getId).toList())) {
                assigned.put((Long) r[0], ((Number) r[1]).longValue());
            }
        }
        Map<Long, String> names = facilityNames(list.stream().map(InventoryProduct::getFacilityId).toList());
        return list.stream().map(p -> toView(p, names, assigned.getOrDefault(p.getId(), 0L)))
                .filter(v -> !lowStockOnly || v.lowStock()).toList();
    }

    @Transactional(readOnly = true)
    public ProductView getProduct(Long id) {
        InventoryProduct p = product(id);
        long assigned = stock.findByProductIdAndQuantityGreaterThan(id, 0).stream().mapToLong(AmbulanceStock::getQuantity).sum();
        return toView(p, facilityNames(List.of(p.getFacilityId())), assigned);
    }

    /** Ambulances currently holding this product. */
    @Transactional(readOnly = true)
    public List<HolderView> productHolders(Long productId) {
        product(productId);
        List<AmbulanceStock> lines = stock.findByProductIdAndQuantityGreaterThan(productId, 0);
        Map<Long, Ambulance> byId = ambulances.findAllById(lines.stream().map(AmbulanceStock::getAmbulanceId).toList())
                .stream().collect(Collectors.toMap(Ambulance::getId, Function.identity()));
        return lines.stream().map(s -> {
            Ambulance a = byId.get(s.getAmbulanceId());
            return new HolderView(a.getId(), a.getVehicleNo(), a.getStatus().name(), s.getQuantity());
        }).sorted(Comparator.comparing(HolderView::vehicleNo)).toList();
    }

    @Transactional
    public ProductView saveProduct(Long id, ProductRequest r) {
        String code = r.code().trim().toUpperCase();
        requireFacility(r.facilityId());
        InventoryProduct p;
        if (id == null) {
            if (products.existsByFacilityIdAndCodeIgnoreCase(r.facilityId(), code))
                throw ApiException.bad("Product code " + code + " already exists at this center");
            p = new InventoryProduct();
        } else {
            p = products.lockById(id).orElseThrow(() -> ApiException.notFound("Product"));
            if (products.existsByFacilityIdAndCodeIgnoreCaseAndIdNot(r.facilityId(), code, id))
                throw ApiException.bad("Product code " + code + " already exists at this center");
            boolean assigned = !stock.findByProductIdAndQuantityGreaterThan(id, 0).isEmpty();
            if (assigned && !p.getFacilityId().equals(r.facilityId()))
                throw ApiException.bad("Return this product from all ambulances before moving it to another center");
            if (!p.getFacilityId().equals(r.facilityId()) && p.getMasterQuantity() > 0)
                throw ApiException.bad("Write off or move the store stock before changing this product's center");
            if (assigned && !r.active())
                throw ApiException.bad("Return this product from all ambulances before deactivating it");
        }
        p.setCode(code);
        p.setName(r.name().trim());
        p.setCategory(r.category());
        p.setUnit(r.unit().trim());
        p.setFacilityId(r.facilityId());
        p.setReorderLevel(r.reorderLevel());
        p.setActive(r.active());
        p.setUpdatedAt(LocalDateTime.now());
        products.save(p);
        audit.record(id == null ? "PRODUCT_CREATE" : "PRODUCT_UPDATE", "InventoryProduct", p.getId(),
                Map.of("code", code, "name", p.getName()));
        if (id == null && r.openingQuantity() != null && r.openingQuantity() > 0) {
            storeMovement(p.getId(), new StockRequest("STOCK_IN", r.openingQuantity(), "Opening stock"));
        }
        return getProduct(p.getId());
    }

    // ================= Movements =================

    /** STOCK_IN / WRITE_OFF at the center store. */
    @Transactional
    public MovementResult storeMovement(Long productId, StockRequest r) {
        InventoryProduct p = products.lockById(productId).orElseThrow(() -> ApiException.notFound("Product"));
        InventoryTxnType type = InventoryTxnType.valueOf(r.type());
        if (type == InventoryTxnType.STOCK_IN) {
            if (!p.isActive()) throw ApiException.bad("Product is inactive");
            p.setMasterQuantity(Math.addExact(p.getMasterQuantity(), r.quantity()));
        } else {
            if (r.quantity() > p.getMasterQuantity())
                throw ApiException.bad("Only " + p.getMasterQuantity() + " " + p.getUnit() + " available in the store");
            if (blank(r.remarks()) == null) throw ApiException.bad("Give a reason for the write-off");
            p.setMasterQuantity(p.getMasterQuantity() - r.quantity());
        }
        p.setUpdatedAt(LocalDateTime.now());
        products.save(p);
        InventoryTxn t = ledger(p, null, type, r.quantity(), null, r.remarks());
        return new MovementResult(p.getMasterQuantity(), null, toView(t, p, null));
    }

    /** ASSIGN / RETURN / CONSUME between the store and an ambulance. */
    @Transactional
    public MovementResult ambulanceMovement(MovementRequest r) {
        InventoryProduct p = products.lockById(r.productId()).orElseThrow(() -> ApiException.notFound("Product"));
        Ambulance a = ambulance(r.ambulanceId());
        if (!p.getFacilityId().equals(a.getFacilityId()))
            throw ApiException.bad("Ambulance " + a.getVehicleNo() + " belongs to a different health care center");
        InventoryTxnType type = InventoryTxnType.valueOf(r.type());

        AmbulanceStock s = stock.findByAmbulanceIdAndProductId(a.getId(), p.getId()).orElseGet(() -> {
            AmbulanceStock n = new AmbulanceStock();
            n.setAmbulanceId(a.getId());
            n.setProductId(p.getId());
            return n;
        });

        switch (type) {
            case ASSIGN -> {
                if (!p.isActive()) throw ApiException.bad("Product is inactive");
                if (a.getStatus() != AmbulanceStatus.ACTIVE)
                    throw ApiException.bad("Ambulance " + a.getVehicleNo() + " is " + a.getStatus().name().toLowerCase() + "; only active ambulances can be assigned stock");
                if (r.quantity() > p.getMasterQuantity())
                    throw ApiException.bad("Only " + p.getMasterQuantity() + " " + p.getUnit() + " available in the store");
                p.setMasterQuantity(p.getMasterQuantity() - r.quantity());
                s.setQuantity(Math.addExact(s.getQuantity(), r.quantity()));
            }
            case RETURN, CONSUME -> {
                if (r.quantity() > s.getQuantity())
                    throw ApiException.bad("Ambulance " + a.getVehicleNo() + " holds only " + s.getQuantity() + " " + p.getUnit());
                s.setQuantity(s.getQuantity() - r.quantity());
                if (type == InventoryTxnType.RETURN) p.setMasterQuantity(Math.addExact(p.getMasterQuantity(), r.quantity()));
            }
            default -> throw ApiException.bad("Unsupported movement");
        }
        LocalDateTime now = LocalDateTime.now();
        s.setUpdatedAt(now);
        p.setUpdatedAt(now);
        stock.save(s);
        products.save(p);
        InventoryTxn t = ledger(p, a, type, r.quantity(), s.getQuantity(), r.remarks());
        return new MovementResult(p.getMasterQuantity(), s.getQuantity(), toView(t, p, a));
    }

    @Transactional(readOnly = true)
    public Page<TxnView> transactions(Long facilityId, Long productId, Long ambulanceId, String type, int page) {
        InventoryTxnType t = null;
        if (type != null && !type.isBlank()) {
            try { t = InventoryTxnType.valueOf(type); } catch (IllegalArgumentException e) { throw ApiException.bad("Unknown movement type"); }
        }
        Page<InventoryTxn> result = txns.search(facilityId, productId, ambulanceId, t, PageRequest.of(Math.max(page, 0), 50));
        Map<Long, InventoryProduct> ps = products.findAllById(result.stream().map(InventoryTxn::getProductId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(InventoryProduct::getId, Function.identity()));
        Map<Long, Ambulance> as = ambulances.findAllById(result.stream().map(InventoryTxn::getAmbulanceId).filter(Objects::nonNull).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(Ambulance::getId, Function.identity()));
        return result.map(x -> toView(x, ps.get(x.getProductId()), x.getAmbulanceId() == null ? null : as.get(x.getAmbulanceId())));
    }

    @Transactional(readOnly = true)
    public Summary summary(Long facilityId) {
        List<ProductView> ps = listProducts(facilityId, null, false);
        List<Ambulance> as = ambulances.search(facilityId);
        return new Summary(
                ps.stream().filter(ProductView::active).count(),
                ps.stream().filter(ProductView::lowStock).count(),
                ps.stream().mapToLong(ProductView::masterQuantity).sum(),
                ps.stream().mapToLong(ProductView::assignedQuantity).sum(),
                as.size(),
                as.stream().filter(a -> a.getStatus() == AmbulanceStatus.ACTIVE).count());
    }

    // ================= helpers =================

    private InventoryTxn ledger(InventoryProduct p, Ambulance a, InventoryTxnType type, int qty, Integer ambAfter, String remarks) {
        InventoryTxn t = new InventoryTxn();
        t.setProductId(p.getId());
        t.setAmbulanceId(a == null ? null : a.getId());
        t.setTxnType(type);
        t.setQuantity(qty);
        t.setMasterAfter(p.getMasterQuantity());
        t.setAmbulanceAfter(ambAfter);
        t.setRemarks(blank(remarks));
        t.setCreatedBy(CurrentUser.username());
        txns.save(t);
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("product", p.getCode());
        d.put("quantity", qty);
        d.put("masterAfter", p.getMasterQuantity());
        if (a != null) { d.put("ambulance", a.getVehicleNo()); d.put("ambulanceAfter", ambAfter); }
        audit.record("INVENTORY_" + type.name(), "InventoryProduct", p.getId(), d);
        return t;
    }

    private Ambulance ambulance(Long id) { return ambulances.findById(id).orElseThrow(() -> ApiException.notFound("Ambulance")); }
    private InventoryProduct product(Long id) { return products.findById(id).orElseThrow(() -> ApiException.notFound("Product")); }

    private void requireFacility(Long id) {
        facilities.findById(id).filter(Facility::isActive).orElseThrow(() -> ApiException.bad("Select a valid health care center"));
    }

    private Map<Long, String> facilityNames(Collection<Long> ids) {
        return facilities.findAllById(new HashSet<>(ids)).stream().collect(Collectors.toMap(Facility::getId, Facility::getName));
    }

    private static AmbulanceView toView(Ambulance a, Map<Long, String> names, long[] totals) {
        return new AmbulanceView(a.getId(), a.getVehicleNo(), a.getAmbulanceType(), a.getFacilityId(), names.get(a.getFacilityId()),
                a.getDriverName(), a.getDriverPhone(), a.getStatus().name(), a.getRemarks(), totals[0], totals[1], a.getUpdatedAt());
    }

    private static ProductView toView(InventoryProduct p, Map<Long, String> names, long assigned) {
        return new ProductView(p.getId(), p.getCode(), p.getName(), p.getCategory(), p.getUnit(), p.getFacilityId(),
                names.get(p.getFacilityId()), p.getMasterQuantity(), assigned, p.getReorderLevel(),
                p.isActive() && p.getMasterQuantity() <= p.getReorderLevel(), p.isActive(), p.getUpdatedAt());
    }

    private static TxnView toView(InventoryTxn t, InventoryProduct p, Ambulance a) {
        return new TxnView(t.getId(), t.getTxnType().name(), t.getProductId(), p == null ? null : p.getCode(),
                p == null ? null : p.getName(), p == null ? null : p.getUnit(), t.getAmbulanceId(),
                a == null ? null : a.getVehicleNo(), t.getQuantity(), t.getMasterAfter(), t.getAmbulanceAfter(),
                t.getRemarks(), t.getCreatedBy(), t.getCreatedAt());
    }

    private static String blank(String s) { return s == null || s.isBlank() ? null : s.trim(); }
}
