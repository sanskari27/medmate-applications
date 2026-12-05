package in.medmate.pharmacy_server.orders;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Splits one checkout's merchandise, delivery, coupon, and order-level fees into one share per
 * pharmacy. Shares use the pharmacy merchandise weight. The last pharmacy absorbs rounding so the
 * shares add back to the amount the customer paid once.
 */
public final class OrderSplitRules {

    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

    private OrderSplitRules() {}

    public record Part(UUID pharmacyId, BigDecimal merchandise, BigDecimal delivery, BigDecimal discount) {}

    public record Fees(
            BigDecimal taxTotal,
            BigDecimal platformFee,
            BigDecimal handlingFee,
            BigDecimal codFee,
            BigDecimal instantFee) {}

    public record Share(
            UUID pharmacyId,
            BigDecimal merchandise,
            BigDecimal delivery,
            BigDecimal discount,
            BigDecimal taxTotal,
            BigDecimal platformFee,
            BigDecimal handlingFee,
            BigDecimal codFee,
            BigDecimal instantFee,
            BigDecimal payable) {}

    public static List<Share> shares(List<Part> parts, Fees fees) {
        if (parts == null || parts.isEmpty()) {
            throw new IllegalArgumentException("A checkout needs a pharmacy");
        }
        BigDecimal merchandise = ZERO;
        for (Part part : parts) {
            merchandise = merchandise.add(money(part.merchandise()));
        }
        List<BigDecimal> tax = allocate(parts, merchandise, fees.taxTotal());
        List<BigDecimal> platform = allocate(parts, merchandise, fees.platformFee());
        List<BigDecimal> handling = allocate(parts, merchandise, fees.handlingFee());
        List<BigDecimal> cod = allocate(parts, merchandise, fees.codFee());
        List<BigDecimal> instant = allocate(parts, merchandise, fees.instantFee());
        List<Share> shares = new ArrayList<>();
        for (int index = 0; index < parts.size(); index++) {
            Part part = parts.get(index);
            BigDecimal goods = money(part.merchandise());
            BigDecimal delivery = money(part.delivery());
            BigDecimal discount = money(part.discount());
            BigDecimal payable = goods.subtract(discount)
                    .add(delivery)
                    .add(tax.get(index))
                    .add(platform.get(index))
                    .add(handling.get(index))
                    .add(cod.get(index))
                    .add(instant.get(index));
            shares.add(new Share(
                    part.pharmacyId(),
                    goods,
                    delivery,
                    discount,
                    tax.get(index),
                    platform.get(index),
                    handling.get(index),
                    cod.get(index),
                    instant.get(index),
                    money(payable)));
        }
        return List.copyOf(shares);
    }

    /** Pharmacy share before order-level fees. This is what the pharmacy invoice starts from. */
    public static BigDecimal goodsPayable(Share share) {
        return money(share.merchandise().subtract(share.discount()).add(share.delivery()));
    }

    private static List<BigDecimal> allocate(List<Part> parts, BigDecimal merchandise, BigDecimal fee) {
        BigDecimal total = money(fee);
        BigDecimal remaining = total;
        List<BigDecimal> amounts = new ArrayList<>();
        for (int index = 0; index < parts.size(); index++) {
            if (index == parts.size() - 1) {
                amounts.add(remaining);
                break;
            }
            BigDecimal part = share(money(parts.get(index).merchandise()), merchandise, total);
            if (part.compareTo(remaining) > 0) {
                part = remaining;
            }
            amounts.add(part);
            remaining = remaining.subtract(part);
        }
        return amounts;
    }

    private static BigDecimal share(BigDecimal pharmacyMerchandise, BigDecimal merchandise, BigDecimal fee) {
        if (fee.signum() == 0 || pharmacyMerchandise.signum() <= 0 || merchandise.signum() <= 0) {
            return ZERO;
        }
        if (pharmacyMerchandise.compareTo(merchandise) >= 0) {
            return fee;
        }
        return pharmacyMerchandise.multiply(fee).divide(merchandise, 2, RoundingMode.HALF_UP);
    }

    private static BigDecimal money(BigDecimal value) {
        if (value == null) {
            return ZERO;
        }
        return value.setScale(2, RoundingMode.HALF_UP);
    }
}
