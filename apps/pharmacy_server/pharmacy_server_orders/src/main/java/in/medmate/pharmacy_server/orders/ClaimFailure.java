package in.medmate.pharmacy_server.orders;

import org.springframework.dao.DataIntegrityViolationException;

public final class ClaimFailure {

    private ClaimFailure() {}

    public static boolean uniqueActiveRider(DataIntegrityViolationException exception) {
        String message = exception.getMostSpecificCause().getMessage();
        return message != null && message.contains("customer_order_one_active_rider");
    }
}
