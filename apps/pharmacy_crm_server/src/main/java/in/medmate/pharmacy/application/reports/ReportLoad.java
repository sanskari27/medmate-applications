package in.medmate.pharmacy.application.reports;

import in.medmate.pharmacy.domain.billing.Bill;
import in.medmate.pharmacy.domain.billing.BillLine;
import in.medmate.pharmacy.domain.billing.BillRules;
import in.medmate.pharmacy.domain.billing.SaleReturn;
import in.medmate.pharmacy.domain.billing.SaleReturnLine;
import in.medmate.pharmacy.domain.crm.CreditRepayment;
import in.medmate.pharmacy.domain.crm.PatientUdhaar;
import in.medmate.pharmacy.domain.distributors.Distributor;
import in.medmate.pharmacy.domain.distributors.DistributorRules;
import in.medmate.pharmacy.domain.distributors.DistributorTransaction;
import in.medmate.pharmacy.domain.expenses.Expense;
import in.medmate.pharmacy.domain.hospital.Hospital;
import in.medmate.pharmacy.domain.hospital.HospitalRepayment;
import in.medmate.pharmacy.domain.offers.Offer;
import in.medmate.pharmacy.domain.stock.InventoryBatch;
import in.medmate.pharmacy.domain.stock.InventoryProduct;
import in.medmate.pharmacy.domain.stock.Purchase;
import in.medmate.pharmacy.domain.stock.PurchaseLine;
import in.medmate.pharmacy.domain.stock.PurchaseReturn;
import in.medmate.pharmacy.domain.stock.PurchaseReturnLine;
import in.medmate.pharmacy.shared.clock.AppClock;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class ReportLoad {

  public record Rows(
      List<Bill> bills,
      List<BillLine> lines,
      List<SaleReturn> saleReturns,
      List<SaleReturnLine> saleReturnLines,
      List<Purchase> purchases,
      List<PurchaseLine> purchaseLines,
      List<PurchaseReturn> purchaseReturns,
      List<PurchaseReturnLine> purchaseReturnLines,
      List<Expense> expenses,
      List<CreditRepayment> repayments,
      List<Distributor> distributors,
      List<DistributorTransaction> transactions,
      List<InventoryProduct> products,
      List<InventoryBatch> batches,
      List<Offer> offers,
      List<PatientUdhaar> udhaar,
      List<Hospital> hospitals,
      List<HospitalRepayment> hospitalRepayments) {}

  ReportLoad() {}

  public static ReportBooks books(Rows rows, AppClock clock) {
    Map<UUID, List<BillLine>> lines = groupLines(rows.lines());
    Map<UUID, Bill> bills = new LinkedHashMap<>();
    for (Bill bill : rows.bills()) {
      bills.put(bill.getId(), bill);
    }
    List<ReportBooks.Bill> saleBills = new ArrayList<>();
    for (Bill bill : rows.bills()) {
      List<ReportBooks.Line> saleLines = new ArrayList<>();
      for (BillLine line : lines.getOrDefault(bill.getId(), List.of())) {
        saleLines.add(
            new ReportBooks.Line(
                line.getPosition(),
                line.getProductId(),
                line.getName(),
                line.getQty(),
                line.getReturnedQty(),
                line.getGst(),
                line.getAmount(),
                line.getRate(),
                line.getHsn() == null ? "" : line.getHsn(),
                line.getBatchNo() == null ? "" : line.getBatchNo()));
      }
      saleBills.add(
          new ReportBooks.Bill(
              bill.getId(),
              bill.getNumber(),
              bill.getPatientName(),
              bill.getPatientPhone(),
              bill.getChannel(),
              BillRules.HOSPITAL.equals(bill.getChannel()) ? bill.getHospitalId() : null,
              bill.getTender(),
              bill.getSoldAt(),
              clock.date(bill.getSoldAt()),
              bill.getPayable(),
              bill.getPaid(),
              List.copyOf(saleLines)));
    }
    Map<UUID, List<SaleReturnLine>> returnLines = new LinkedHashMap<>();
    for (SaleReturnLine line : rows.saleReturnLines()) {
      returnLines.computeIfAbsent(line.getReturnId(), ignored -> new ArrayList<>()).add(line);
    }
    List<ReportBooks.SaleReturn> saleReturns = new ArrayList<>();
    for (SaleReturn returned : rows.saleReturns()) {
      Bill bill = bills.get(returned.getBillId());
      List<ReportBooks.ReturnLine> taken = new ArrayList<>();
      for (SaleReturnLine line : returnLines.getOrDefault(returned.getId(), List.of())) {
        taken.add(
            new ReportBooks.ReturnLine(line.getBillPosition(), line.getQty(), line.getAmount()));
      }
      saleReturns.add(
          new ReportBooks.SaleReturn(
              returned.getBillId(),
              returned.getCode(),
              bill == null ? "" : bill.getNumber(),
              bill == null ? "" : bill.getPatientName(),
              bill == null ? "" : bill.getPatientPhone(),
              bill == null ? "cash" : bill.getTender(),
              returned.getRecordedAt(),
              clock.date(returned.getRecordedAt()),
              returned.getAmount(),
              List.copyOf(taken)));
    }
    Map<String, String> supplierByCode = new LinkedHashMap<>();
    Map<String, String> gstinByCode = new LinkedHashMap<>();
    Map<UUID, String> supplierById = new LinkedHashMap<>();
    for (Distributor distributor : rows.distributors()) {
      supplierByCode.put(distributor.getCode(), distributor.getName());
      String gstin = distributor.draft().gstin();
      gstinByCode.put(distributor.getCode(), gstin == null ? "" : gstin);
      supplierById.put(distributor.getId(), distributor.getName());
    }
    Map<UUID, List<PurchaseLine>> purchaseLines = new LinkedHashMap<>();
    for (PurchaseLine line : rows.purchaseLines()) {
      purchaseLines.computeIfAbsent(line.getPurchaseId(), ignored -> new ArrayList<>()).add(line);
    }
    List<ReportBooks.Purchase> purchases = new ArrayList<>();
    for (Purchase purchase : rows.purchases()) {
      List<ReportBooks.PurchaseLine> taken = new ArrayList<>();
      for (PurchaseLine line : purchaseLines.getOrDefault(purchase.getId(), List.of())) {
        taken.add(
            new ReportBooks.PurchaseLine(
                line.getPosition(),
                line.getProductId(),
                line.getQty(),
                line.getFreeQty(),
                line.getRate(),
                line.getGst()));
      }
      String supplier = supplierByCode.get(purchase.getDistributorCode());
      String gstin = gstinByCode.getOrDefault(purchase.getDistributorCode(), "");
      purchases.add(
          new ReportBooks.Purchase(
              purchase.getCode(),
              supplier == null ? purchase.getDistributorCode() : supplier,
              purchase.getInvoiceNo(),
              purchase.getRecordedAt(),
              clock.date(purchase.getRecordedAt()),
              purchase.getLedgerAmount(),
              List.copyOf(taken),
              gstin,
              purchase.getInvoiceDate() == null
                  ? clock.date(purchase.getRecordedAt())
                  : purchase.getInvoiceDate()));
    }
    Map<String, String> purchaseCode = new LinkedHashMap<>();
    for (Purchase purchase : rows.purchases()) {
      purchaseCode.put(purchase.getCode(), supplierByCode.get(purchase.getDistributorCode()));
    }
    Map<UUID, List<PurchaseReturnLine>> returnedLines = new LinkedHashMap<>();
    for (PurchaseReturnLine line : rows.purchaseReturnLines()) {
      returnedLines.computeIfAbsent(line.getReturnId(), ignored -> new ArrayList<>()).add(line);
    }
    List<ReportBooks.PurchaseReturn> purchaseReturns = new ArrayList<>();
    for (PurchaseReturn returned : rows.purchaseReturns()) {
      List<ReportBooks.PurchaseReturnLine> taken = new ArrayList<>();
      for (PurchaseReturnLine line : returnedLines.getOrDefault(returned.getId(), List.of())) {
        taken.add(
            new ReportBooks.PurchaseReturnLine(
                line.getPosition(), line.getQty(), line.getFreeQty()));
      }
      String supplier = purchaseCode.get(returned.getPurchaseCode());
      purchaseReturns.add(
          new ReportBooks.PurchaseReturn(
              returned.getCode(),
              returned.getPurchaseCode(),
              supplier == null ? returned.getPurchaseCode() : supplier,
              returned.getRecordedAt(),
              clock.date(returned.getRecordedAt()),
              returned.getLedgerAmount(),
              List.copyOf(taken)));
    }
    List<ReportBooks.Expense> expenses = new ArrayList<>();
    for (Expense expense : rows.expenses()) {
      expenses.add(
          new ReportBooks.Expense(
              expense.getNumber(),
              expense.getSpentOn(),
              expense.getParty(),
              expense.getCategory(),
              expense.getPaymentMode(),
              expense.getAmount(),
              expense.getGst()));
    }
    List<ReportBooks.Repayment> repayments = new ArrayList<>();
    for (CreditRepayment repayment : rows.repayments()) {
      repayments.add(
          new ReportBooks.Repayment(
              repayment.getCode(),
              repayment.getPhone(),
              repayment.getRecordedAt(),
              clock.date(repayment.getRecordedAt()),
              repayment.getAmount(),
              repayment.getMode()));
    }
    List<ReportBooks.Payment> payments = new ArrayList<>();
    for (DistributorTransaction transaction : rows.transactions()) {
      if (!DistributorRules.PAYMENT.equals(transaction.getType())) {
        continue;
      }
      String party = supplierById.get(transaction.getDistributorId());
      payments.add(
          new ReportBooks.Payment(
              transaction.getCode(),
              party == null ? "Distributor" : party,
              transaction.getRecordedAt(),
              clock.date(transaction.getRecordedAt()),
              java.math.BigDecimal.valueOf(transaction.getAmountRupees()),
              transaction.getMode()));
    }
    Map<String, List<InventoryBatch>> batches = new LinkedHashMap<>();
    for (InventoryBatch batch : rows.batches()) {
      batches.computeIfAbsent(batch.getProductId(), ignored -> new ArrayList<>()).add(batch);
    }
    List<ReportBooks.Product> products = new ArrayList<>();
    for (InventoryProduct product : rows.products()) {
      List<ReportBooks.Batch> held = new ArrayList<>();
      for (InventoryBatch batch : batches.getOrDefault(product.getProductId(), List.of())) {
        held.add(
            new ReportBooks.Batch(
                batch.getBatchNo(),
                batch.getExpiry(),
                batch.getQty(),
                batch.getRate(),
                batch.getMrp(),
                batch.getGst()));
      }
      products.add(
          new ReportBooks.Product(
              product.getProductId(),
              product.getName(),
              product.getPack(),
              product.getType(),
              product.getReorderLevel(),
              product.getRack(),
              product.getHsn(),
              List.copyOf(held)));
    }
    List<ReportBooks.Offer> offers = new ArrayList<>();
    for (Offer offer : rows.offers()) {
      if (!offer.isActive()) {
        continue;
      }
      offers.add(
          new ReportBooks.Offer(
              offer.getCode(),
              offer.getDiscountType(),
              offer.getDiscountValue(),
              offer.getScope(),
              offer.getProductId()));
    }
    List<ReportBooks.Udhaar> udhaar = new ArrayList<>();
    for (PatientUdhaar bill : rows.udhaar()) {
      udhaar.add(
          new ReportBooks.Udhaar(
              bill.getPhone(),
              bill.getNumber(),
              bill.getSoldAt(),
              clock.date(bill.getSoldAt()),
              bill.getPayable(),
              bill.getReturned()));
    }
    Map<UUID, String> phoneByHospital = new LinkedHashMap<>();
    Map<UUID, String> nameByHospital = new LinkedHashMap<>();
    for (Bill bill : rows.bills()) {
      if (!BillRules.HOSPITAL.equals(bill.getChannel()) || bill.getHospitalId() == null) {
        continue;
      }
      phoneByHospital.putIfAbsent(bill.getHospitalId(), bill.getPatientPhone());
      nameByHospital.putIfAbsent(bill.getHospitalId(), bill.getPatientName());
    }
    Map<UUID, Hospital> hospitalById = new LinkedHashMap<>();
    for (Hospital hospital : rows.hospitals()) {
      hospitalById.put(hospital.getId(), hospital);
    }
    List<ReportBooks.HospitalReceipt> hospitalReceipts = new ArrayList<>();
    for (HospitalRepayment repayment : rows.hospitalRepayments()) {
      UUID hospitalId = repayment.getHospitalId();
      Hospital hospital = hospitalById.get(hospitalId);
      // shortcut: one phone per receipt, the newest hospital bill. A later rename splits the party
      // row.
      String phone = phoneByHospital.get(hospitalId);
      if (phone == null && hospital != null) {
        phone = hospital.getPhone();
      }
      String party = hospital == null ? nameByHospital.get(hospitalId) : hospital.getName();
      hospitalReceipts.add(
          new ReportBooks.HospitalReceipt(
              hospitalId,
              repayment.getCode(),
              party == null ? "Hospital" : party,
              phone == null ? "" : phone,
              repayment.getRecordedAt(),
              clock.date(repayment.getRecordedAt()),
              repayment.getAmount(),
              repayment.getMode()));
    }
    Map<UUID, List<DistributorRules.Line>> ledger = new LinkedHashMap<>();
    for (DistributorTransaction transaction : rows.transactions()) {
      ledger
          .computeIfAbsent(transaction.getDistributorId(), ignored -> new ArrayList<>())
          .add(new DistributorRules.Line(transaction.getType(), transaction.getAmountRupees()));
    }
    List<ReportBooks.Supplier> suppliers = new ArrayList<>();
    for (Distributor distributor : rows.distributors()) {
      String gstin = distributor.draft().gstin();
      suppliers.add(
          new ReportBooks.Supplier(
              distributor.getCode(),
              distributor.getName(),
              gstin == null ? "" : gstin,
              distributor.draft().phone() == null ? "" : distributor.draft().phone(),
              DistributorRules.outstanding(
                  distributor.draft().openingBalanceRupees(),
                  ledger.getOrDefault(distributor.getId(), List.of()))));
    }
    return new ReportBooks(
        List.copyOf(saleBills),
        List.copyOf(saleReturns),
        List.copyOf(purchases),
        List.copyOf(purchaseReturns),
        List.copyOf(expenses),
        List.copyOf(repayments),
        List.copyOf(payments),
        List.copyOf(products),
        List.copyOf(offers),
        List.copyOf(udhaar),
        List.copyOf(hospitalReceipts),
        List.copyOf(suppliers));
  }

  private static Map<UUID, List<BillLine>> groupLines(List<BillLine> lines) {
    Map<UUID, List<BillLine>> grouped = new LinkedHashMap<>();
    for (BillLine line : lines) {
      grouped.computeIfAbsent(line.getBillId(), ignored -> new ArrayList<>()).add(line);
    }
    return grouped;
  }
}
