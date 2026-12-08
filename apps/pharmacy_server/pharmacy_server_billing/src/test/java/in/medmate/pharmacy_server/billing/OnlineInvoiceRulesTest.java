package in.medmate.pharmacy_server.billing;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class OnlineInvoiceRulesTest {

    @Test
    void fifoSplitsAcrossEarliestExpiryBatches() {
        OnlineInvoiceRules.Quote quote = OnlineInvoiceRules.quote(
                List.of(new OnlineInvoiceRules.OrderLine("med-a", "Crocin", 5, new BigDecimal("18.00"))),
                List.of(
                        batch("med-a", "B-late", "2099-06", 10, "30.00", 12),
                        batch("med-a", "B-early", "2099-01", 3, "28.00", 12)),
                "COD");
        assertThat(quote.problem()).isNull();
        assertThat(quote.payMode()).isEqualTo("cash");
        assertThat(quote.lines()).hasSize(2);
        assertThat(quote.lines().get(0).batchNo()).isEqualTo("B-early");
        assertThat(quote.lines().get(0).qty()).isEqualTo(3);
        assertThat(quote.lines().get(0).unitPrice()).isEqualByComparingTo("18.00");
        assertThat(quote.lines().get(1).batchNo()).isEqualTo("B-late");
        assertThat(quote.lines().get(1).qty()).isEqualTo(2);
    }

    @Test
    void insufficientStockFails() {
        OnlineInvoiceRules.Quote quote = OnlineInvoiceRules.quote(
                List.of(new OnlineInvoiceRules.OrderLine("med-a", "Crocin", 5, new BigDecimal("18.00"))),
                List.of(batch("med-a", "B1", "2099-01", 2, "28.00", 5)),
                "UPI");
        assertThat(quote.problem()).isEqualTo("Not enough stock");
        assertThat(quote.payMode()).isNull();
    }

    @Test
    void singlePharmacyInvoiceMatchesTheCustomerPayable() {
        BigDecimal payable = OnlineInvoiceRules.invoicePayable(
                new BigDecimal("270.00"), new BigDecimal("270.00"), new BigDecimal("270.00"), new BigDecimal("15.00"));
        assertThat(payable).isEqualByComparingTo("285.00");
        assertThat(OnlineInvoiceRules.feeShare(
                        new BigDecimal("270.00"), new BigDecimal("270.00"), new BigDecimal("15.00")))
                .isEqualByComparingTo("15.00");
    }

    @Test
    void splitOrderSharesOrderFeesByMerchandise() {
        assertThat(OnlineInvoiceRules.feeShare(
                        new BigDecimal("100.00"), new BigDecimal("400.00"), new BigDecimal("15.00")))
                .isEqualByComparingTo("3.75");
        BigDecimal payable = OnlineInvoiceRules.invoicePayable(
                new BigDecimal("120.00"), new BigDecimal("100.00"), new BigDecimal("400.00"), new BigDecimal("15.00"));
        assertThat(payable).isEqualByComparingTo("123.75");
    }

    @Test
    void cardMapsToCreditAndPhoneKeepsLastTenDigits() {
        assertThat(OnlineInvoiceRules.payMode("CARD")).isEqualTo("credit");
        assertThat(OnlineInvoiceRules.phoneDigits("+919886012345")).isEqualTo("9886012345");
    }

    @Test
    void codStaysUnpaidUntilDelivery() {
        assertThat(OnlineInvoiceRules.paymentStatus("COD")).isEqualTo("unpaid");
        assertThat(OnlineInvoiceRules.paymentStatus("UPI")).isEqualTo("paid");
        assertThat(OnlineInvoiceRules.paymentStatus("CARD")).isEqualTo("paid");
        assertThat(OnlineInvoiceRules.payMode("COD")).isEqualTo("cash");
    }

    private static OnlineInvoiceRules.StockBatch batch(
            String productId, String batchNo, String expiry, int qty, String mrp, int gst) {
        return new OnlineInvoiceRules.StockBatch(
                productId, "Crocin", null, batchNo, expiry, qty, new BigDecimal(mrp), gst);
    }
}
