package in.medmate.pharmacy_server.cart.cashfree;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

class CashfreeOptionsBindingTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(CashfreeProperties.class)
            .withPropertyValues(
                    "medmate.cashfree.app-id=TEST123",
                    "medmate.cashfree.secret=secret",
                    "medmate.cashfree.notify-url=https://example.test/hook",
                    "medmate.cashfree.return-url=app://return");

    @Test
    void propertiesBindOntoTheRecord() {
        runner.run(context -> {
            CashfreeOptions options = context.getBean(CashfreeOptions.class);
            assertThat(options.appId()).isEqualTo("TEST123");
            assertThat(options.secret()).isEqualTo("secret");
            assertThat(options.notifyUrl()).isEqualTo("https://example.test/hook");
            assertThat(options.returnUrl()).isEqualTo("app://return");
        });
    }

    @Configuration
    @EnableConfigurationProperties(CashfreeOptions.class)
    static class CashfreeProperties {}
}
