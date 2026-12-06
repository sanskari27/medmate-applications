package in.medmate.pharmacy_server.orders;

import java.math.BigDecimal;

/** Cash on delivery still owed at the door. Checkout never collects it. */
public final class CodCollection {

    public static final String DUE = "Collect the payment before completing the order";

    /** Cashfree will not open an order below one rupee. */
    public static final BigDecimal MINIMUM = new BigDecimal("1.00");

    private CodCollection() {}

    /** Null when the rider may mark the order delivered. */
    public static String problem(String paymentMethod, String paymentStatus, BigDecimal payable) {
        return due(paymentMethod, paymentStatus, payable) ? DUE : null;
    }

    public static boolean due(String paymentMethod, String paymentStatus, BigDecimal payable) {
        if (!"COD".equals(paymentMethod) || "PAID".equals(paymentStatus) || payable == null) {
            return false;
        }
        return payable.compareTo(MINIMUM) >= 0;
    }

    /** A Cashfree order opened at the door, not the checkout payment that starts an order. */
    public static boolean collection(String paymentMethod, String orderStatus) {
        return "COD".equals(paymentMethod) && orderStatus != null && !"PAYMENT_PENDING".equals(orderStatus);
    }
}
