package in.medmate.pharmacy_server.cart.cashfree;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Cashfree Payment Gateway credentials. Blank values leave UPI and card disabled. */
@ConfigurationProperties(prefix = "medmate.cashfree")
public record CashfreeOptions(String appId, String secret, String notifyUrl, String returnUrl) {

    public static final String DEFAULT_NOTIFY_URL = "https://pharmacy-server.medmate.in/webhooks/cashfree";
    public static final String DEFAULT_RETURN_URL =
            "medmate-pharmacycustomer://payment/return?order_id={order_id}";
    public static final String API_VERSION = "2025-01-01";

    public CashfreeOptions(String appId, String secret, String notifyUrl) {
        this(appId, secret, notifyUrl, null);
    }

    public boolean configured() {
        return text(appId) && text(secret);
    }

    public String environment() {
        return appId != null && appId.startsWith("TEST") ? "sandbox" : "production";
    }

    public String baseUrl() {
        return "sandbox".equals(environment()) ? "https://sandbox.cashfree.com/pg" : "https://api.cashfree.com/pg";
    }

    public String notifyUrlOrDefault() {
        return text(notifyUrl) ? notifyUrl.trim() : DEFAULT_NOTIFY_URL;
    }

    public String returnUrlOrDefault() {
        return text(returnUrl) ? returnUrl.trim() : DEFAULT_RETURN_URL;
    }

    private static boolean text(String value) {
        return value != null && !value.isBlank();
    }
}
