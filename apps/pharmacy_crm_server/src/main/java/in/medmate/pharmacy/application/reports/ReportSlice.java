package in.medmate.pharmacy.application.reports;

import in.medmate.pharmacy.application.reports.ReportBooks.Bill;
import in.medmate.pharmacy.application.reports.ReportBooks.Line;
import in.medmate.pharmacy.application.reports.ReportBooks.Product;
import in.medmate.pharmacy.application.reports.ReportBooks.Purchase;
import in.medmate.pharmacy.application.reports.ReportBooks.SaleReturn;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class ReportSlice {

  ReportSlice() {}

  static ReportBooks keep(
      ReportBooks books, String channel, String tender, String productId, String party) {
    String wantChannel = trim(channel);
    String wantTender = trim(tender);
    String wantProduct = trim(productId);
    String wantParty = trim(party);
    if (wantChannel.isEmpty()
        && wantTender.isEmpty()
        && wantProduct.isEmpty()
        && wantParty.isEmpty()) {
      return books;
    }
    boolean returnsOnly = "return".equalsIgnoreCase(wantTender);
    List<Bill> bills = new ArrayList<>();
    for (Bill bill : books.bills()) {
      if (!wantChannel.isEmpty() && !channelMatch(wantChannel, bill.channel())) {
        continue;
      }
      if (!returnsOnly
          && !wantTender.isEmpty()
          && !wantTender.equalsIgnoreCase(nullToEmpty(bill.tender()))) {
        continue;
      }
      if (!wantParty.isEmpty() && !partyMatch(wantParty, bill.party(), bill.phone())) {
        continue;
      }
      List<Line> lines = lines(bill.lines(), wantProduct);
      if (!wantProduct.isEmpty() && lines.isEmpty()) {
        continue;
      }
      bills.add(
          new Bill(
              bill.id(),
              bill.number(),
              bill.party(),
              bill.phone(),
              bill.channel(),
              bill.hospitalId(),
              bill.tender(),
              bill.soldAt(),
              bill.soldOn(),
              bill.payable(),
              bill.paid(),
              lines,
              bill.fee(),
              bill.discount(),
              bill.prescribedBy(),
              bill.actorAccountId(),
              bill.prescriptionNumber(),
              bill.buyerGstin(),
              bill.interstate()));
    }
    List<SaleReturn> returns = new ArrayList<>();
    for (SaleReturn returned : books.saleReturns()) {
      if (bill(bills, returned.billId()) != null) {
        returns.add(returned);
      }
    }
    List<Purchase> purchases = new ArrayList<>();
    for (Purchase purchase : books.purchases()) {
      if (!wantParty.isEmpty() && !partyMatch(wantParty, purchase.supplier(), purchase.gstin())) {
        continue;
      }
      List<ReportBooks.PurchaseLine> lines = new ArrayList<>();
      for (ReportBooks.PurchaseLine line : purchase.lines()) {
        if (wantProduct.isEmpty() || wantProduct.equals(line.productId())) {
          lines.add(line);
        }
      }
      if (!wantProduct.isEmpty() && lines.isEmpty()) {
        continue;
      }
      purchases.add(
          new Purchase(
              purchase.code(),
              purchase.supplier(),
              purchase.invoiceNo(),
              purchase.at(),
              purchase.on(),
              purchase.ledger(),
              lines,
              purchase.gstin(),
              purchase.invoiceDate(),
              purchase.interstate()));
    }
    List<ReportBooks.PurchaseReturn> purchaseReturns = new ArrayList<>();
    for (ReportBooks.PurchaseReturn returned : books.purchaseReturns()) {
      if (purchase(purchases, returned.purchaseCode()) != null) {
        purchaseReturns.add(returned);
      }
    }
    List<Product> products = new ArrayList<>();
    for (Product product : books.products()) {
      if (wantProduct.isEmpty() || wantProduct.equals(product.id())) {
        products.add(product);
      }
    }
    List<ReportBooks.Movement> movements = new ArrayList<>();
    for (ReportBooks.Movement movement : books.movements()) {
      if (wantProduct.isEmpty() || wantProduct.equals(movement.productId())) {
        movements.add(movement);
      }
    }
    return new ReportBooks(
        List.copyOf(bills),
        List.copyOf(returns),
        List.copyOf(purchases),
        List.copyOf(purchaseReturns),
        books.expenses(),
        books.repayments(),
        books.payments(),
        List.copyOf(products),
        books.offers(),
        books.udhaar(),
        books.hospitalReceipts(),
        books.suppliers(),
        List.copyOf(movements),
        books.cashOpening(),
        books.cashOpeningSet(),
        returnsOnly);
  }

  private static List<Line> lines(List<Line> lines, String productId) {
    if (productId.isEmpty()) {
      return lines;
    }
    List<Line> kept = new ArrayList<>();
    for (Line line : lines) {
      if (productId.equals(line.productId())) {
        kept.add(line);
      }
    }
    return List.copyOf(kept);
  }

  private static Bill bill(List<Bill> bills, java.util.UUID id) {
    for (Bill bill : bills) {
      if (bill.id().equals(id)) {
        return bill;
      }
    }
    return null;
  }

  private static Purchase purchase(List<Purchase> purchases, String code) {
    for (Purchase purchase : purchases) {
      if (purchase.code().equals(code)) {
        return purchase;
      }
    }
    return null;
  }

  private static boolean channelMatch(String want, String channel) {
    if ("retail".equalsIgnoreCase(want)) {
      return !"hospital".equalsIgnoreCase(nullToEmpty(channel));
    }
    return want.equalsIgnoreCase(nullToEmpty(channel));
  }

  private static boolean partyMatch(String want, String name, String extra) {
    String needle = want.toLowerCase(Locale.ROOT);
    return nullToEmpty(name).toLowerCase(Locale.ROOT).contains(needle)
        || nullToEmpty(extra).toLowerCase(Locale.ROOT).contains(needle);
  }

  private static String trim(String value) {
    return value == null ? "" : value.trim();
  }

  private static String nullToEmpty(String value) {
    return value == null ? "" : value;
  }
}
