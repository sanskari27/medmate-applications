package in.medmate.pharmacy_server.identity.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import in.medmate.pharmacy_server.identity.session.AccessTokens;
import in.medmate.pharmacy_server.identity.session.AccountDirectory;
import jakarta.servlet.FilterChain;
import java.time.Clock;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class JwtFilterTest {

    @Test
    void anUnusableAccessTokenDoesNotBlockCredentialExchange() throws Exception {
        JwtFilter filter = filterThatRejectsEveryToken();
        for (String path :
                new String[] {"/auth/refresh", "/auth/sign-out", "/auth/otp/send", "/auth/otp/verify", "/auth/pin"}) {
            MockHttpServletResponse response = new MockHttpServletResponse();
            AtomicBoolean continued = new AtomicBoolean();
            filter.doFilter(post(path), response, continued(continued));
            assertThat(continued).as(path).isTrue();
            assertThat(response.getStatus()).as(path).isNotEqualTo(HttpStatus.UNAUTHORIZED.value());
        }
    }

    @Test
    void anUnusableAccessTokenStillRejectsProtectedCalls() throws Exception {
        JwtFilter filter = filterThatRejectsEveryToken();
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicBoolean continued = new AtomicBoolean();
        filter.doFilter(post("/api/v1/rider/orders"), response, continued(continued));
        assertThat(continued).isFalse();
        assertThat(response.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED.value());
        assertThat(response.getContentAsString()).contains("Session was not accepted");
    }

    private static JwtFilter filterThatRejectsEveryToken() {
        AccessTokens tokens = mock(AccessTokens.class);
        when(tokens.parse(any(), any())).thenReturn(null);
        return new JwtFilter(tokens, mock(AccountDirectory.class), Clock.systemUTC());
    }

    private static MockHttpServletRequest post(String path) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", path);
        request.addHeader("Authorization", "Bearer expired");
        return request;
    }

    private static FilterChain continued(AtomicBoolean flag) {
        return (request, response) -> flag.set(true);
    }
}
