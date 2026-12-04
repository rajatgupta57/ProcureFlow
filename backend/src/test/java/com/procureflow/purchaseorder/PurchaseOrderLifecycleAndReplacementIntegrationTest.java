package com.procureflow.purchaseorder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.procureflow.audit.AuditAction;
import com.procureflow.audit.AuditEventRepository;
import com.procureflow.auth.JwtService;
import com.procureflow.employee.Employee;
import com.procureflow.employee.EmployeeRepository;
import com.procureflow.employee.EmployeeRole;
import com.procureflow.invoice.InvoiceService;
import com.procureflow.invoice.InvoiceStatus;
import com.procureflow.invoice.dto.InvoiceRequest;
import com.procureflow.invoice.exception.InvoiceRuleException;
import com.procureflow.invoice.processing.GeminiInvoiceExtractor;
import com.procureflow.invoice.processing.InvoiceDiscrepancy;
import com.procureflow.invoice.processing.InvoiceDiscrepancyRepository;
import com.procureflow.invoice.processing.InvoiceExtractionData;
import com.procureflow.invoice.processing.InvoiceProcessingService;
import com.procureflow.purchaseorder.dto.PurchaseOrderItemRequest;
import com.procureflow.purchaseorder.dto.PurchaseOrderRequest;
import com.procureflow.purchaseorder.dto.PurchaseOrderResponse;
import com.procureflow.purchaseorder.exception.InvalidPurchaseOrderException;
import com.procureflow.purchaseorder.exception.PurchaseOrderStateException;
import com.procureflow.purchaserequest.PurchaseRequest;
import com.procureflow.purchaserequest.PurchaseRequestRepository;
import com.procureflow.vendor.Vendor;
import com.procureflow.vendor.VendorRepository;
import com.procureflow.vendorupload.VendorUploadLinkService;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataAccessException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class PurchaseOrderLifecycleAndReplacementIntegrationTest {
    private static final String TEST_SECRET = UUID.randomUUID().toString() + UUID.randomUUID();
    @TempDir static Path tempStorage;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("procureflow.invoice.storage-dir", () -> tempStorage.toString());
        registry.add("procureflow.security.jwt-secret", () -> TEST_SECRET);
    }

    @Autowired private MockMvc mvc;
    @Autowired private JwtService jwt;
    @Autowired private EmployeeRepository employees;
    @Autowired private VendorRepository vendors;
    @Autowired private PurchaseRequestRepository requests;
    @Autowired private PurchaseOrderRepository orders;
    @Autowired private PurchaseOrderService purchaseOrderService;
    @Autowired private InvoiceService invoiceService;
    @Autowired private InvoiceProcessingService processingService;
    @Autowired private InvoiceDiscrepancyRepository discrepancies;
    @Autowired private VendorUploadLinkService uploadLinkService;
    @Autowired private AuditEventRepository auditEvents;
    @Autowired private JdbcTemplate jdbc;
    @MockitoBean private GeminiInvoiceExtractor gemini;

    @Test
    void transitionsPoFromSentToPartiallyBilledToCompletedAcrossMultipleVerifiedInvoices() throws Exception {
        Employee finance = createUser(EmployeeRole.FINANCE, "fin-lc");
        Employee manager = createUser(EmployeeRole.MANAGER, "mgr-lc");
        Employee requester = createUser(EmployeeRole.EMPLOYEE, "emp-lc", manager);
        Vendor vendor = createVendor("Lifecycle Corp");
        PurchaseRequest pr = createApprovedPr(requester, manager, vendor, new BigDecimal("4.00"), new BigDecimal("250.00"));

        PurchaseOrderResponse created = purchaseOrderService.create(finance.getId(), new PurchaseOrderRequest(
                pr.getId(), vendor.getId(), LocalDate.now(),
                List.of(new PurchaseOrderItemRequest(pr.getItems().get(0).getId(), new BigDecimal("250.00"), BigDecimal.ZERO))));
        purchaseOrderService.updateStatus(finance.getId(), created.id(), PurchaseOrderStatus.SENT);

        // Unverified / rejected invoice does NOT transition PO away from SENT
        var rejectedInv = registerAndProcess(finance.getId(), created.id(), created.poNumber(), vendor,
                new BigDecimal("250.00"), new BigDecimal("1.00"), new BigDecimal("250.00"));
        invoiceService.updateStatus(finance.getId(), rejectedInv, InvoiceStatus.REJECTED);
        assertEquals(PurchaseOrderStatus.SENT, orders.findById(created.id()).orElseThrow().getStatus());

        // First partial verified invoice (2 of 4 units = 500.00) -> PARTIALLY_BILLED
        var inv1 = registerAndProcess(finance.getId(), created.id(), created.poNumber(), vendor,
                new BigDecimal("500.00"), new BigDecimal("2.00"), new BigDecimal("250.00"));
        invoiceService.updateStatus(finance.getId(), inv1, InvoiceStatus.UNDER_REVIEW);
        invoiceService.updateStatus(finance.getId(), inv1, InvoiceStatus.VERIFIED);
        assertEquals(PurchaseOrderStatus.PARTIALLY_BILLED, orders.findById(created.id()).orElseThrow().getStatus());

        // Second verified invoice (remaining 2 of 4 units = 499.60, within 0.50 tolerance of 1000.00) -> COMPLETED
        var inv2 = registerAndProcess(finance.getId(), created.id(), created.poNumber(), vendor,
                new BigDecimal("499.60"), new BigDecimal("2.00"), new BigDecimal("249.80"));
        invoiceService.updateStatus(finance.getId(), inv2, InvoiceStatus.UNDER_REVIEW);
        invoiceService.updateStatus(finance.getId(), inv2, InvoiceStatus.VERIFIED);
        assertEquals(PurchaseOrderStatus.COMPLETED, orders.findById(created.id()).orElseThrow().getStatus());
    }

    @Test
    void doesNotMarkPoCompletedWhenAmountMatchesButOrderedQuantitiesRemainUnbilled() throws Exception {
        Employee finance = createUser(EmployeeRole.FINANCE, "fin-qty");
        Employee manager = createUser(EmployeeRole.MANAGER, "mgr-qty");
        Employee requester = createUser(EmployeeRole.EMPLOYEE, "emp-qty", manager);
        Vendor vendor = createVendor("Qty Check Ltd");
        PurchaseRequest pr = createApprovedPr(requester, manager, vendor, new BigDecimal("2.00"), new BigDecimal("500.00"));

        PurchaseOrderResponse created = purchaseOrderService.create(finance.getId(), new PurchaseOrderRequest(
                pr.getId(), vendor.getId(), LocalDate.now(),
                List.of(new PurchaseOrderItemRequest(pr.getItems().get(0).getId(), new BigDecimal("500.00"), BigDecimal.ZERO))));
        purchaseOrderService.updateStatus(finance.getId(), created.id(), PurchaseOrderStatus.SENT);

        // Invoice bills 1000.00 total (matches PO 1000.00) but only 1 unit out of 2 ordered!
        when(gemini.extract(any())).thenReturn(new InvoiceExtractionData(
                "INV-QTY-1", LocalDate.now(), null, vendor.getCompanyName(), vendor.getGstin(),
                created.poNumber(), "INR", new BigDecimal("1000.00"), BigDecimal.ZERO, new BigDecimal("1000.00"),
                List.of(new InvoiceExtractionData.LineItem("Server", new BigDecimal("1.00"),
                        new BigDecimal("1000.00"), BigDecimal.ZERO, new BigDecimal("1000.00")))));
        var inv = invoiceService.register(finance.getId(),
                new InvoiceRequest("INV-QTY-" + UUID.randomUUID().toString().substring(0, 6), created.id(),
                        LocalDate.now(), null, new BigDecimal("1000.00"), BigDecimal.ZERO),
                pdf("qty.pdf"));
        processingService.process(finance.getId(), inv.id());
        for (InvoiceDiscrepancy d : discrepancies.findByInvoiceIdOrderByCreatedAt(inv.id())) {
            processingService.resolve(finance.getId(), d.getId(), "RESOLVED", "Approved price override, partial delivery");
        }
        invoiceService.updateStatus(finance.getId(), inv.id(), InvoiceStatus.UNDER_REVIEW);
        invoiceService.updateStatus(finance.getId(), inv.id(), InvoiceStatus.VERIFIED);

        assertEquals(PurchaseOrderStatus.PARTIALLY_BILLED, orders.findById(created.id()).orElseThrow().getStatus());
    }

    @Test
    void concurrentInvoiceVerificationsKeepPoStatusConsistent() throws Exception {
        Employee finance = createUser(EmployeeRole.FINANCE, "fin-conc");
        Employee manager = createUser(EmployeeRole.MANAGER, "mgr-conc");
        Employee requester = createUser(EmployeeRole.EMPLOYEE, "emp-conc", manager);
        Vendor vendor = createVendor("Concurrent Billing Ltd");
        PurchaseRequest pr = createApprovedPr(requester, manager, vendor, new BigDecimal("2.00"), new BigDecimal("500.00"));

        PurchaseOrderResponse created = purchaseOrderService.create(finance.getId(), new PurchaseOrderRequest(
                pr.getId(), vendor.getId(), LocalDate.now(),
                List.of(new PurchaseOrderItemRequest(pr.getItems().get(0).getId(), new BigDecimal("500.00"), BigDecimal.ZERO))));
        purchaseOrderService.updateStatus(finance.getId(), created.id(), PurchaseOrderStatus.SENT);

        UUID inv1 = registerAndProcess(finance.getId(), created.id(), created.poNumber(), vendor,
                new BigDecimal("500.00"), new BigDecimal("1.00"), new BigDecimal("500.00"));
        UUID inv2 = registerAndProcess(finance.getId(), created.id(), created.poNumber(), vendor,
                new BigDecimal("500.00"), new BigDecimal("1.00"), new BigDecimal("500.00"));
        invoiceService.updateStatus(finance.getId(), inv1, InvoiceStatus.UNDER_REVIEW);
        invoiceService.updateStatus(finance.getId(), inv2, InvoiceStatus.UNDER_REVIEW);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch startGate = new CountDownLatch(1);
        Future<?> f1 = pool.submit(() -> {
            startGate.await();
            invoiceService.updateStatus(finance.getId(), inv1, InvoiceStatus.VERIFIED);
            return null;
        });
        Future<?> f2 = pool.submit(() -> {
            startGate.await();
            invoiceService.updateStatus(finance.getId(), inv2, InvoiceStatus.VERIFIED);
            return null;
        });
        startGate.countDown();
        f1.get(15, TimeUnit.SECONDS);
        f2.get(15, TimeUnit.SECONDS);
        pool.shutdown();

        assertEquals(PurchaseOrderStatus.COMPLETED, orders.findById(created.id()).orElseThrow().getStatus());
    }

    @Test
    void enforcesReplacementPoRulesBlocksCancelledUploadsAndAllowsReplacementWorkflow() throws Exception {
        Employee finance = createUser(EmployeeRole.FINANCE, "fin-rep");
        Employee manager = createUser(EmployeeRole.MANAGER, "mgr-rep");
        Employee requester = createUser(EmployeeRole.EMPLOYEE, "emp-rep", manager);
        Vendor vendor = createVendor("Replacement Vendors");

        PurchaseRequest pr1 = createApprovedPr(requester, manager, vendor, new BigDecimal("2.00"), new BigDecimal("500.00"));
        PurchaseRequest pr2 = createApprovedPr(requester, manager, vendor, new BigDecimal("1.00"), new BigDecimal("300.00"));

        PurchaseOrderResponse po1 = purchaseOrderService.create(finance.getId(), new PurchaseOrderRequest(
                pr1.getId(), vendor.getId(), LocalDate.now(),
                List.of(new PurchaseOrderItemRequest(pr1.getItems().get(0).getId(), new BigDecimal("500.00"), BigDecimal.ZERO))));
        PurchaseOrderResponse po2 = purchaseOrderService.create(finance.getId(), new PurchaseOrderRequest(
                pr2.getId(), vendor.getId(), LocalDate.now(),
                List.of(new PurchaseOrderItemRequest(pr2.getItems().get(0).getId(), new BigDecimal("300.00"), BigDecimal.ZERO))));

        // Duplicate active PO prevented
        assertThrows(PurchaseOrderStateException.class, () -> purchaseOrderService.create(finance.getId(),
                new PurchaseOrderRequest(pr1.getId(), vendor.getId(), LocalDate.now(),
                        List.of(new PurchaseOrderItemRequest(pr1.getItems().get(0).getId(),
                                new BigDecimal("500.00"), BigDecimal.ZERO)))));

        // Partial unique index prevents second active PO at DB level
        assertThrows(DataAccessException.class, () -> jdbc.update(
                "INSERT INTO purchase_orders (id, po_number, purchase_request_id, vendor_id, created_by, order_date, subtotal, tax_amount, total_amount, status) "
                        + "VALUES (?, ?, ?, ?, ?, CURRENT_DATE, 100.00, 0.00, 100.00, 'CREATED')",
                UUID.randomUUID(), "PO-DUP-" + UUID.randomUUID().toString().substring(0, 8),
                pr1.getId(), vendor.getId(), finance.getId()));

        // Cancel po2 so we can test cross-PR rejection
        purchaseOrderService.updateStatus(finance.getId(), po2.id(), PurchaseOrderStatus.CANCELLED);

        // Cancel po1
        purchaseOrderService.updateStatus(finance.getId(), po1.id(), PurchaseOrderStatus.CANCELLED);

        // Cancelled PO cannot receive uploads (internal or vendor link)
        assertThrows(InvoiceRuleException.class, () -> invoiceService.register(finance.getId(),
                new InvoiceRequest("INV-CANC-1", po1.id(), LocalDate.now(), null, new BigDecimal("1000.00"), BigDecimal.ZERO),
                pdf("canc.pdf")));
        assertThrows(InvoiceRuleException.class, () -> uploadLinkService.generate(finance.getId(), po1.id(), false));

        // Replacement referencing PO from different PR rejected
        assertThrows(InvalidPurchaseOrderException.class, () -> purchaseOrderService.create(finance.getId(),
                new PurchaseOrderRequest(pr1.getId(), vendor.getId(), LocalDate.now(),
                        List.of(new PurchaseOrderItemRequest(pr1.getItems().get(0).getId(),
                                new BigDecimal("500.00"), BigDecimal.ZERO)),
                        po2.id())));

        // Omitting replacesPurchaseOrderId when cancelled PO exists is rejected
        assertThrows(PurchaseOrderStateException.class, () -> purchaseOrderService.create(finance.getId(),
                new PurchaseOrderRequest(pr1.getId(), vendor.getId(), LocalDate.now(),
                        List.of(new PurchaseOrderItemRequest(pr1.getItems().get(0).getId(),
                                new BigDecimal("500.00"), BigDecimal.ZERO)))));

        // Valid replacement via HTTP endpoint
        String finToken = jwt.issue(finance);
        mvc.perform(post("/api/v1/purchase-orders")
                        .header("Authorization", "Bearer " + finToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "purchaseRequestId": "%s",
                                  "vendorId": "%s",
                                  "orderDate": "%s",
                                  "replacesPurchaseOrderId": "%s",
                                  "items": [
                                    { "purchaseRequestItemId": "%s", "unitPrice": 500.00, "taxRate": 0.00 }
                                  ]
                                }
                                """.formatted(pr1.getId(), vendor.getId(), LocalDate.now(), po1.id(),
                                pr1.getItems().get(0).getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.replacesPurchaseOrderId").value(po1.id().toString()))
                .andExpect(jsonPath("$.replacesPoNumber").value(po1.poNumber()));

        PurchaseOrderResponse oldAfter = purchaseOrderService.getById(po1.id());
        assertEquals(PurchaseOrderStatus.CANCELLED, oldAfter.status());
        assertNotNull(oldAfter.replacedByPurchaseOrderId());

        assertTrue(auditEvents.findAll().stream()
                .anyMatch(e -> e.getAction().equals(AuditAction.PURCHASE_ORDER_REPLACED.name())
                        && e.getEntityId().equals(oldAfter.replacedByPurchaseOrderId())));

        // Replacement PO proceeds through ordinary workflow to COMPLETED
        UUID replacementId = oldAfter.replacedByPurchaseOrderId();
        purchaseOrderService.updateStatus(finance.getId(), replacementId, PurchaseOrderStatus.SENT);
        UUID invId = registerAndProcess(finance.getId(), replacementId, oldAfter.replacedByPoNumber(), vendor,
                new BigDecimal("1000.00"), new BigDecimal("2.00"), new BigDecimal("500.00"));
        invoiceService.updateStatus(finance.getId(), invId, InvoiceStatus.UNDER_REVIEW);
        invoiceService.updateStatus(finance.getId(), invId, InvoiceStatus.VERIFIED);
        assertEquals(PurchaseOrderStatus.COMPLETED, orders.findById(replacementId).orElseThrow().getStatus());
    }

    private UUID registerAndProcess(UUID financeId, UUID poId, String poNumber, Vendor vendor,
            BigDecimal total, BigDecimal qty, BigDecimal unitPrice) throws Exception {
        String invNo = "INV-" + UUID.randomUUID().toString().substring(0, 8);
        when(gemini.extract(any())).thenReturn(new InvoiceExtractionData(
                invNo, LocalDate.now(), null, vendor.getCompanyName(), vendor.getGstin(),
                poNumber, "INR", total, BigDecimal.ZERO, total,
                List.of(new InvoiceExtractionData.LineItem("Server", qty, unitPrice, BigDecimal.ZERO, total))));
        var inv = invoiceService.register(financeId,
                new InvoiceRequest(invNo, poId, LocalDate.now(), null, total, BigDecimal.ZERO),
                pdf(invNo + ".pdf"));
        var ext = processingService.process(financeId, inv.id());
        assertNotNull(ext);
        return inv.id();
    }

    private Employee createUser(EmployeeRole role, String prefix) {
        return createUser(role, prefix, null);
    }

    private Employee createUser(EmployeeRole role, String prefix, Employee manager) {
        return employees.saveAndFlush(new Employee(
                UUID.randomUUID(), prefix + " User",
                prefix + "-" + UUID.randomUUID().toString().substring(0, 6) + "@procureflow.test",
                "$2a$10$test", role, manager == null ? null : manager.getId()));
    }

    private Vendor createVendor(String name) {
        String suffix = UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        return vendors.saveAndFlush(new Vendor(
                UUID.randomUUID(), name + " " + suffix, "Contact",
                "vendor-" + suffix + "@test.com", "9999999999",
                "27AABCU" + suffix + "1Z", "Road", "Pune", "MH", "411001"));
    }

    private PurchaseRequest createApprovedPr(Employee requester, Employee manager, Vendor vendor,
            BigDecimal qty, BigDecimal unitPrice) {
        PurchaseRequest pr = new PurchaseRequest(
                UUID.randomUUID(), "PR-" + UUID.randomUUID().toString().substring(0, 8),
                requester, manager, vendor, "IT Gear", "Need hardware",
                LocalDate.now().plusDays(10),
                List.of(new PurchaseRequest.PurchaseRequestItemData("Server", "Rack Server", qty, unitPrice)));
        pr.approve();
        return requests.saveAndFlush(pr);
    }

    private MockMultipartFile pdf(String name) {
        return new MockMultipartFile("file", name, "application/pdf",
                "%PDF-1.4\n1 0 obj\n<<>>\nendobj\ntrailer\n<<>>\n%%EOF".getBytes(StandardCharsets.UTF_8));
    }
}
