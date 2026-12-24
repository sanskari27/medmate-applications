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
    List<Supplier> suppliers,
    List<Movement> movements,
    BigDecimal cashOpening,
    boolean cashOpeningSet,
    boolean returnsOnly) {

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
      List<HospitalReceipt> hospitalReceipts,
      List<Supplier> suppliers,
      List<Movement> movements,
      BigDecimal cashOpening,
      boolean cashOpeningSet) {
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
        suppliers,
        movements,
        cashOpening,
        cashOpeningSet,
        false);
  }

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
      List<HospitalReceipt> hospitalReceipts,
      List<Supplier> suppliers) {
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
        suppliers,
        List.of(),
        ReportMoney.ZERO,
        false);
  }

  public List<Bill> postedSales() {
    return returnsOnly ? List.of() : bills;
  }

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
      List<Line> lines,
      BigDecimal fee,
      BigDecimal discount,
      String prescribedBy,
      UUID actorAccountId,
      String prescriptionNumber,
      String buyerGstin,
      boolean interstate) {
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
        BigDecimal paid,
        List<Line> lines,
        BigDecimal fee,
        BigDecimal discount,
        String prescribedBy,
        UUID actorAccountId) {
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
          paid,
          lines,
          fee,
          discount,
          prescribedBy,
          actorAccountId,
          "",
          "",
          false);
    }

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
        BigDecimal paid,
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
          paid,
          lines,
          ReportMoney.ZERO,
          ReportMoney.ZERO,
          "",
          null);
    }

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
      String batchNo,
      int looseQty,
      int returnedLooseQty,
      Integer unitsPerPack,
      BigDecimal discount,
      String offerId,
      boolean prescription) {
    public Line(
        int position,
        String productId,
        String name,
        int qty,
        int returnedQty,
        int gst,
        BigDecimal amount,
        BigDecimal rate,
        String hsn,
        String batchNo,
        int looseQty,
        int returnedLooseQty,
        Integer unitsPerPack,
        BigDecimal discount,
        String offerId) {
      this(
          position,
          productId,
          name,
          qty,
          returnedQty,
          gst,
          amount,
          rate,
          hsn,
          batchNo,
          looseQty,
          returnedLooseQty,
          unitsPerPack,
          discount,
          offerId,
          false);
    }

    public Line(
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
      this(
          position,
          productId,
          name,
          qty,
          returnedQty,
          gst,
          amount,
          rate,
          hsn,
          batchNo,
          0,
          0,
          null,
          ReportMoney.ZERO,
          "");
    }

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

    public int units() {
      return qty + looseQty;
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
      List<ReturnLine> lines,
      BigDecimal refunded) {
    public SaleReturn(
        UUID billId,
        String code,
        String billNumber,
        String party,
        String phone,
        String tender,
        Instant at,
        LocalDate on,
        BigDecimal amount,
        List<ReturnLine> lines) {
      this(
          billId,
          code,
          billNumber,
          party,
          phone,
          tender,
          at,
          on,
          amount,
          lines,
          ReportMoney.credit(tender) ? ReportMoney.ZERO : amount);
    }
  }

  public record ReturnLine(int billPosition, int qty, BigDecimal amount, int looseQty) {
    public ReturnLine(int billPosition, int qty, BigDecimal amount) {
      this(billPosition, qty, amount, 0);
    }

    public int units() {
      return qty + looseQty;
    }
  }

  public record Purchase(
      String code,
      String supplier,
      String invoiceNo,
      Instant at,
      LocalDate on,
      int ledger,
      List<PurchaseLine> lines,
      String gstin,
      LocalDate invoiceDate,
      boolean interstate) {
    public Purchase(
        String code,
        String supplier,
        String invoiceNo,
        Instant at,
        LocalDate on,
        int ledger,
        List<PurchaseLine> lines,
        String gstin,
        LocalDate invoiceDate) {
      this(code, supplier, invoiceNo, at, on, ledger, lines, gstin, invoiceDate, false);
    }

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
      int position,
      String productId,
      int qty,
      int freeQty,
      BigDecimal rate,
      int gst,
      BigDecimal discount) {
    public PurchaseLine(
        int position, String productId, int qty, int freeQty, BigDecimal rate, int gst) {
      this(position, productId, qty, freeQty, rate, gst, BigDecimal.ZERO);
    }
  }

  public record PurchaseReturn(
      String code,
      String purchaseCode,
      String supplier,
      Instant at,
      LocalDate on,
      int ledger,
      List<PurchaseReturnLine> lines,
      BigDecimal taxable,
      BigDecimal gst,
      BigDecimal total) {
    public PurchaseReturn(
        String code,
        String purchaseCode,
        String supplier,
        Instant at,
        LocalDate on,
        int ledger,
        List<PurchaseReturnLine> lines) {
      this(
          code,
          purchaseCode,
          supplier,
          at,
          on,
          ledger,
          lines,
          ReportMoney.ZERO,
          ReportMoney.ZERO,
          ReportMoney.ZERO);
    }
  }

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
      String batchNo,
      String expiry,
      int qty,
      BigDecimal rate,
      BigDecimal mrp,
      int gst,
      int paidQty,
      int looseQty,
      boolean loosePaid,
      Integer unitsPerPack) {
    public Batch(String batchNo, String expiry, int qty, BigDecimal rate, BigDecimal mrp, int gst) {
      this(batchNo, expiry, qty, rate, mrp, gst, qty, 0, false, null);
    }

    public int units() {
      return qty + looseQty;
    }
  }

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

  public record Movement(
      LocalDate on,
      Instant at,
      String productId,
      String batchNo,
      String kind,
      int qty,
      int freeQty,
      int loosePaidQty,
      int looseFreeQty,
      BigDecimal rate,
      String documentCode) {}

  public static ReportBooks empty() {
    return new ReportBooks(
        List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(),
        List.of(), List.of(), List.of(), List.of());
  }
}
