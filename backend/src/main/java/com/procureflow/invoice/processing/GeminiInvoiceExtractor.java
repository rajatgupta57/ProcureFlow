package com.procureflow.invoice.processing;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.genai.Client;
import com.google.genai.types.Content;
import com.google.genai.types.GenerateContentConfig;
import com.google.genai.types.Part;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class GeminiInvoiceExtractor {
    private static final String PROMPT = "Extract invoice fields from this PDF. Return only JSON matching "
            + "{invoiceNumber:string|null,invoiceDate:string|null,dueDate:string|null,vendorName:string|null,"
            + "vendorGstin:string|null,poNumber:string|null,currency:string|null,subtotal:number|null,"
            + "taxAmount:number|null,totalAmount:number|null,lineItems:[{description:string|null,quantity:number|null,"
            + "unitPrice:number|null,taxRate:number|null,lineTotal:number|null}]}. Use ISO dates. Use null when absent; "
            + "never infer or invent values. No commentary.";
    private final Client client;
    private final ObjectMapper mapper;

    public GeminiInvoiceExtractor(@Value("${procureflow.gemini.api-key:}") String apiKey) {
        this.client = apiKey.isBlank() ? null : Client.builder().apiKey(apiKey).build();
        this.mapper = new ObjectMapper().findAndRegisterModules();
    }

    public InvoiceExtractionData extract(byte[] pdf) throws Exception {
        if (client == null) throw new IllegalStateException("Gemini API key is not configured");
        var response = client.models.generateContent("gemini-2.5-flash",
                Content.fromParts(Part.fromText(PROMPT), Part.fromBytes(pdf, "application/pdf")),
                GenerateContentConfig.builder().responseMimeType("application/json").build());
        String json = Optional.ofNullable(response.text()).orElseThrow(() -> new IllegalArgumentException("Gemini returned no structured content"));
        return parse(json);
    }

    public InvoiceExtractionData parse(String json) throws Exception {
        InvoiceExtractionData result = mapper.readValue(json, InvoiceExtractionData.class);
        validate(result);
        return result;
    }

    private void validate(InvoiceExtractionData data) {
        if (data == null || data.lineItems().size() > 500) throw new IllegalArgumentException("Malformed invoice extraction");
        if (data.totalAmount() != null && data.totalAmount().signum() < 0) throw new IllegalArgumentException("Invalid extracted total");
        for (var line : data.lineItems()) {
            if (line.quantity() != null && line.quantity().signum() < 0 || line.unitPrice() != null && line.unitPrice().signum() < 0
                    || line.lineTotal() != null && line.lineTotal().signum() < 0)
                throw new IllegalArgumentException("Invalid extracted line item");
        }
    }
}
