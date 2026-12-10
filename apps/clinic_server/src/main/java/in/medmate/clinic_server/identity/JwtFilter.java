package in.medmate.clinic_server.identity;

import in.medmate.clinic_server.shared.ProblemResponses;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Clock;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

public class JwtFilter extends OncePerRequestFilter {

    private final AccessTokens tokens;
    private final AccountDirectory directory;
    private final Clock clock;

    public JwtFilter(AccessTokens tokens, AccountDirectory directory, Clock clock) {
        this.tokens = tokens;
        this.directory = directory;
        this.clock = clock;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (request.getRequestURI().equals("/auth/admin-bootstrap")) {
            chain.doFilter(request, response);
            return;
        }
        String header = request.getHeader("Authorization");
        if (header == null || !header.startsWith("Bearer ")) {
            chain.doFilter(request, response);
            return;
        }
        UUID accountId = tokens.parse(header.substring("Bearer ".length()).trim(), clock.instant());
        if (accountId == null) {
            if (anonymousCredential(request)) {
                chain.doFilter(request, response);
                return;
            }
            ProblemResponses.write(
                    request, response, HttpStatus.UNAUTHORIZED, "Unauthorized", "Session was not accepted");
            return;
        }
        AccountPrincipal principal = directory.load(accountId);
        if (principal == null || principal.disabled()) {
            ProblemResponses.write(
                    request, response, HttpStatus.UNAUTHORIZED, "Unauthorized", "Session was not accepted");
            return;
        }
        SecurityContextHolder.getContext().setAuthentication(new AccountAuthentication(principal));
        chain.doFilter(request, response);
    }

    private static boolean anonymousCredential(HttpServletRequest request) {
        return isPost(request, "/auth/refresh")
                || isPost(request, "/auth/sign-out")
                || isPost(request, "/auth/otp/send")
                || isPost(request, "/auth/otp/verify")
                || isPost(request, "/auth/pin");
    }

    private static boolean isPost(HttpServletRequest request, String path) {
        return "POST".equals(request.getMethod()) && path.equals(request.getRequestURI());
    }
}
