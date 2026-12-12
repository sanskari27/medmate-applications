package in.medmate.clinic_server.identity;

import in.medmate.clinic_server.shared.ProblemResponses;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Clock;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

public class JwtFilter extends OncePerRequestFilter {

    private static final Set<String> PUBLIC_POSTS = Set.of(
            "/auth/signup/otp",
            "/auth/signup/verify",
            "/auth/login/otp",
            "/auth/login/verify",
            "/auth/login/pin",
            "/auth/refresh",
            "/auth/sign-out");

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
        String header = request.getHeader("Authorization");
        if (header == null || !header.startsWith("Bearer ")) {
            chain.doFilter(request, response);
            return;
        }
        String token = header.substring("Bearer ".length()).trim();
        if (token.isEmpty()) {
            chain.doFilter(request, response);
            return;
        }
        AccessTokens.Parsed parsed = tokens.read(token, clock.instant());
        if (parsed.status() != AccessTokens.Status.VALID) {
            if (publicPost(request)) {
                chain.doFilter(request, response);
                return;
            }
            if (parsed.status() == AccessTokens.Status.EXPIRED) {
                ProblemResponses.write(
                        request,
                        response,
                        HttpStatus.UNAUTHORIZED,
                        "Unauthorized",
                        "access_token_expired",
                        "The access token has expired.");
                return;
            }
            ProblemResponses.write(
                    request,
                    response,
                    HttpStatus.UNAUTHORIZED,
                    "Unauthorized",
                    "unauthorized",
                    "Sign in again. This access token is not valid.");
            return;
        }
        AccountPrincipal principal = directory.load(parsed.accountId());
        if (principal == null || principal.disabled()) {
            if (publicPost(request)) {
                chain.doFilter(request, response);
                return;
            }
            ProblemResponses.write(
                    request, response, HttpStatus.UNAUTHORIZED, "Unauthorized", "unauthorized", "Sign in is required.");
            return;
        }
        SecurityContextHolder.getContext().setAuthentication(new AccountAuthentication(principal));
        try {
            chain.doFilter(request, response);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private static boolean publicPost(HttpServletRequest request) {
        return "POST".equals(request.getMethod()) && PUBLIC_POSTS.contains(request.getRequestURI());
    }
}
