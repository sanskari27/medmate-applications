package in.medmate.pharmacy.application.reports;

import in.medmate.pharmacy.domain.reports.ReportMoney;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record ReportBooks(
    List<Bill> bills,
    List<SaleReturn> saleReturns,
    List<Purchase> purchases,
    List<PurchaseReturn> purchaseReturns,
    List<Expense> expenses,
    List<Repayment> repayments,
    List<Payment> payments,
    List<Product> products,
    List<Offer> offers,
    List<Udhaar> udhaar,
    List<HospitalReceipt> hospitalReceipts,
    List<Supplier> suppliers) {

  public ReportBooks(
      List<Bill> bills,
      List<SaleReturn> saleReturns,
      List<Purchase> purchases,
      List<PurchaseReturn> purchaseReturns,
      List<Expense> expenses,
      List<Repayment> repayments,
      List<Payment> payments,
      List<Product> products,
      List<Offer> offers,
      List<Udhaar> udhaar,
      List<HospitalReceipt> hospitalReceipts) {
    this(
        bills,
        saleReturns,
        purchases,
        purchaseReturns,
        expenses,
        repayments,
        payments,
        products,
        offers,
        udhaar,
        hospitalReceipts,
        List.of());
  }

  public record Bill(
      UUID id,
      String number,
      String party,
      String phone,
      String channel,
      UUID hospitalId,
      String tender,
      Instant soldAt,
      LocalDate soldOn,
      BigDecimal payable,
      BigDecimal paid,
      List<Line> lines) {
    public Bill(
        UUID id,
        String number,
        String party,
        String phone,
        String channel,
        UUID hospitalId,
        String tender,
        Instant soldAt,
        LocalDate soldOn,
        BigDecimal payable,
        List<Line> lines) {
      this(
          id,
          number,
          party,
          phone,
          channel,
          hospitalId,
          tender,
          soldAt,
          soldOn,
          payable,
          ReportMoney.credit(tender) ? ReportMoney.ZERO : payable,
          lines);
    }
  }

  public record Line(
      int position,
      String productId,
      String name,
      int qty,
      int returnedQty,
      int gst,
      BigDecimal amount,
      BigDecimal rate,
      String hsn,
      String batchNo) {
    public Line(
        int position,
        String productId,
        String name,
        int qty,
        int returnedQty,
        int gst,
        BigDecimal amount,
        BigDecimal rate) {
      this(position, productId, name, qty, returnedQty, gst, amount, rate, "", "");
    }
  }

  public record SaleReturn(
      UUID billId,
      String code,
      String billNumber,
      String party,
      String phone,
      String tender,
      Instant at,
      LocalDate on,
      BigDecimal amount,
      List<ReturnLine> lines) {}

  public record ReturnLine(int billPosition, int qty, BigDecimal amount) {}

  public record Purchase(
      String code,
      String supplier,
      String invoiceNo,
      Instant at,
      LocalDate on,
      int ledger,
      List<PurchaseLine> lines,
      String gstin,
      LocalDate invoiceDate) {
    public Purchase(
        String code,
        String supplier,
        String invoiceNo,
        Instant at,
        LocalDate on,
        int ledger,
        List<PurchaseLine> lines) {
      this(code, supplier, invoiceNo, at, on, ledger, lines, "", on);
    }
  }

  public record PurchaseLine(
      int position, String productId, int qty, int freeQty, BigDecimal rate, int gst) {}

  public record PurchaseReturn(
      String code,
      String purchaseCode,
      String supplier,
      Instant at,
      LocalDate on,
      int ledger,
      List<PurchaseReturnLine> lines) {}

  public record PurchaseReturnLine(int position, int qty, int freeQty) {}

  public record Expense(
      String number,
      LocalDate spentOn,
      String party,
      String category,
      String mode,
      BigDecimal amount,
      int gst) {}

  public record Repayment(
      String code, String phone, Instant at, LocalDate on, BigDecimal amount, String mode) {}

  public record HospitalReceipt(
      UUID hospitalId,
      String code,
      String party,
      String phone,
      Instant at,
      LocalDate on,
      BigDecimal amount,
      String mode) {}

  public record Payment(
      String code, String party, Instant at, LocalDate on, BigDecimal amount, String mode) {}

  public record Product(
      String id,
      String name,
      String pack,
      String type,
      int reorder,
      String rack,
      String hsn,
      List<Batch> batches) {}

  public record Batch(
      String batchNo, String expiry, int qty, BigDecimal rate, BigDecimal mrp, int gst) {}

  public record Offer(String code, String type, BigDecimal value, String scope, String productId) {}

  public record Udhaar(
      String phone,
      String number,
      Instant soldAt,
      LocalDate soldOn,
      BigDecimal payable,
      BigDecimal returned) {}

  public record Supplier(
      String code, String name, String gstin, String phone, int outstandingRupees) {}

  public static ReportBooks empty() {
    return new ReportBooks(
        List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(),
        List.of(), List.of(), List.of(), List.of());
  }
}
