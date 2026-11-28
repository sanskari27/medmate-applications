package in.medmate.pharmacy_server.coupons.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import in.medmate.pharmacy_server.coupons.CouponRules;
import in.medmate.pharmacy_server.coupons.store.CouponStore;
import in.medmate.pharmacy_server.identity.access.AccountAuthentication;
import in.medmate.pharmacy_server.identity.access.AccountPrincipal;
import in.medmate.pharmacy_server.identity.access.AccountType;
import in.medmate.pharmacy_server.identity.access.PharmacyRole;
import in.medmate.pharmacy_server.identity.access.VerificationStatus;
import in.medmate.pharmacy_server.identity.config.MedmateIdentityProperties;
import in.medmate.pharmacy_server.identity.documents.DocumentStore;
import in.medmate.pharmacy_server.shared.error.ApiExceptionHandler;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class PharmacyCouponControllerTest {

    private static final Instant NOW = Instant.parse("2026-11-27T12:00:00Z");
    private static final UUID PHARMACY = UUID.fromString("00000000-0000-4000-8000-000000000010");
    private static final UUID COUPON = UUID.fromString("00000000-0000-4000-8000-0000000000d1");
    private static final String JSON =
            """
            {"code":"welcome10","title":"Welcome offer","discountType":"pct","discountValue":10,"pharmacyScope":"all","pharmacyIds":[]}
            """;

    private final CouponStore store = Mockito.mock(CouponStore.class);
    private final DocumentStore documents = Mockito.mock(DocumentStore.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new CouponController(new CouponService(
                    store,
                    documents,
                    new MedmateIdentityProperties(null, null, null, null, null),
                    Clock.fixed(NOW, ZoneOffset.UTC))))
            .setControllerAdvice(new ApiExceptionHandler())
            .build();

    @Test
    void staffNeedOfferPermissions() throws Exception {
        mvc.perform(get("/pharmacy/coupons").principal(staff("offers:create")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail").value("Coupons cannot be read"));
        verify(store, never()).ownedBy(any());

        mvc.perform(multipart("/pharmacy/coupons")
                        .file(couponPart())
                        .file(banner())
                        .principal(staff("offers:read")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail").value("Coupons cannot be created"));
        verify(store, never()).insert(any(), any(), any(), any(), any(), any());
    }

    @Test
    void anOwnerCreatesACouponLockedToTheirPharmacy() throws Exception {
        when(store.pharmaciesExist(List.of(PHARMACY))).thenReturn(true);
        when(documents.url(any())).thenReturn("https://files.example/banner.png");
        when(store.insert(any(), any(), any(), eq("image/png"), eq(NOW), eq(PHARMACY)))
                .thenReturn(owned(true));

        mvc.perform(multipart("/pharmacy/coupons")
                        .file(couponPart())
                        .file(banner())
                        .principal(owner()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.coupon.code").value("WELCOME10"))
                .andExpect(jsonPath("$.coupon.banner.url").value("https://files.example/banner.png"));

        ArgumentCaptor<CouponRules.Draft> draft = ArgumentCaptor.forClass(CouponRules.Draft.class);
        verify(store).insert(any(), draft.capture(), any(), eq("image/png"), eq(NOW), eq(PHARMACY));
        assertThat(draft.getValue().pharmacyScope()).isEqualTo("selected");
        assertThat(draft.getValue().pharmacyIds()).containsExactly(PHARMACY);
    }

    @Test
    void aPharmacyListsAndUpdatesOnlyItsOwnCoupons() throws Exception {
        when(store.ownedBy(PHARMACY)).thenReturn(List.of(owned(true)));
        when(documents.url(any())).thenReturn("https://files.example/banner.png");
        mvc.perform(get("/pharmacy/coupons").principal(staff("offers:read")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.coupons[0].id").value(COUPON.toString()))
                .andExpect(jsonPath("$.coupons[0].code").value("WELCOME10"));

        when(store.findOwned(PHARMACY, COUPON)).thenReturn(Optional.empty());
        mvc.perform(put(couponPart()).principal(staff("offers:update")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Coupon was not found"));

        when(store.findOwned(PHARMACY, COUPON)).thenReturn(Optional.of(owned(true)));
        when(store.pharmacyIds(COUPON)).thenReturn(List.of(PHARMACY));
        when(store.update(eq(COUPON), any(), any(), eq("image/png"), eq(NOW))).thenReturn(Optional.of(owned(false)));
        mvc.perform(put(paused()).principal(staff("offers:update")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.coupon.active").value(false));
    }

    private static MockMultipartHttpServletRequestBuilder put(MockMultipartFile coupon) {
        MockMultipartHttpServletRequestBuilder request = multipart("/pharmacy/coupons/" + COUPON);
        request.with(builder -> {
            builder.setMethod("PUT");
            return builder;
        });
        return request.file(coupon);
    }

    private static MockMultipartFile couponPart() {
        return new MockMultipartFile("coupon", "coupon.json", "application/json", JSON.getBytes());
    }

    private static MockMultipartFile paused() {
        String json =
                """
                {"code":"WELCOME10","title":"Welcome offer","discountType":"pct","discountValue":10,"active":false}
                """;
        return new MockMultipartFile("coupon", "coupon.json", "application/json", json.getBytes());
    }

    private static MockMultipartFile banner() {
        return new MockMultipartFile("banner", "banner.png", "image/png", new byte[] {1, 2, 3});
    }

    private static CouponStore.CouponRow owned(boolean active) {
        return new CouponStore.CouponRow(
                COUPON,
                "WELCOME10",
                "Welcome offer",
                "pct",
                new BigDecimal("10.00"),
                null,
                null,
                null,
                null,
                null,
                null,
                "selected",
                active,
                "app-uploads/medmate-server/coupon-banners/" + COUPON,
                "image/png",
                NOW,
                NOW,
                0,
                1,
                PHARMACY);
    }

    private static AccountAuthentication owner() {
        return principal(PharmacyRole.OWNER, Set.of());
    }

    private static AccountAuthentication staff(String... keys) {
        return principal(PharmacyRole.STAFF, Set.of(keys));
    }

    private static AccountAuthentication principal(PharmacyRole role, Set<String> permissions) {
        return new AccountAuthentication(new AccountPrincipal(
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
                permissions,
                true,
                null));
    }
}
