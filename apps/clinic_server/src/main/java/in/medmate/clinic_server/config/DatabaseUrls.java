package in.medmate.clinic_server.config;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;

public final class DatabaseUrls {

    private DatabaseUrls() {}

    public record JdbcTarget(String jdbcUrl, String username, String password) {}

    public static JdbcTarget parse(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("Database URL is required");
        }
        String value = raw.trim();
        if (value.startsWith("jdbc:")) {
            return new JdbcTarget(value, null, null);
        }
        URI uri = URI.create(value);
        String scheme = uri.getScheme();
        if (scheme == null || (!scheme.equals("postgres") && !scheme.equals("postgresql"))) {
            throw new IllegalArgumentException("Database URL must be a Postgres URL");
        }
        String userInfo = uri.getUserInfo();
        if (userInfo == null || !userInfo.contains(":")) {
            throw new IllegalArgumentException("Database URL must include a user and password");
        }
        int split = userInfo.indexOf(':');
        String username = decode(userInfo.substring(0, split));
        String password = decode(userInfo.substring(split + 1));
        int port = uri.getPort() == -1 ? 5432 : uri.getPort();
        String path = uri.getPath() == null ? "" : uri.getPath();
        String jdbc = "jdbc:postgresql://" + uri.getHost() + ":" + port + path;
        if (uri.getQuery() != null && !uri.getQuery().isBlank()) {
            jdbc = jdbc + "?" + uri.getQuery();
        }
        return new JdbcTarget(jdbc, username, password);
    }

    private static String decode(String value) {
        return URLDecoder.decode(value, StandardCharsets.UTF_8);
    }
}
