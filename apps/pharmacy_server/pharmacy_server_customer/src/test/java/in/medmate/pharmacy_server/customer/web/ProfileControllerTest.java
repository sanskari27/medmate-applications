package in.medmate.pharmacy_server.customer.web;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import in.medmate.pharmacy_server.customer.store.ProfileStore;
import in.medmate.pharmacy_server.identity.access.AccountAuthentication;
import in.medmate.pharmacy_server.identity.access.AccountPrincipal;
import in.medmate.pharmacy_server.identity.access.AccountType;
import in.medmate.pharmacy_server.identity.access.PharmacyRole;
import in.medmate.pharmacy_server.identity.access.VerificationStatus;
import in.medmate.pharmacy_server.identity.store.IdentityStore;
import in.medmate.pharmacy_server.shared.error.ApiExceptionHandler;
import in.medmate.pharmacy_server.shared.error.ApiProblem;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class ProfileControllerTest {

    private static final Instant NOW = Instant.parse("2026-11-29T03:00:00Z");
    private static final UUID CUSTOMER = UUID.fromString("00000000-0000-4000-8000-0000000000aa");

    private final ProfileStore store = Mockito.mock(ProfileStore.class);
    private final IdentityStore accounts = Mockito.mock(IdentityStore.class);
    private final ProfileService service = new ProfileService(store, accounts, Clock.fixed(NOW, ZoneOffset.UTC));
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new ProfileController(service))
            .setControllerAdvice(new ApiExceptionHandler())
            .build();

    @Test
    void guestsAndOtherAccountsCannotReadAProfile() throws Exception {
        mvc.perform(get("/api/v1/customer/profile")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/customer/profile").principal(account(AccountType.PHARMACY, false)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/customer/profile").principal(account(AccountType.CUSTOMER, true)))
                .andExpect(status().isForbidden());
        assertThatThrownBy(() -> service.read(null)).isInstanceOf(ApiProblem.class);
        verify(store, never()).find(any());
    }

    @Test
    void aCustomerReadsAnEmptyProfileThenSavesIt() throws Exception {
        when(accounts.findAccount(CUSTOMER)).thenReturn(Optional.of(accountRow("Priya")));
        mvc.perform(get("/api/v1/customer/profile").principal(customer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value("Priya"))
                .andExpect(jsonPath("$.allergies").isEmpty());

        when(accounts.findAccount(CUSTOMER)).thenReturn(Optional.empty());
        mvc.perform(get("/api/v1/customer/profile").principal(customer())).andExpect(status().isNotFound());

        when(accounts.findAccount(CUSTOMER)).thenReturn(Optional.of(accountRow(null)));
        when(store.find(CUSTOMER))
                .thenReturn(Optional.of(new ProfileStore.ProfileRow(
                        "priya@example.com",
                        LocalDate.of(1992, 3, 12),
                        "female",
                        "B+",
                        "none",
                        "ibuprofen",
                        "Rahul",
                        "+919845012345")));
        mvc.perform(put("/api/v1/customer/profile")
                        .principal(customer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(sheet()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value("Priya Sharma"))
                .andExpect(jsonPath("$.email").value("priya@example.com"))
                .andExpect(jsonPath("$.birthday").value("1992-03-12"))
                .andExpect(jsonPath("$.bloodGroup").value("B+"))
                .andExpect(jsonPath("$.emergencyPhone").value("+919845012345"));
        verify(accounts).updateDisplayName(CUSTOMER, "Priya Sharma");
        verify(store).save(eq(CUSTOMER), any(), eq(NOW));
    }

    @Test
    void aBadProfileIsRejectedAndAMissingAccountCannotBeSavedOrDeleted() throws Exception {
        when(accounts.findAccount(CUSTOMER)).thenReturn(Optional.of(accountRow("Priya")));
        mvc.perform(put("/api/v1/customer/profile")
                        .principal(customer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"displayName\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Full name is required"));

        when(accounts.findAccount(CUSTOMER)).thenReturn(Optional.empty());
        mvc.perform(put("/api/v1/customer/profile")
                        .principal(customer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(sheet()))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/customer/profile/delete").principal(customer()))
                .andExpect(status().isNotFound());
        verify(store, never()).delete(any());
    }

    @Test
    void deleteDisablesTheAccountAndPartnerInterestIsStored() throws Exception {
        when(accounts.findAccount(CUSTOMER)).thenReturn(Optional.of(accountRow("Priya")));
        mvc.perform(post("/api/v1/customer/profile/delete").principal(customer()))
                .andExpect(status().isOk());
        verify(store).delete(CUSTOMER);
        verify(accounts).setDisabled(CUSTOMER, true);

        mvc.perform(post("/api/v1/customer/partner-interest")
                        .principal(customer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pharmacyName\":\"HealthFirst\",\"area\":\"Jayanagar\",\"phone\":\"9845012345\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").isNotEmpty());
        verify(store)
                .insertInterest(any(), eq(CUSTOMER), eq("HealthFirst"), eq("Jayanagar"), eq("+919845012345"), eq(NOW));

        mvc.perform(post("/api/v1/customer/partner-interest")
                        .principal(customer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Pharmacy name is required"));
    }

    @Test
    void aCustomerReadsBlankPrivacyThenSavesConsents() throws Exception {
        when(accounts.findAccount(CUSTOMER)).thenReturn(Optional.of(accountRow("Priya")));
        when(store.findPrivacy(CUSTOMER)).thenReturn(Optional.empty());
        mvc.perform(get("/api/v1/customer/privacy")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/customer/privacy").principal(account(AccountType.PHARMACY, false)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/customer/privacy").principal(customer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.permissions.location").value(false))
                .andExpect(jsonPath("$.consents.offers").value(false));

        when(store.findPrivacy(CUSTOMER))
                .thenReturn(Optional.of(new ProfileStore.PrivacyRow(true, false, true, true, false, true, false)));
        mvc.perform(put("/api/v1/customer/privacy")
                        .principal(customer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(privacy()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.permissions.location").value(true))
                .andExpect(jsonPath("$.permissions.camera").value(true))
                .andExpect(jsonPath("$.consents.health").value(true))
                .andExpect(jsonPath("$.consents.offers").value(true))
                .andExpect(jsonPath("$.consents.payments").value(false));
        verify(store).savePrivacy(eq(CUSTOMER), any(), eq(NOW));

        mvc.perform(put("/api/v1/customer/privacy")
                        .principal(customer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"permissions\":{},\"consents\":{}}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Privacy settings are required"));

        when(accounts.findAccount(CUSTOMER)).thenReturn(Optional.empty());
        mvc.perform(get("/api/v1/customer/privacy").principal(customer())).andExpect(status().isNotFound());
        mvc.perform(put("/api/v1/customer/privacy")
                        .principal(customer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(privacy()))
                .andExpect(status().isNotFound());

        when(accounts.findAccount(CUSTOMER)).thenReturn(Optional.of(accountRow("Priya")));
        when(store.findPrivacy(CUSTOMER)).thenReturn(Optional.empty());
        mvc.perform(put("/api/v1/customer/privacy")
                        .principal(customer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(privacy()))
                .andExpect(status().isNotFound());
    }

    private static String privacy() {
        return """
                {"permissions":{"location":true,"notifications":false,"camera":true},
                "consents":{"health":true,"usage":false,"offers":true,"payments":false}}
                """;
    }

    private static String sheet() {
        return """
                {"displayName":"Priya Sharma","email":"priya@example.com","birthday":"1992-03-12",
                "gender":"female","bloodGroup":"B+","allergies":["none"],"allergyNote":"ibuprofen",
                "emergencyName":"Rahul","emergencyPhone":"9845012345"}
                """;
    }

    private static IdentityStore.AccountRow accountRow(String name) {
        return new IdentityStore.AccountRow(CUSTOMER, "+919845012345", AccountType.CUSTOMER, name, false);
    }

    private static AccountAuthentication customer() {
        return account(AccountType.CUSTOMER, false);
    }

    private static AccountAuthentication account(AccountType type, boolean disabled) {
        AccountPrincipal principal = new AccountPrincipal(
                CUSTOMER,
                "+919845012345",
                type,
                "Priya",
                disabled,
                null,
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
