package in.medmate.clinic_server.identity;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

public final class AccessTokens {

    private final byte[] secret;
    private final long accessSeconds;

    public AccessTokens(String secret, long accessSeconds) {
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("JWT secret must be at least 32 bytes");
        }
        this.secret = secret.getBytes(StandardCharsets.UTF_8);
        this.accessSeconds = accessSeconds;
    }

    public String issue(UUID accountId, Instant now) {
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .subject(accountId.toString())
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plusSeconds(accessSeconds)))
                .build();
        return sign(claims, secret, JWSAlgorithm.HS256);
    }

    static String sign(JWTClaimsSet claims, byte[] secret, JWSAlgorithm algorithm) {
        try {
            SignedJWT jwt = new SignedJWT(new JWSHeader(algorithm), claims);
            jwt.sign(new MACSigner(secret));
            return jwt.serialize();
        } catch (JOSEException exception) {
            throw new IllegalStateException("Could not sign the access token", exception);
        }
    }

    public Parsed read(String token, Instant now) {
        try {
            SignedJWT jwt = SignedJWT.parse(token);
            if (!jwt.verify(new MACVerifier(secret))) {
                return Parsed.rejected();
            }
            Date expiration = jwt.getJWTClaimsSet().getExpirationTime();
            if (expiration == null || !expiration.toInstant().isAfter(now)) {
                return Parsed.expired();
            }
            return new Parsed(
                    Status.VALID, UUID.fromString(jwt.getJWTClaimsSet().getSubject()));
        } catch (Exception exception) {
            return Parsed.rejected();
        }
    }

    public enum Status {
        VALID,
        EXPIRED,
        REJECTED
    }

    public record Parsed(Status status, UUID accountId) {
        static Parsed rejected() {
            return new Parsed(Status.REJECTED, null);
        }

        static Parsed expired() {
            return new Parsed(Status.EXPIRED, null);
        }
    }
}
