package in.medmate.clinic_server.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class DatabaseUrlsTest {

    @Test
    void convertsAPostgresUrlIntoJdbc() {
        DatabaseUrls.JdbcTarget target = DatabaseUrls.parse("postgres://clinic:secret%40x@postgres:5432/clinic_server");

        assertThat(target.jdbcUrl()).isEqualTo("jdbc:postgresql://postgres:5432/clinic_server");
        assertThat(target.username()).isEqualTo("clinic");
        assertThat(target.password()).isEqualTo("secret@x");
    }

    @Test
    void keepsAJdbcUrl() {
        DatabaseUrls.JdbcTarget target = DatabaseUrls.parse("jdbc:postgresql://127.0.0.1:5432/clinic_server");

        assertThat(target.jdbcUrl()).isEqualTo("jdbc:postgresql://127.0.0.1:5432/clinic_server");
        assertThat(target.username()).isNull();
    }
}
