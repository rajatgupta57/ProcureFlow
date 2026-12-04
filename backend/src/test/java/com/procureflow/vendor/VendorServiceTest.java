package com.procureflow.vendor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.procureflow.vendor.dto.VendorRequest;
import com.procureflow.vendor.exception.DuplicateVendorException;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class VendorServiceTest {
    @Mock
    private VendorRepository vendorRepository;

    @InjectMocks
    private VendorService vendorService;

    @Test
    void createNormalizesEmailAndGstin() {
        when(vendorRepository.existsByEmailIgnoreCase("accounts@example.com")).thenReturn(false);
        when(vendorRepository.existsByGstinIgnoreCase("27ABCDE1234F1Z5")).thenReturn(false);
        when(vendorRepository.saveAndFlush(any(Vendor.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var response = vendorService.create(validRequest(" Acme Supplies ", " Accounts@Example.com ", "27abcde1234f1z5"));

        assertEquals("Acme Supplies", response.companyName());
        assertEquals("accounts@example.com", response.email());
        assertEquals("27ABCDE1234F1Z5", response.gstin());
        assertEquals(true, response.isActive());
    }

    @Test
    void createRejectsDuplicateEmailBeforeSaving() {
        when(vendorRepository.existsByEmailIgnoreCase("accounts@example.com")).thenReturn(true);

        DuplicateVendorException exception = assertThrows(DuplicateVendorException.class,
                () -> vendorService.create(validRequest("Acme", "accounts@example.com", null)));

        assertEquals("email", exception.getField());
        verify(vendorRepository, never()).saveAndFlush(any());
    }

    @Test
    void deactivatePersistsInactiveStatusWithoutDeleting() {
        UUID id = UUID.randomUUID();
        Vendor vendor = new Vendor(id, "Acme", null, "accounts@example.com", null, null, null, null, null, null);
        when(vendorRepository.findById(id)).thenReturn(Optional.of(vendor));
        when(vendorRepository.save(vendor)).thenReturn(vendor);

        var response = vendorService.deactivate(id);

        assertFalse(response.isActive());
        verify(vendorRepository).save(vendor);
        verify(vendorRepository, never()).delete(any(Vendor.class));
    }

    @Test
    void listActiveSummariesMapsOnlyMinimalFields() {
        UUID id = UUID.randomUUID();
        Vendor vendor = new Vendor(id, "Acme Supplies", "Priya", "billing@acme.com", "9999999999",
                "27ABCDE1234F1Z5", "MG Road", "Bengaluru", "Karnataka", "560001");
        when(vendorRepository.findAllByIsActiveTrueOrderByCompanyNameAsc()).thenReturn(java.util.List.of(vendor));

        var summaries = vendorService.listActiveSummaries();

        assertEquals(1, summaries.size());
        assertEquals(id, summaries.getFirst().id());
        assertEquals("Acme Supplies", summaries.getFirst().companyName());
        assertEquals("Bengaluru", summaries.getFirst().city());
        assertEquals("Karnataka", summaries.getFirst().state());
    }

    private VendorRequest validRequest(String name, String email, String gstin) {
        return new VendorRequest(name, null, email, null, gstin, null, null, null, null);
    }
}
