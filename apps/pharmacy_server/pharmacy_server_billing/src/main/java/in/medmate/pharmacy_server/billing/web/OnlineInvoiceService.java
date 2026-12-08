package in.medmate.pharmacy_server.billing.web;

import in.medmate.pharmacy_server.billing.BillRules;
import in.medmate.pharmacy_server.billing.OnlineInvoiceRules;
import in.medmate.pharmacy_server.billing.store.BillStore;
import in.medmate.pharmacy_server.identity.pharmacy.InvoiceNumbers;
import in.medmate.pharmacy_server.shared.error.ApiProblem;
import in.medmate.pharmacy_server.stock.CounterStock;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile({"local", "prod", "identity-it"})
public class OnlineInvoiceService {

    private final BillStore bills;
    private final CounterStock stock;
    private final InvoiceNumbers numbers;

    public OnlineInvoiceService(BillStore bills, CounterStock stock, InvoiceNumbers numbers) {
        this.bills = bills;
        this.stock = stock;
        this.numbers = numbers;
    }

    public record Line(String productId, String name, int qty, BigDecimal unitPrice) {}

    public record Request(
            UUID pharmacyId,
            UUID orderId,
            String patientName,
            String patientPhone,
            String paymentMethod,
            BigDecimal merchandise,
            BigDecimal discount,
            BigDecimal payable,
            List<Line> lines) {}

    @Transactional
    public String create(Request request) {
        if (!stock.lockPharmacy(request.pharmacyId())) {
            throw missing("Pharmacy was not found");
        }
        String name = request.patientName() == null ? "" : request.patientName().trim();
        if (name.isEmpty()) {
            name = "Online customer";
        }
        String phone = OnlineInvoiceRules.phoneDigits(request.patientPhone());
        if (!phone.matches("[0-9]{10}")) {
            throw bad("Phone is not valid");
        }
        String paymentStatus = OnlineInvoiceRules.paymentStatus(request.paymentMethod());
        if (paymentStatus == null) {
            throw bad("Payment type is not available");
        }
        List<OnlineInvoiceRules.OrderLine> orderLines = new ArrayList<>();
        for (Line line : request.lines()) {
            orderLines.add(
                    new OnlineInvoiceRules.OrderLine(line.productId(), line.name(), line.qty(), line.unitPrice()));
        }
        List<OnlineInvoiceRules.StockBatch> batches = new ArrayList<>();
        for (CounterStock.Batch batch : stock.batches(request.pharmacyId())) {
            batches.add(new OnlineInvoiceRules.StockBatch(
                    batch.productId(),
                    batch.name(),
                    batch.composition(),
                    batch.batchNo(),
                    batch.expiry(),
                    batch.qty(),
                    batch.mrp(),
                    batch.gst()));
        }
        OnlineInvoiceRules.Quote quote = OnlineInvoiceRules.quote(orderLines, batches, request.paymentMethod());
        if (quote.problem() != null) {
            throw problem(quote.problem());
        }
        for (BillRules.PricedLine line : quote.lines()) {
            if (!stock.decrement(request.pharmacyId(), line.productId(), line.batchNo(), line.qty())) {
                throw conflict("Not enough stock");
            }
        }
        String number = BillRules.number(numbers.prefix(request.pharmacyId()), bills.allocate(request.pharmacyId()));
        Instant soldAt = Instant.now();
        bills.insert(
                request.pharmacyId(),
                number,
                name,
                phone,
                null,
                null,
                soldAt,
                money(request.merchandise()),
                money(request.discount()),
                money(request.payable()),
                "none",
                BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                quote.payMode(),
                "online",
                request.orderId(),
                paymentStatus);
        int position = 0;
        for (BillRules.PricedLine line : quote.lines()) {
            bills.insertLine(request.pharmacyId(), number, position, line);
            position++;
        }
        return number;
    }

    @Transactional
    public void markPaidForOrder(UUID orderId) {
        bills.markPaymentStatus(orderId, OnlineInvoiceRules.UNPAID, OnlineInvoiceRules.PAID);
    }

    @Transactional
    public void cancelForOrder(UUID orderId) {
        List<BillStore.BillRow> rows = bills.billsForOrder(orderId);
        if (rows.isEmpty()) {
            return;
        }
        for (BillStore.BillRow bill : rows) {
            if (OnlineInvoiceRules.CANCELLED.equals(bill.paymentStatus())) {
                continue;
            }
            UUID pharmacyId = bill.pharmacyId();
            if (pharmacyId == null || !stock.lockPharmacy(pharmacyId)) {
                throw missing("Pharmacy was not found");
            }
            for (BillStore.BillLineRow line : bills.lines(pharmacyId, bill.number())) {
                int restore = line.qty() - line.returnedQty();
                if (restore > 0 && !stock.increment(pharmacyId, line.productId(), line.batchNo(), restore)) {
                    throw missing("Batch was not found");
                }
            }
        }
        bills.markPaymentStatus(orderId, OnlineInvoiceRules.UNPAID, OnlineInvoiceRules.CANCELLED);
        bills.markPaymentStatus(orderId, OnlineInvoiceRules.PAID, OnlineInvoiceRules.CANCELLED);
    }

    private static BigDecimal money(BigDecimal value) {
        if (value == null) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    private static ApiProblem bad(String detail) {
        return new ApiProblem(HttpStatus.BAD_REQUEST, "Bad request", detail);
    }

    private static ApiProblem conflict(String detail) {
        return new ApiProblem(HttpStatus.CONFLICT, "Conflict", detail);
    }

    private static ApiProblem missing(String detail) {
        return new ApiProblem(HttpStatus.NOT_FOUND, "Not found", detail);
    }

    private static ApiProblem problem(String detail) {
        if ("Not enough stock".equals(detail)) {
            return conflict(detail);
        }
        if ("Batch was not found".equals(detail) || "Pharmacy was not found".equals(detail)) {
            return missing(detail);
        }
        return bad(detail);
    }
}
