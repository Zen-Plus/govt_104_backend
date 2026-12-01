package in.gov.health104.crm.web;

import in.gov.health104.crm.service.InventoryService;
import in.gov.health104.crm.web.dto.InventoryDtos.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Inventory management - Admin only.
 *  Ambulances:   GET/POST /api/inventory/ambulances, GET/PUT /ambulances/{id}, GET /ambulances/{id}/stock
 *  Products:     GET/POST /api/inventory/products,   GET/PUT /products/{id}, GET /products/{id}/holders
 *  Store stock:  POST /api/inventory/products/{id}/stock    {type: STOCK_IN|WRITE_OFF, quantity, remarks}
 *  Ambulance:    POST /api/inventory/movements              {type: ASSIGN|RETURN|CONSUME, ambulanceId, productId, quantity, remarks}
 *  Ledger:       GET  /api/inventory/transactions?facilityId&productId&ambulanceId&type&page
 *  KPIs:         GET  /api/inventory/summary?facilityId
 */
@RestController
@RequestMapping("/api/inventory")
@PreAuthorize("hasRole('ADMIN')")
public class InventoryController {

    private final InventoryService service;

    public InventoryController(InventoryService service) { this.service = service; }

    @GetMapping("/summary")
    public Summary summary(@RequestParam(required = false) Long facilityId) { return service.summary(facilityId); }

    // ---------- ambulances ----------
    @GetMapping("/ambulances")
    public List<AmbulanceView> ambulances(@RequestParam(required = false) Long facilityId) { return service.listAmbulances(facilityId); }

    @GetMapping("/ambulances/{id}")
    public AmbulanceView ambulance(@PathVariable Long id) { return service.getAmbulance(id); }

    @PostMapping("/ambulances")
    @ResponseStatus(HttpStatus.CREATED)
    public AmbulanceView createAmbulance(@Valid @RequestBody AmbulanceRequest r) { return service.saveAmbulance(null, r); }

    @PutMapping("/ambulances/{id}")
    public AmbulanceView updateAmbulance(@PathVariable Long id, @Valid @RequestBody AmbulanceRequest r) { return service.saveAmbulance(id, r); }

    @GetMapping("/ambulances/{id}/stock")
    public List<StockLineView> ambulanceStock(@PathVariable Long id) { return service.ambulanceStock(id); }

    // ---------- products ----------
    @GetMapping("/products")
    public List<ProductView> products(@RequestParam(required = false) Long facilityId,
                                      @RequestParam(required = false) @Size(max = 60) String q,
                                      @RequestParam(defaultValue = "false") boolean lowStock) {
        return service.listProducts(facilityId, q, lowStock);
    }

    @GetMapping("/products/{id}")
    public ProductView product(@PathVariable Long id) { return service.getProduct(id); }

    @GetMapping("/products/{id}/holders")
    public List<HolderView> holders(@PathVariable Long id) { return service.productHolders(id); }

    @PostMapping("/products")
    @ResponseStatus(HttpStatus.CREATED)
    public ProductView createProduct(@Valid @RequestBody ProductRequest r) { return service.saveProduct(null, r); }

    @PutMapping("/products/{id}")
    public ProductView updateProduct(@PathVariable Long id, @Valid @RequestBody ProductRequest r) { return service.saveProduct(id, r); }

    @PostMapping("/products/{id}/stock")
    public MovementResult stock(@PathVariable Long id, @Valid @RequestBody StockRequest r) { return service.storeMovement(id, r); }

    // ---------- movements & ledger ----------
    @PostMapping("/movements")
    public MovementResult move(@Valid @RequestBody MovementRequest r) { return service.ambulanceMovement(r); }

    @GetMapping("/transactions")
    public Page<TxnView> transactions(@RequestParam(required = false) Long facilityId,
                                      @RequestParam(required = false) Long productId,
                                      @RequestParam(required = false) Long ambulanceId,
                                      @RequestParam(required = false) @Size(max = 20) String type,
                                      @RequestParam(defaultValue = "0") int page) {
        return service.transactions(facilityId, productId, ambulanceId, type, page);
    }
}
