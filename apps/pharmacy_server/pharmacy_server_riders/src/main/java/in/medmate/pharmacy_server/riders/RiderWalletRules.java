package in.medmate.pharmacy_server.riders;

import com.fasterxml.jackson.databind.JsonNode;

/** Rupee amounts for a rider wallet. One credit is one rupee. */
public final class RiderWalletRules {

    public static final String EARN = "earn";
    public static final String CASHOUT = "cashout";
    public static final String REQUESTED = "requested";
    public static final String PAYOUT_REQUIRED = "Save a confirmed bank account or UPI id before cashing out";
    public static final String AMOUNT_REQUIRED = "Enter an amount in rupees";
    public static final String EMPTY = "Wallet balance is zero";
    public static final String OVER_BALANCE = "Amount is more than the wallet balance";

    private RiderWalletRules() {}

    public record Cashout(int amount, String problem) {}

    public static String payoutProblem(RiderRules.Onboarding onboarding) {
        if (onboarding == null || !onboarding.payoutAccepted() || !destinationReady(onboarding)) {
            return PAYOUT_REQUIRED;
        }
        return null;
    }

    /** A missing amount cashes out the whole balance. */
    public static Cashout cashout(JsonNode body, int balance) {
        if (balance < 1) {
            return new Cashout(0, EMPTY);
        }
        if (body == null
                || body.isNull()
                || !body.isObject()
                || !body.has("amount")
                || body.get("amount").isNull()) {
            return new Cashout(balance, null);
        }
        Integer amount = integer(body.get("amount"));
        if (amount == null || amount < 1) {
            return new Cashout(0, AMOUNT_REQUIRED);
        }
        if (amount > balance) {
            return new Cashout(0, OVER_BALANCE);
        }
        return new Cashout(amount, null);
    }

    private static boolean destinationReady(RiderRules.Onboarding onboarding) {
        if ("bank".equals(onboarding.payoutKind())) {
            return filled(onboarding.accountHolder())
                    && filled(onboarding.accountNumber())
                    && filled(onboarding.ifsc());
        }
        if ("upi".equals(onboarding.payoutKind())) {
            return filled(onboarding.upiId());
        }
        return false;
    }

    private static boolean filled(String value) {
        return value != null && !value.isBlank();
    }

    private static Integer integer(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        if (node.isIntegralNumber()) {
            long value = node.longValue();
            if (value < 1 || value > Integer.MAX_VALUE) {
                return null;
            }
            return (int) value;
        }
        if (!node.isTextual()) {
            return null;
        }
        String text = node.asText().trim();
        if (!text.matches("\\d+")) {
            return null;
        }
        try {
            long value = Long.parseLong(text);
            if (value < 1 || value > Integer.MAX_VALUE) {
                return null;
            }
            return (int) value;
        } catch (NumberFormatException exception) {
            return null;
        }
    }
}
