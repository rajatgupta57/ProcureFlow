package com.procureflow.invoice.processing;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.procureflow.employee.EmployeeRepository;
import com.procureflow.employee.EmployeeRole;
import com.procureflow.audit.AuditAction;
import com.procureflow.audit.AuditService;
import com.procureflow.invoice.*;
import com.procureflow.invoice.exception.InvoiceNotFoundException;
import com.procureflow.invoice.exception.InvoiceRuleException;
import com.procureflow.purchaseorder.PurchaseOrder;
import com.procureflow.purchaseorder.PurchaseOrderItem;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service @Transactional(readOnly=true)
public class InvoiceProcessingService {
 private final InvoiceRepository invoices; private final InvoiceExtractionRepository extractions;
 private final InvoiceDiscrepancyRepository discrepancies; private final EmployeeRepository employees;
 private final FileStorageService storage; private final GeminiInvoiceExtractor gemini; private final ObjectMapper mapper;
 private final AuditService audit;
 public InvoiceProcessingService(InvoiceRepository i,InvoiceExtractionRepository e,InvoiceDiscrepancyRepository d,EmployeeRepository u,FileStorageService s,GeminiInvoiceExtractor g, AuditService audit){invoices=i;extractions=e;discrepancies=d;employees=u;storage=s;gemini=g;this.audit=audit;mapper=new ObjectMapper().findAndRegisterModules();}
 @Transactional public InvoiceExtraction process(UUID userId,UUID invoiceId){finance(userId); Invoice invoice=invoices.findById(invoiceId).orElseThrow(()->new InvoiceNotFoundException(invoiceId));
  InvoiceExtraction state=extractions.findByInvoiceId(invoiceId).orElseGet(()->extractions.save(new InvoiceExtraction(invoiceId)));
  if(state.getStatus()==ExtractionStatus.PROCESSING)throw new InvoiceRuleException("Invoice is already being processed");
  if(state.getStatus()!=ExtractionStatus.PENDING_EXTRACTION&&state.getStatus()!=ExtractionStatus.EXTRACTION_FAILED)throw new InvoiceRuleException("Invoice has already been processed");
  state.start(); extractions.saveAndFlush(state);
  try { Resource file=storage.load(invoice.getFileReference()); byte[] pdf; try(var in=file.getInputStream()){pdf=in.readAllBytes();}
   InvoiceExtractionData data=gemini.extract(pdf); List<InvoiceDiscrepancy> found=match(invoice,data);
   discrepancies.saveAll(found); state.complete(mapper.writeValueAsString(data),data.totalAmount(),!found.isEmpty()); InvoiceExtraction completed=extractions.save(state); audit.record(userId,AuditAction.INVOICE_PROCESSED,"INVOICE",invoiceId,Map.of("discrepancyCount",found.size(),"outcome",found.isEmpty()?"NO_DISCREPANCIES":"DISCREPANCIES_FOUND")); return completed;
  } catch(Exception ex){state.fail("Invoice extraction or processing failed"); extractions.save(state); throw new InvoiceRuleException("Invoice processing failed; retry is available",ex); }
 }
 private List<InvoiceDiscrepancy> match(Invoice invoice,InvoiceExtractionData d){List<InvoiceDiscrepancy> out=new ArrayList<>(); PurchaseOrder po=invoices.findById(invoice.getId()).orElseThrow().getPurchaseOrderForProcessing();
  compare(out,invoice,"VENDOR_MISMATCH",po.getVendorName(),d.vendorName(),d.vendorName()!=null&&!po.getVendorName().equalsIgnoreCase(d.vendorName()),"Extracted vendor differs from PO vendor");
  String expectedGstin=po.getVendor().getGstin(); if(expectedGstin!=null&&!expectedGstin.isBlank())compare(out,invoice,"GSTIN_MISMATCH",expectedGstin,d.vendorGstin(),d.vendorGstin()!=null&&!expectedGstin.equalsIgnoreCase(d.vendorGstin()),"Extracted GSTIN differs from vendor record");
  compare(out,invoice,"PO_NUMBER_MISMATCH",po.getPoNumber(),d.poNumber(),d.poNumber()!=null&&!po.getPoNumber().equalsIgnoreCase(d.poNumber()),"Extracted PO number differs from associated PO");
  compare(out,invoice,"CURRENCY_MISMATCH","INR",d.currency(),d.currency()!=null&&!"INR".equalsIgnoreCase(d.currency()),"Invoice currency differs from supported currency");
  BigDecimal total=d.totalAmount(); if(total!=null){if(total.compareTo(invoice.getInvoiceAmount())!=0)out.add(new InvoiceDiscrepancy(invoice.getId(),"INVOICE_AMOUNT_MISMATCH",invoice.getInvoiceAmount().toPlainString(),total.toPlainString(),"Extracted invoice total differs from the registered invoice amount")); BigDecimal cumulative=extractions.sumExtractedTotalsForPo(po.getId()); BigDecimal billed=(cumulative==null?BigDecimal.ZERO:cumulative).add(total); if(billed.compareTo(po.getTotalAmount())>0)out.add(new InvoiceDiscrepancy(invoice.getId(),"EXCEEDS_PO_BALANCE",po.getTotalAmount().toPlainString(),billed.toPlainString(),"Cumulative invoice totals exceed PO amount"));}
  else out.add(new InvoiceDiscrepancy(invoice.getId(),"UNVERIFIABLE_TOTAL",po.getTotalAmount().toPlainString(),null,"Invoice total was not extracted"));
  if(d.taxAmount()==null)out.add(new InvoiceDiscrepancy(invoice.getId(),"UNVERIFIABLE_TAX",po.getTaxAmount().toPlainString(),null,"Invoice tax amount was not extracted"));else if(d.taxAmount().setScale(2,RoundingMode.HALF_UP).compareTo(po.getTaxAmount())!=0)out.add(new InvoiceDiscrepancy(invoice.getId(),"TAX_MISMATCH",po.getTaxAmount().toPlainString(),d.taxAmount().toPlainString(),"Invoice tax differs from PO tax"));
  if(d.lineItems().isEmpty())out.add(new InvoiceDiscrepancy(invoice.getId(),"UNVERIFIABLE_LINE_ITEMS",null,null,"Invoice line items were unavailable for comparison"));
  else for(var item:d.lineItems()){PurchaseOrderItem match=po.getItems().stream().filter(p->item.description()!=null&&(p.getItemName().equalsIgnoreCase(item.description())||(p.getDescription()!=null&&p.getDescription().equalsIgnoreCase(item.description())))).findFirst().orElse(null); if(match==null){out.add(new InvoiceDiscrepancy(invoice.getId(),"UNEXPECTED_ITEM",null,item.description(),"Invoice item does not match a PO item"));continue;} if(item.quantity()==null||item.unitPrice()==null){out.add(new InvoiceDiscrepancy(invoice.getId(),"UNVERIFIABLE_LINE_ITEM",match.getQuantity()+" @ "+match.getUnitPrice(),null,"Invoice quantity or unit price is missing"));continue;} if(item.quantity().compareTo(match.getQuantity())>0)out.add(new InvoiceDiscrepancy(invoice.getId(),"QUANTITY_OVERRUN",match.getQuantity().toPlainString(),item.quantity().toPlainString(),"Invoice quantity exceeds PO quantity")); if(item.unitPrice().setScale(2,RoundingMode.HALF_UP).compareTo(match.getUnitPrice())!=0)out.add(new InvoiceDiscrepancy(invoice.getId(),"PRICE_VARIANCE",match.getUnitPrice().toPlainString(),item.unitPrice().toPlainString(),"Invoice unit price differs from PO")); if(item.lineTotal()==null)out.add(new InvoiceDiscrepancy(invoice.getId(),"UNVERIFIABLE_LINE_TOTAL",match.getLineTotal().toPlainString(),null,"Invoice line total is missing"));else if(item.lineTotal().setScale(2,RoundingMode.HALF_UP).compareTo(match.getLineTotal())!=0)out.add(new InvoiceDiscrepancy(invoice.getId(),"LINE_TOTAL_MISMATCH",match.getLineTotal().toPlainString(),item.lineTotal().toPlainString(),"Invoice line total differs from PO")); }
  return out;
 }
 private void compare(List<InvoiceDiscrepancy> out,Invoice i,String type,String expected,String actual,boolean mismatch,String description){if(actual==null)out.add(new InvoiceDiscrepancy(i.getId(),"UNVERIFIABLE_"+type,expected,null,description+"; extracted value is missing"));else if(mismatch)out.add(new InvoiceDiscrepancy(i.getId(),type,expected,actual,description));}
 public InvoiceExtraction result(UUID invoiceId){return extractions.findByInvoiceId(invoiceId).orElseThrow(()->new InvoiceNotFoundException(invoiceId));}
 public List<InvoiceDiscrepancy> discrepancies(UUID invoiceId){return discrepancies.findByInvoiceIdOrderByCreatedAt(invoiceId);}
 public InvoiceDiscrepancy discrepancy(UUID id){return discrepancies.findById(id).orElseThrow(()->new InvoiceRuleException("Discrepancy not found"));}
 @Transactional public InvoiceDiscrepancy resolve(UUID user,UUID id,String status,String notes){finance(user);if(notes==null||notes.isBlank())throw new InvoiceRuleException("Resolution notes are required");if(!status.equals("RESOLVED")&&!status.equals("DISMISSED"))throw new InvoiceRuleException("Status must be RESOLVED or DISMISSED");var d=discrepancy(id);d.resolve(status,notes.trim(),user);var saved=discrepancies.save(d);audit.record(user,AuditAction.DISCREPANCY_RESOLVED,"INVOICE",saved.getInvoiceId(),Map.of("discrepancyId",id,"status",status,"justification",notes.trim()));return saved;}
 private void finance(UUID id){if(!employees.existsByIdAndRoleAndActiveTrue(id,EmployeeRole.FINANCE))throw new InvoiceRuleException("An active Finance user is required");}
}
