package in.medmate.pharmacy_server.cart.web;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import in.medmate.pharmacy_server.cart.cashfree.CashfreePayments;
import in.medmate.pharmacy_server.cart.store.CartStore;
import in.medmate.pharmacy_server.catalog.CatalogStore;
import in.medmate.pharmacy_server.coupons.web.CouponService;
import in.medmate.pharmacy_server.customer.store.AddressStore;
import in.medmate.pharmacy_server.customer.store.NearbyStore;
import in.medmate.pharmacy_server.identity.access.AccountAuthentication;
import in.medmate.pharmacy_server.identity.access.AccountPrincipal;
import in.medmate.pharmacy_server.identity.access.AccountType;
import in.medmate.pharmacy_server.identity.access.PharmacyRole;
import in.medmate.pharmacy_server.identity.access.VerificationStatus;
import in.medmate.pharmacy_server.shared.error.ApiExceptionHandler;
import in.medmate.pharmacy_server.stock.store.StockStore;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class CartControllerTest {

    private static final UUID CUSTOMER = UUID.fromString("00000000-0000-4000-8000-0000000000aa");

    private final CartStore carts = Mockito.mock(CartStore.class);
    private final AddressStore addresses = Mockito.mock(AddressStore.class);
    private final CouponService coupons = Mockito.mock(CouponService.class);
    private final CartPrescriptionReader prescriptions = Mockito.mock(CartPrescriptionReader.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new CartController(new CartService(
                    carts,
                    addresses,
                    Mockito.mock(NearbyStore.class),
                    Mockito.mock(StockStore.class),
                    Mockito.mock(CatalogStore.class),
                    coupons,
                    prescriptions,
                    new CartOptions(
                            new CartOptions.Payment(true, false, false),
                            new CartOptions.Fees(null, null, null, null, new BigDecimal("25.00"))),
                    CashfreePayments.offline(),
                    Clock.fixed(Instant.parse("2026-11-28T00:00:00Z"), ZoneOffset.UTC))))
            .setControllerAdvice(new ApiExceptionHandler())
            .build();

    @Test
    void aPharmacyCannotReadTheCustomerCart() throws Exception {
        mvc.perform(get("/api/v1/customer/cart").principal(account(AccountType.PHARMACY)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail").value("This action is not allowed."));
    }

    @Test
    void anEmptyCartAsksForADeliveryAddress() throws Exception {
        when(carts.find(CUSTOMER)).thenReturn(Optional.empty());
        when(addresses.selected(CUSTOMER)).thenReturn(Optional.empty());

        mvc.perform(get("/api/v1/customer/cart").principal(account(AccountType.CUSTOMER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lines").isEmpty())
                .andExpect(jsonPath("$.stacks").isEmpty())
                .andExpect(jsonPath("$.unfulfillableItems").isEmpty())
                .andExpect(jsonPath("$.selectionSource").value("recommended"))
                .andExpect(jsonPath("$.notice").value("Select a delivery address"))
                .andExpect(jsonPath("$.checkoutAllowed").value(false))
                .andExpect(jsonPath("$.checkoutBlockers").isArray());
    }

    @Test
    void aDisabledPaymentMethodIsRejected() throws Exception {
        when(carts.find(CUSTOMER)).thenReturn(Optional.empty());
        when(addresses.selected(CUSTOMER)).thenReturn(Optional.empty());

        mvc.perform(put("/api/v1/customer/cart/payment-method")
                        .principal(account(AccountType.CUSTOMER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"CARD\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value("PAYMENT_METHOD_DISABLED"));
    }

    @Test
    void anUnknownPaymentMethodIsRejected() throws Exception {
        when(carts.find(CUSTOMER)).thenReturn(Optional.empty());
        when(addresses.selected(CUSTOMER)).thenReturn(Optional.empty());

        mvc.perform(put("/api/v1/customer/cart/payment-method")
                        .principal(account(AccountType.CUSTOMER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"WALLET\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Payment method is not recognised"));
    }

    @Test
    void paymentMethodsListCodEnabledAndOthersComingSoon() throws Exception {
        when(carts.find(CUSTOMER)).thenReturn(Optional.empty());
        when(addresses.selected(CUSTOMER)).thenReturn(Optional.empty());

        mvc.perform(get("/api/v1/customer/cart").principal(account(AccountType.CUSTOMER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paymentMethods[0].type").value("COD"))
                .andExpect(jsonPath("$.paymentMethods[0].enabled").value(true))
                .andExpect(jsonPath("$.paymentMethods[1].type").value("CARD"))
                .andExpect(jsonPath("$.paymentMethods[1].enabled").value(false))
                .andExpect(jsonPath("$.paymentMethods[1].reason").value("COMING_SOON"))
                .andExpect(jsonPath("$.paymentMethods[2].type").value("UPI"))
                .andExpect(jsonPath("$.paymentMethods[2].enabled").value(false))
                .andExpect(jsonPath("$.deliveryTypes[0].type").value("STANDARD"))
                .andExpect(jsonPath("$.deliveryTypes[0].fee").value("0.00"))
                .andExpect(jsonPath("$.deliveryTypes[1].type").value("INSTANT"))
                .andExpect(jsonPath("$.deliveryTypes[1].fee").value("25.00"))
                .andExpect(jsonPath("$.totals.currency").value("INR"))
                .andExpect(jsonPath("$.totals.instantFee").value("0.00"));
    }

    @Test
    void anUnknownDeliveryTypeIsRejected() throws Exception {
        when(carts.find(CUSTOMER)).thenReturn(Optional.empty());
        when(addresses.selected(CUSTOMER)).thenReturn(Optional.empty());

        mvc.perform(put("/api/v1/customer/cart/delivery-type")
                        .principal(account(AccountType.CUSTOMER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"EXPRESS\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Delivery type is not recognised"));
    }

    private static AccountAuthentication account(AccountType type) {
        AccountPrincipal principal = new AccountPrincipal(
                CUSTOMER,
                "+919845012345",
                type,
                "Priya",
                false,
                type == AccountType.PHARMACY ? UUID.randomUUID() : null,
                type == AccountType.PHARMACY ? PharmacyRole.OWNER : null,
                type == AccountType.PHARMACY ? VerificationStatus.APPROVED : null,
                null,
                null,
                Set.of(),
                Set.of(),
                true,
                null);
        return new AccountAuthentication(principal);
    }
}
