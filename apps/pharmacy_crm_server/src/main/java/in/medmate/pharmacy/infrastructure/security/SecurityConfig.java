package in.medmate.pharmacy.infrastructure.security;

import in.medmate.pharmacy.application.identity.ports.AccountDirectory;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpMethod;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
@EnableMethodSecurity
@EnableConfigurationProperties(SecurityProperties.class)
public class SecurityConfig {

  @Bean
  SecurityFilterChain securityFilterChain(
      HttpSecurity http,
      Environment environment,
      AccessTokenCodec tokens,
      AccountDirectory accounts)
      throws Exception {
    String origins = environment.getProperty("app.cors.origins", "");
    http.csrf(AbstractHttpConfigurer::disable)
        .sessionManagement(
            session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .exceptionHandling(
            exceptions ->
                exceptions
                    .authenticationEntryPoint(new ApiAuthenticationEntryPoint())
                    .accessDeniedHandler(new ApiAccessDeniedHandler()))
        .cors(cors -> cors.configurationSource(request -> CorsSettings.configuration(origins)))
        .authorizeHttpRequests(
            auth ->
                auth.requestMatchers(
                        "/",
                        "/actuator/health",
                        "/actuator/health/**",
                        "/actuator/info",
                        "/auth/otp/send",
                        "/auth/otp/verify",
                        "/auth/pin",
                        "/auth/refresh",
                        "/auth/sign-out",
                        "/auth/admin-bootstrap")
                    .permitAll()
                    .requestMatchers(HttpMethod.POST, "/api/v1/leads")
                    .permitAll()
                    .requestMatchers(HttpMethod.POST, "/webhooks/cashfree")
                    .permitAll()
                    .requestMatchers(HttpMethod.GET, "/payments/cashfree/return")
                    .permitAll()
                    .requestMatchers(
                        HttpMethod.GET, "/api/search", "/api/products", "/api/products/**")
                    .permitAll()
                    .requestMatchers(HttpMethod.GET, "/pharmacies/*/documents/coupon-*")
                    .permitAll()
                    .requestMatchers("/support/stream")
                    .permitAll()
                    .requestMatchers(
                        "/actuator/**", "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html")
                    .access((authentication, request) -> new AuthorizationDecision(platform()))
                    .anyRequest()
                    .authenticated())
        .addFilterBefore(
            new JwtAuthenticationFilter(tokens, accounts),
            UsernamePasswordAuthenticationFilter.class)
        .addFilterAfter(new PharmacyGateFilter(), JwtAuthenticationFilter.class);
    return http.build();
  }

  private static boolean platform() {
    Principal principal = CurrentPrincipal.current();
    return principal != null
        && (principal.kind() == AccountKind.ADMIN
            || principal.kind() == AccountKind.PLATFORM_STAFF);
  }

  @Bean
  UserDetailsService userDetailsService() {
    return new RejectingUserDetailsService();
  }
}
