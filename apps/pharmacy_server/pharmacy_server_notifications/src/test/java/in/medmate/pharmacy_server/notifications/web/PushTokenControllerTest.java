package in.medmate.pharmacy_server.notifications.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import in.medmate.pharmacy_server.identity.access.AccountAuthentication;
import in.medmate.pharmacy_server.identity.access.AccountPrincipal;
import in.medmate.pharmacy_server.identity.access.AccountType;
import in.medmate.pharmacy_server.shared.error.ApiExceptionHandler;
import in.medmate.pharmacy_server.shared.error.ApiProblem;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class PushTokenControllerTest {

    private final PushTokenService tokens = Mockito.mock(PushTokenService.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new PushTokenController(tokens))
            .setControllerAdvice(new ApiExceptionHandler())
            .build();

    @Test
    void customerSavesAndDeletesAToken() throws Exception {
        String body = "{\"token\":\"abcdefghijklmnopqrstuvwxyz\",\"platform\":\"ANDROID\"}";
        mvc.perform(put("/api/v1/customer/push-token")
                        .principal(principal(AccountType.CUSTOMER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isNoContent());
        mvc.perform(delete("/api/v1/customer/push-token")
                        .principal(principal(AccountType.CUSTOMER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isNoContent());
        verify(tokens).save(any(), eq(AccountType.CUSTOMER), any());
        verify(tokens).delete(any(), eq(AccountType.CUSTOMER), any());
    }

    @Test
    void riderRouteRejectsACustomer() throws Exception {
        doThrow(new ApiProblem(HttpStatus.FORBIDDEN, "Forbidden", "This action is not allowed."))
                .when(tokens)
                .save(any(), eq(AccountType.RIDER), any());
        mvc.perform(put("/api/v1/rider/push-token")
                        .principal(principal(AccountType.CUSTOMER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"abcdefghijklmnopqrstuvwxyz\",\"platform\":\"IOS\"}"))
                .andExpect(status().isForbidden());
    }

    private static AccountAuthentication principal(AccountType type) {
        AccountPrincipal account = new AccountPrincipal(
                UUID.randomUUID(),
                "919800000099",
                type,
                "Ada",
                false,
                null,
                null,
                null,
                null,
                null,
                Set.of(),
                Set.of(),
                true,
                null);
        return new AccountAuthentication(account);
    }
}
