package com.procureflow.invoice.processing;
import com.procureflow.auth.AuthPrincipal;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Valid; import jakarta.validation.constraints.NotBlank;
import java.time.Instant; import java.util.List; import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus; import org.springframework.web.bind.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
@RestController @RequestMapping("/api/v1/invoices")
public class InvoiceProcessingController {
 private static final Logger LOG = LoggerFactory.getLogger(InvoiceProcessingController.class);
 private final InvoiceProcessingService service; private final ObjectMapper mapper;
 public InvoiceProcessingController(InvoiceProcessingService s, ObjectMapper mapper){service=s;this.mapper=mapper;}
 @PostMapping("/{invoiceId}/processing") @ResponseStatus(HttpStatus.ACCEPTED) @PreAuthorize("hasRole('FINANCE')")
 public ExtractionResponse process(@PathVariable UUID invoiceId,@AuthenticationPrincipal AuthPrincipal actor){return response(service.process(actor.id(),invoiceId));}
 @GetMapping("/{invoiceId}/extraction") @PreAuthorize("hasAnyRole('FINANCE','AUDITOR','ADMIN')") public ExtractionResponse extraction(@PathVariable UUID invoiceId){return response(service.result(invoiceId));}
 @GetMapping("/{invoiceId}/matching") @PreAuthorize("hasAnyRole('FINANCE','AUDITOR','ADMIN')") public List<DiscrepancyResponse> matching(@PathVariable UUID invoiceId){return service.discrepancies(invoiceId).stream().map(DiscrepancyResponse::from).toList();}
 @GetMapping("/{invoiceId}/discrepancies") @PreAuthorize("hasAnyRole('FINANCE','AUDITOR','ADMIN')") public List<DiscrepancyResponse> list(@PathVariable UUID invoiceId){return matching(invoiceId);}
 @GetMapping("/discrepancies/{id}") @PreAuthorize("hasAnyRole('FINANCE','AUDITOR','ADMIN')") public DiscrepancyResponse get(@PathVariable UUID id){return DiscrepancyResponse.from(service.discrepancy(id));}
 @PatchMapping("/discrepancies/{id}/resolution") @PreAuthorize("hasRole('FINANCE')") public DiscrepancyResponse resolve(@PathVariable UUID id,@AuthenticationPrincipal AuthPrincipal actor,@Valid @RequestBody ResolutionRequest request){return DiscrepancyResponse.from(service.resolve(actor.id(),id,request.status(),request.notes()));}
 private ExtractionResponse response(InvoiceExtraction e){InvoiceExtractionData data=null;try{if(e.getExtractedJson()!=null)data=mapper.readValue(e.getExtractedJson(),InvoiceExtractionData.class);}catch(Exception ex){LOG.warn("Failed to deserialize extracted JSON for invoice {}: {}", e.getInvoiceId(), ex.getMessage());}return new ExtractionResponse(e.getInvoiceId(),e.getStatus(),data,e.getErrorMessage(),e.getAttempts(),e.getStartedAt(),e.getCompletedAt());}
 public record ExtractionResponse(UUID invoiceId,ExtractionStatus status,InvoiceExtractionData data,String errorMessage,int attempts,Instant startedAt,Instant completedAt){}
 public record ResolutionRequest(@NotBlank String status,@NotBlank String notes){}
 public record DiscrepancyResponse(UUID id,UUID invoiceId,String type,String expectedValue,String actualValue,String description,String resolutionStatus,String resolutionNotes,UUID resolvedBy,Instant resolvedAt,Instant createdAt){static DiscrepancyResponse from(InvoiceDiscrepancy d){return new DiscrepancyResponse(d.getId(),d.getInvoiceId(),d.getType(),d.getExpected(),d.getActual(),d.getDescription(),d.getStatus(),d.getNotes(),d.getResolvedBy(),d.getResolvedAt(),d.getCreatedAt());}}
}
