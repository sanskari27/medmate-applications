package in.medmate.pharmacy_server.riders.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import in.medmate.pharmacy_server.identity.access.AccountAuthentication;
import in.medmate.pharmacy_server.identity.access.AccountPrincipal;
import in.medmate.pharmacy_server.identity.access.AccountType;
import in.medmate.pharmacy_server.riders.RiderRules;
import in.medmate.pharmacy_server.riders.store.RiderStore;
import in.medmate.pharmacy_server.riders.store.RiderWalletStore;
import in.medmate.pharmacy_server.shared.error.ApiExceptionHandler;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class RiderWalletControllerTest {

    private static final Instant NOW = Instant.parse("2026-12-08T03:00:00Z");
    private static final UUID RIDER = UUID.fromString("00000000-0000-4000-8000-0000000000bb");
    private static final UUID ORDER = UUID.fromString("00000000-0000-4000-8000-0000000000aa");
    private static final UUID ENTRY = UUID.fromString("00000000-0000-4000-8000-0000000000d1");

    private final RiderWalletStore store = Mockito.mock(RiderWalletStore.class);
    private final RiderStore riders = Mockito.mock(RiderStore.class);
    private final RiderWalletService wallets = new RiderWalletService(store, riders, Clock.fixed(NOW, ZoneOffset.UTC));
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new RiderWalletController(wallets))
            .setControllerAdvice(new ApiExceptionHandler())
            .build();

    @Test
    void guestsAndCustomersCannotOpenARiderWallet() throws Exception {
        mvc.perform(get("/api/v1/rider/wallet"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Sign in is required"));
        mvc.perform(get("/api/v1/rider/wallet").principal(account(AccountType.CUSTOMER)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail").value("Rider access is required"));
        verify(store, never()).ensure(any(), any());
    }

    @Test
    void aRiderOpensAnEmptyWalletAndReadsEarnings() throws Exception {
        when(store.find(RIDER)).thenReturn(Optional.of(new RiderWalletStore.WalletRow(RIDER, 35, NOW)));
        when(store.list(RIDER)).thenReturn(List.of(new RiderWalletStore.EntryRow(ENTRY, 35, "earn", ORDER, null, NOW)));

        mvc.perform(get("/api/v1/rider/wallet").principal(rider()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(35));
        mvc.perform(get("/api/v1/rider/wallet/entries").principal(rider()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.entries[0].amount").value(35))
                .andExpect(jsonPath("$.entries[0].kind").value("earn"))
                .andExpect(jsonPath("$.entries[0].orderId").value(ORDER.toString()));
    }

    @Test
    void deliveryCreditsTheWalletOnce() {
        when(store.insertEarn(any(), eq(RIDER), eq(35), eq(ORDER), eq(NOW))).thenReturn(true, false);

        wallets.creditEarn(RIDER, ORDER, 35);
        wallets.creditEarn(RIDER, ORDER, 35);

        verify(store).addBalance(RIDER, 35);
        verify(store, times(2)).lock(RIDER);
    }

    @Test
    void cashoutDebitsTheSavedBankAccount() throws Exception {
        RiderStore.ProfileRow profile = Mockito.mock(RiderStore.ProfileRow.class);
        when(profile.onboarding())
                .thenReturn(new RiderRules.Onboarding(
                        null, null, null, true, "bank", "Ria", "123456789012", "HDFC0001234", null, true));
        when(riders.find(RIDER)).thenReturn(Optional.of(profile));
        when(store.lock(RIDER)).thenReturn(35);

        mvc.perform(post("/api/v1/rider/wallet/cashout")
                        .principal(rider())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":20}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.amount").value(20))
                .andExpect(jsonPath("$.balance").value(15))
                .andExpect(jsonPath("$.status").value("requested"))
                .andExpect(jsonPath("$.payoutKind").value("bank"))
                .andExpect(jsonPath("$.accountNumber").value("123456789012"))
                .andExpect(jsonPath("$.upiId").value(org.hamcrest.Matchers.nullValue()));

        verify(store)
                .insertCashout(
                        any(),
                        eq(RIDER),
                        eq(20),
                        eq("bank"),
                        eq("Ria"),
                        eq("123456789012"),
                        eq("HDFC0001234"),
                        eq(null),
                        eq(NOW));
        verify(store).insertCashoutEntry(any(), eq(RIDER), eq(-20), any(), eq(NOW));
        verify(store).addBalance(RIDER, -20);
    }

    @Test
    void cashoutRefusesAMissingPayoutAccountAndAnOverdraw() throws Exception {
        when(riders.find(RIDER)).thenReturn(Optional.empty());
        mvc.perform(post("/api/v1/rider/wallet/cashout")
                        .principal(rider())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Save a confirmed bank account or UPI id before cashing out"));
        verify(store, never()).addBalance(any(), anyInt());

        RiderStore.ProfileRow profile = Mockito.mock(RiderStore.ProfileRow.class);
        when(profile.onboarding())
                .thenReturn(
                        new RiderRules.Onboarding(null, null, null, true, "upi", null, null, null, "ria@okhdfc", true));
        when(riders.find(RIDER)).thenReturn(Optional.of(profile));
        when(store.lock(RIDER)).thenReturn(10);
        mvc.perform(post("/api/v1/rider/wallet/cashout")
                        .principal(rider())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":11}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Amount is more than the wallet balance"));
    }

    private static AccountAuthentication rider() {
        return account(AccountType.RIDER);
    }

    private static AccountAuthentication account(AccountType type) {
        return new AccountAuthentication(new AccountPrincipal(
                RIDER,
                "919800000001",
                type,
                "Ria",
                false,
                null,
                null,
                null,
                null,
                null,
                Set.of(),
                Set.of(),
                true,
                null));
    }
}
