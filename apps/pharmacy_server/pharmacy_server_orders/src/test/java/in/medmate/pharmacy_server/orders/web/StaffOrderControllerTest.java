package in.medmate.pharmacy_server.orders.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import in.medmate.pharmacy_server.billing.web.OnlineInvoiceService;
import in.medmate.pharmacy_server.identity.access.AccountAuthentication;
import in.medmate.pharmacy_server.identity.access.AccountPrincipal;
import in.medmate.pharmacy_server.identity.access.AccountType;
import in.medmate.pharmacy_server.identity.access.StaffSubtype;
import in.medmate.pharmacy_server.identity.documents.DocumentStore;
import in.medmate.pharmacy_server.orders.store.OrderOfferStore;
import in.medmate.pharmacy_server.orders.store.OrderStore;
import in.medmate.pharmacy_server.shared.error.ApiExceptionHandler;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class StaffOrderControllerTest {

    private static final UUID ORDER = UUID.fromString("00000000-0000-4000-8000-0000000000aa");
    private static final UUID RIDER = UUID.fromString("00000000-0000-4000-8000-0000000000bb");
    private static final UUID CUSTOMER = UUID.fromString("00000000-0000-4000-8000-0000000000cc");
    private static final Instant NOW = Instant.parse("2026-03-01T12:00:00Z");

    private final OrderStore store = Mockito.mock(OrderStore.class);
    private final OrderService customerOrders = Mockito.mock(OrderService.class);
    private final DocumentStore documents = Mockito.mock(DocumentStore.class);
    private final OnlineInvoiceService invoices = Mockito.mock(OnlineInvoiceService.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new StaffOrderController(new StaffOrderService(
                    store,
                    customerOrders,
                    documents,
                    invoices,
                    Mockito.mock(OrderOfferStore.class),
                    Mockito.mock(DispatchSettings.class),
                    Clock.fixed(NOW, java.time.ZoneOffset.UTC),
                    Mockito.mock(org.springframework.context.ApplicationEventPublisher.class))))
            .setControllerAdvice(new ApiExceptionHandler())
            .build();

    @Test
    void adminOrdersPassesPagedFilters() throws Exception {
        OrderStore.AdminSummaryRow row = summaryRow();
        when(store.countForAdmin(any())).thenReturn(1L);
        when(store.listForAdmin(any(), eq(10), eq(10))).thenReturn(List.of(row));
        when(store.statusCountsForAdmin(any())).thenReturn(Map.of("DELIVERED", 1L));

        mvc.perform(get("/api/v1/admin/orders")
                        .principal(admin())
                        .param("page", "2")
                        .param("size", "10")
                        .param("q", "ada")
                        .param("status", "DELIVERED")
                        .param("paymentStatus", "PAID")
                        .param("paymentMethod", "UPI")
                        .param("deliveryType", "INSTANT")
                        .param("prescription", "required")
                        .param("from", "2026-01-01T00:00:00Z")
                        .param("to", "2026-01-31T23:59:59Z")
                        .param("sort", "payable"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(2))
                .andExpect(jsonPath("$.size").value(10))
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.orders[0].id").value(ORDER.toString()))
                .andExpect(jsonPath("$.orders[0].customerPhone").value("919800000000"))
                .andExpect(jsonPath("$.counts.DELIVERED").value(1));

        verify(store).listForAdmin(any(), eq(10), eq(10));
        verify(store).countForAdmin(any());
    }

    @Test
    void adminOrdersRejectsInvalidPage() throws Exception {
        mvc.perform(get("/api/v1/admin/orders").principal(admin()).param("page", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Page is not valid"));
    }

    @Test
    void adminOrdersRejectsUnknownStatus() throws Exception {
        mvc.perform(get("/api/v1/admin/orders").principal(admin()).param("status", "nope"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Status filter is not recognised"));
    }

    @Test
    void adminOrderReadReturnsDetailWithoutPaymentSession() throws Exception {
        OrderStore.OrderRow orderRow = orderRow();
        when(store.find(ORDER)).thenReturn(Optional.of(orderRow));
        when(customerOrders.read(eq(ORDER), eq(orderRow))).thenReturn(orderWithSession());
        when(store.customer(RIDER)).thenReturn(Optional.of(new OrderStore.CustomerRef(RIDER, "919800000001", "Ria")));
        when(store.billsForOrder(ORDER))
                .thenReturn(List.of(new OrderStore.LinkedBillRow(
                        UUID.fromString("00000000-0000-4000-8000-0000000000dd"),
                        "ONL-1",
                        new BigDecimal("90.00"),
                        Instant.parse("2026-03-01T11:00:00Z"))));

        mvc.perform(get("/api/v1/admin/orders/{orderId}", ORDER).principal(support()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.order.id").value(ORDER.toString()))
                .andExpect(jsonPath("$.rider.phone").value("919800000001"))
                .andExpect(jsonPath("$.bills[0].number").value("ONL-1"))
                .andExpect(jsonPath("$.order.payment.sessionId").doesNotExist());
    }

    @Test
    void adminOrderIncludesTheSealedParcelPhoto() throws Exception {
        OrderStore.OrderRow orderRow = orderRow();
        when(store.find(ORDER)).thenReturn(Optional.of(orderRow));
        when(customerOrders.read(eq(ORDER), eq(orderRow))).thenReturn(orderWithSession());
        when(store.parcelPhoto(ORDER))
                .thenReturn(Optional.of(new OrderStore.ParcelPhoto("orders/key", "image/jpeg", "parcel.jpg")));

        mvc.perform(get("/api/v1/admin/orders/{orderId}", ORDER).principal(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.parcelPhoto.fileName").value("parcel.jpg"))
                .andExpect(jsonPath("$.parcelPhoto.contentType").value("image/jpeg"));
    }

    @Test
    void adminParcelPhotoReturnsBytesOrNotFound() throws Exception {
        mvc.perform(get("/api/v1/admin/orders/{orderId}/parcel-photo", ORDER).principal(support()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Sealed parcel photo was not found"));

        when(store.parcelPhoto(ORDER))
                .thenReturn(Optional.of(new OrderStore.ParcelPhoto("orders/key", "image/jpeg", "parcel.jpg")));
        when(documents.get("orders/key")).thenReturn(Optional.empty());
        mvc.perform(get("/api/v1/admin/orders/{orderId}/parcel-photo", ORDER).principal(admin()))
                .andExpect(status().isNotFound());

        when(documents.get("orders/key"))
                .thenReturn(Optional.of(new DocumentStore.Stored("image/jpeg", new byte[] {9, 8})));
        mvc.perform(get("/api/v1/admin/orders/{orderId}/parcel-photo", ORDER).principal(support()))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/jpeg"))
                .andExpect(content().bytes(new byte[] {9, 8}));

        mvc.perform(get("/api/v1/admin/orders/{orderId}/parcel-photo", ORDER).principal(compliance()))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminOrderReadSurfacesNotFound() throws Exception {
        when(store.find(ORDER)).thenReturn(Optional.empty());

        mvc.perform(get("/api/v1/admin/orders/{orderId}", ORDER).principal(admin()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Order was not found"));
    }

    @Test
    void adminOrdersForbiddenForCompliance() throws Exception {
        mvc.perform(get("/api/v1/admin/orders").principal(compliance())).andExpect(status().isForbidden());
        verify(store, Mockito.never()).countForAdmin(any());
        verify(store, Mockito.never()).listForAdmin(any(), anyInt(), anyInt());
    }

    private static OrderStore.AdminSummaryRow summaryRow() {
        return new OrderStore.AdminSummaryRow(
                ORDER,
                "DELIVERED",
                null,
                Instant.parse("2026-03-01T10:00:00Z"),
                NOW,
                "919800000000",
                "Ada",
                "Bengaluru",
                "560001",
                List.of("Care Pharmacy"),
                2,
                true,
                "INSTANT",
                "UPI",
                "PAID",
                "SAVE10",
                true,
                new BigDecimal("100.00"),
                new BigDecimal("10.00"),
                new BigDecimal("90.00"),
                "INR");
    }

    private static OrderStore.OrderRow orderRow() {
        return new OrderStore.OrderRow(
                ORDER,
                CUSTOMER,
                null,
                "UPI",
                "INSTANT",
                "SAVE10",
                null,
                "DELIVERED",
                null,
                RIDER,
                "INR",
                new BigDecimal("100.00"),
                BigDecimal.ZERO,
                new BigDecimal("10.00"),
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                new BigDecimal("90.00"),
                Instant.parse("2026-03-01T10:00:00Z"),
                NOW,
                "PAID",
                "cf-1",
                "session-secret",
                null,
                "4821",
                null);
    }

    private static OrderViews.Order orderWithSession() {
        return new OrderViews.Order(
                ORDER,
                "DELIVERED",
                null,
                RIDER,
                "UPI",
                "INSTANT",
                "SAVE10",
                null,
                null,
                null,
                List.of(),
                List.of(),
                null,
                null,
                null,
                null,
                new OrderViews.Customer(CUSTOMER, "919800000000", "Ada"),
                "INR",
                "100.00",
                "0.00",
                "10.00",
                "0.00",
                "0.00",
                "0.00",
                "0.00",
                "0.00",
                "90.00",
                Instant.parse("2026-03-01T10:00:00Z"),
                NOW,
                List.of(),
                new OrderViews.Payment("cashfree", "PAID", "sandbox", "cf-1", "session-secret"),
                List.of(),
                "4821",
                null,
                null,
                null);
    }

    private static AccountAuthentication admin() {
        return principal(AccountType.ADMIN, Set.of());
    }

    private static AccountAuthentication support() {
        return principal(AccountType.STAFF, Set.of(StaffSubtype.SUPPORT));
    }

    private static AccountAuthentication compliance() {
        return principal(AccountType.STAFF, Set.of(StaffSubtype.COMPLIANCE));
    }

    private static AccountAuthentication principal(AccountType type, Set<StaffSubtype> subtypes) {
        AccountPrincipal account = new AccountPrincipal(
                UUID.randomUUID(),
                "919800000099",
                type,
                "Ops",
                false,
                null,
                null,
                null,
                null,
                null,
                subtypes,
                Set.of(),
                true,
                null);
        return new AccountAuthentication(account);
    }
}
