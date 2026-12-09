package in.medmate.pharmacy_server.billing.web;

import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import in.medmate.pharmacy_server.billing.store.BillStore;
import in.medmate.pharmacy_server.identity.access.AccountAuthentication;
import in.medmate.pharmacy_server.identity.access.AccountPrincipal;
import in.medmate.pharmacy_server.identity.access.AccountType;
import in.medmate.pharmacy_server.identity.access.PharmacyRole;
import in.medmate.pharmacy_server.identity.access.VerificationStatus;
import in.medmate.pharmacy_server.identity.pharmacy.InvoiceNumbers;
import in.medmate.pharmacy_server.offers.ActiveOffers;
import in.medmate.pharmacy_server.shared.error.ApiExceptionHandler;
import in.medmate.pharmacy_server.stock.CounterStock;
import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class BillControllerTest {

    private static final UUID PHARMACY = UUID.fromString("00000000-0000-4000-8000-000000000010");

    private final BillStore store = Mockito.mock(BillStore.class);
    private final CounterStock stock = Mockito.mock(CounterStock.class);
    private final ActiveOffers offers = Mockito.mock(ActiveOffers.class);
    private final InvoiceNumbers numbers = Mockito.mock(InvoiceNumbers.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(
                    new BillController(new BillService(store, stock, offers, numbers)))
            .setControllerAdvice(new ApiExceptionHandler())
            .build();

    @Test
    void readDoesNotPost() throws Exception {
        mvc.perform(post("/pharmacy/bills")
                        .principal(account(PharmacyRole.STAFF, "billing:read"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail").value("Bills cannot be created"));
        verify(stock, never()).lockPharmacy(PHARMACY);
        verify(store, never()).allocate(PHARMACY);
    }

    @Test
    void createReachesThePharmacy() throws Exception {
        when(stock.lockPharmacy(PHARMACY)).thenReturn(false);
        mvc.perform(post("/pharmacy/bills")
                        .principal(account(PharmacyRole.STAFF, "billing:create"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Pharmacy was not found"));
        verify(store, never()).allocate(PHARMACY);
    }

    @Test
    void staffCannotExceedTheDiscountCap() throws Exception {
        when(stock.lockPharmacy(PHARMACY)).thenReturn(true);
        when(stock.batches(PHARMACY)).thenReturn(List.of(batch()));
        when(offers.list(PHARMACY)).thenReturn(List.of());
        mvc.perform(post("/pharmacy/bills")
                        .principal(account(PharmacyRole.STAFF, "billing:create"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(discountBody(15)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Discount cannot exceed 10%"));
        verify(stock, never()).decrement(PHARMACY, "med-a", "B1", 1);
    }

    @Test
    void ownerCanDiscountAboveTheStaffCapUntilCost() throws Exception {
        when(stock.lockPharmacy(PHARMACY)).thenReturn(true);
        when(stock.batches(PHARMACY)).thenReturn(List.of(batch()));
        when(offers.list(PHARMACY)).thenReturn(List.of());
        when(stock.decrement(PHARMACY, "med-a", "B1", 1)).thenReturn(false);
        mvc.perform(post("/pharmacy/bills")
                        .principal(account(PharmacyRole.OWNER, "billing:create"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(discountBody(15)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Not enough stock"));
        mvc.perform(post("/pharmacy/bills")
                        .principal(account(PharmacyRole.OWNER, "billing:create"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(discountBody(100)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Discount is below cost"));
    }

    private static CounterStock.Batch batch() {
        return new CounterStock.Batch(
                "med-a",
                "Crocin",
                "Paracetamol",
                false,
                "B1",
                "2027-06",
                5,
                new BigDecimal("30.00"),
                12,
                "300490",
                new BigDecimal("10.00"));
    }

    private static String discountBody(int percent) {
        return """
                {"patientName":"Ada","patientPhone":"9886012345","payMode":"cash",
                 "discount":{"type":"percent","value":%d},
                 "lines":[{"productId":"med-a","batchNo":"B1","qty":1}]}
                """
                .formatted(percent);
    }

    private static String body() {
        return """
                {"patientName":"Ada","patientPhone":"9886012345","payMode":"cash",
                 "lines":[{"productId":"med-a","batchNo":"B1","qty":1}]}
                """;
    }

    private static AccountAuthentication account(PharmacyRole role, String... keys) {
        AccountPrincipal principal = new AccountPrincipal(
                UUID.randomUUID(),
                "919800000000",
                AccountType.PHARMACY,
                "Ada",
                false,
                PHARMACY,
                role,
                VerificationStatus.APPROVED,
                null,
                null,
                Set.of(),
                Set.of(keys),
                true,
                null);
        return new AccountAuthentication(principal);
    }
}
