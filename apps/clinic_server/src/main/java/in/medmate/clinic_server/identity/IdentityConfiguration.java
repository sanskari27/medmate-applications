package in.medmate.clinic_server.identity;

import in.medmate.clinic_server.shared.ProblemResponses;
import java.time.Clock;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.transaction.annotation.EnableTransactionManagement;

@Configuration
@Profile({"local", "prod"})
@EnableConfigurationProperties(MedmateIdentityProperties.class)
@EnableTransactionManagement
public class IdentityConfiguration {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    AccessTokens accessTokens(MedmateIdentityProperties properties) {
        return new AccessTokens(properties.jwt().secret(), properties.jwt().accessSeconds());
    }

    @Bean
    @Primary
    SmsSender smsSender(MedmateIdentityProperties properties, RecordingSmsSender recording) {
        String apiKey = properties.sms() == null ? "" : properties.sms().apiKey();
        if (apiKey != null && !apiKey.isBlank()) {
            return new TelinfySmsSender(apiKey);
        }
        return recording;
    }

    @Bean
    JwtFilter jwtFilter(AccessTokens tokens, AccountDirectory directory, Clock clock) {
        return new JwtFilter(tokens, directory, clock);
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, JwtFilter jwtFilter) throws Exception {
        http.cors(Customizer.withDefaults())
                .csrf(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth.requestMatchers("/", "/auth/**")
                        .permitAll()
                        .anyRequest()
                        .authenticated())
                .exceptionHandling(errors -> errors.authenticationEntryPoint(
                                (request, response, exception) -> ProblemResponses.write(
                                        request,
                                        response,
                                        HttpStatus.UNAUTHORIZED,
                                        "Unauthorized",
                                        "Sign in is required"))
                        .accessDeniedHandler((request, response, exception) -> ProblemResponses.write(
                                request, response, HttpStatus.FORBIDDEN, "Forbidden", "This action is not allowed")))
                .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }
}
