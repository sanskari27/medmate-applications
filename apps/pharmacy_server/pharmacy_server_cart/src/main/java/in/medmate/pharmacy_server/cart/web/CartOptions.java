package in.medmate.pharmacy_server.cart.web;

import java.math.BigDecimal;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Cart configuration: payment method enablement and flat fee amounts. */
@ConfigurationProperties(prefix = "medmate.cart")
public record CartOptions(Payment payment, Fees fees) {

    public record Payment(Boolean cod, Boolean card, Boolean upi) {

        public boolean enabled(String type) {
            boolean value =
                    switch (type) {
                        case "COD" -> cod == null || cod;
                        case "CARD" -> card != null && card;
                        case "UPI" -> upi != null && upi;
                        default -> false;
                    };
            return value;
        }
    }

    public record Fees(
            BigDecimal taxTotal,
            BigDecimal platformFee,
            BigDecimal handlingFee,
            BigDecimal codFee,
            BigDecimal instantFee) {}

    public boolean paymentEnabled(String type) {
        Payment configured = payment == null ? new Payment(null, null, null) : payment;
        return configured.enabled(type);
    }

    public BigDecimal taxTotal() {
        return zero(fees == null ? null : fees.taxTotal());
    }

    public BigDecimal platformFee() {
        return zero(fees == null ? null : fees.platformFee());
    }

    public BigDecimal handlingFee() {
        return zero(fees == null ? null : fees.handlingFee());
    }

    public BigDecimal codFee() {
        return zero(fees == null ? null : fees.codFee());
    }

    public BigDecimal instantFee() {
        return zero(fees == null ? null : fees.instantFee());
    }

    private static BigDecimal zero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO.setScale(2) : value;
    }
}
