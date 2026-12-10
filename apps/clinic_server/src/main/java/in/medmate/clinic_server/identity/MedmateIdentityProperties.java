package in.medmate.clinic_server.identity;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "medmate")
public record MedmateIdentityProperties(Jwt jwt, String adminBootstrapToken, Sms sms) {

    public record Jwt(String secret, long accessSeconds, long refreshSeconds) {}

    public record Sms(String apiKey) {}
}
