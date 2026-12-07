package in.medmate.pharmacy_server.orders;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;

/** Refund due when a prepaid order is cancelled. The platform fee is kept. */
public final class OrderRefundRules {

    private OrderRefundRules() {}

    /**
     * Amount to send back. Null when nothing is refunded: cash on delivery, a payment that never
     * settled, or a payable that is only the platform fee.
     */
    public static BigDecimal amount(BigDecimal payable, BigDecimal platformFee) {
        BigDecimal due = payable == null ? BigDecimal.ZERO : payable;
        BigDecimal fee = platformFee == null ? BigDecimal.ZERO : platformFee;
        BigDecimal refund = due.subtract(fee);
        if (refund.signum() <= 0) {
            return null;
        }
        return refund.setScale(2, RoundingMode.HALF_UP);
    }

    /** Stable Cashfree refund id for one order, so a retry does not refund twice. */
    public static String refundId(UUID orderId) {
        return orderId.toString().replace("-", "");
    }
}
