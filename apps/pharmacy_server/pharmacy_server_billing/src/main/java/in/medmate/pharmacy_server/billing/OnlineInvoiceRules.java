package in.medmate.pharmacy_server.billing;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Builds an online-order invoice from pharmacy stock using earliest-expiry FIFO batch picks and
 * the order's online unit prices.
 */
public final class OnlineInvoiceRules {

    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

    private OnlineInvoiceRules() {}

    public record OrderLine(String productId, String name, int qty, BigDecimal unitPrice) {}

    public record StockBatch(
            String productId,
            String name,
            String composition,
            String batchNo,
            String expiry,
            int qty,
            BigDecimal mrp,
            Integer gst) {}

    public record Quote(List<BillRules.PricedLine> lines, String payMode, String problem) {

        static Quote problem(String detail) {
            return new Quote(List.of(), null, detail);
        }
    }

    public static String payMode(String paymentMethod) {
        if ("COD".equals(paymentMethod)) {
            return "cash";
        }
        if ("CARD".equals(paymentMethod) || "UPI".equals(paymentMethod)) {
            return "credit";
        }
        return null;
    }

    public static String phoneDigits(String raw) {
        if (raw == null) {
            return "";
        }
        String digits = raw.replaceAll("[^0-9]", "");
        if (digits.length() >= 10) {
            return digits.substring(digits.length() - 10);
        }
        return digits;
    }

    public static Quote quote(List<OrderLine> orderLines, List<StockBatch> stock, String paymentMethod) {
        String payMode = payMode(paymentMethod);
        if (payMode == null) {
            return Quote.problem("Payment type is not available");
        }
        if (orderLines == null || orderLines.isEmpty()) {
            return Quote.problem("A line is required");
        }
        Map<String, List<MutableBatch>> byProduct = new HashMap<>();
        for (StockBatch batch : stock) {
            if (batch.qty() <= 0) {
                continue;
            }
            byProduct
                    .computeIfAbsent(batch.productId(), key -> new ArrayList<>())
                    .add(new MutableBatch(batch));
        }
        for (List<MutableBatch> batches : byProduct.values()) {
            batches.sort(
                    Comparator.comparing((MutableBatch b) -> b.source.expiry()).thenComparing(b -> b.source.batchNo()));
        }
        List<BillRules.PricedLine> priced = new ArrayList<>();
        for (OrderLine line : orderLines) {
            if (line.qty() < 1) {
                return Quote.problem("Quantity is not valid");
            }
            BigDecimal unit = money(line.unitPrice());
            List<MutableBatch> batches = byProduct.getOrDefault(line.productId(), List.of());
            int remaining = line.qty();
            for (MutableBatch batch : batches) {
                if (remaining == 0) {
                    break;
                }
                int take = Math.min(remaining, batch.remaining);
                if (take < 1) {
                    continue;
                }
                String name = batch.source.name() == null || batch.source.name().isBlank()
                        ? line.name()
                        : batch.source.name();
                int gst = batch.source.gst() == null ? 0 : batch.source.gst();
                priced.add(new BillRules.PricedLine(
                        line.productId(),
                        name,
                        batch.source.composition(),
                        batch.source.batchNo(),
                        batch.source.expiry(),
                        take,
                        money(batch.source.mrp()),
                        unit,
                        gst,
                        null,
                        null,
                        ZERO));
                batch.remaining -= take;
                remaining -= take;
            }
            if (remaining > 0) {
                return Quote.problem("Not enough stock");
            }
        }
        return new Quote(priced, payMode, null);
    }

    private static BigDecimal money(BigDecimal value) {
        if (value == null) {
            return ZERO;
        }
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    private static final class MutableBatch {
        private final StockBatch source;
        private int remaining;

        private MutableBatch(StockBatch source) {
            this.source = source;
            this.remaining = source.qty();
        }
    }
}
