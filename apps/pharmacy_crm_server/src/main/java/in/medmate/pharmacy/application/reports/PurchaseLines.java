package in.medmate.pharmacy.application.reports;

import in.medmate.pharmacy.application.reports.ReportBooks.Purchase;
import in.medmate.pharmacy.application.reports.ReportBooks.PurchaseLine;
import in.medmate.pharmacy.application.reports.ReportBooks.PurchaseReturn;
import in.medmate.pharmacy.application.reports.ReportBooks.PurchaseReturnLine;
import in.medmate.pharmacy.domain.reports.ReportMoney;
import in.medmate.pharmacy.domain.reports.ReportMoney.Split;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public final class PurchaseLines {

  public record Move(
      LocalDate day, String productId, int qty, int freeQty, int gst, BigDecimal rate) {}

  public record Totals(
      BigDecimal taxable,
      BigDecimal cgst,
      BigDecimal sgst,
      BigDecimal tax,
      BigDecimal total,
      int qty) {}

  PurchaseLines() {}

  public static List<Move> moves(ReportBooks books) {
    List<Move> moves = new ArrayList<>();
    for (Purchase purchase : books.purchases()) {
      for (PurchaseLine line : purchase.lines()) {
        moves.add(
            new Move(
                purchase.on(),
                line.productId(),
                line.qty(),
                line.freeQty(),
                line.gst(),
                line.rate()));
      }
    }
    for (PurchaseReturn returned : books.purchaseReturns()) {
      Purchase purchase = purchase(books, returned.purchaseCode());
      for (PurchaseReturnLine line : returned.lines()) {
        PurchaseLine source = purchase == null ? null : line(purchase, line.position());
        if (source == null) {
          continue;
        }
        moves.add(
            new Move(
                returned.on(),
                source.productId(),
                -line.qty(),
                line.freeQty(),
                source.gst(),
                source.rate()));
      }
    }
    return List.copyOf(moves);
  }

  public static Totals of(Move move) {
    Split split = ReportMoney.purchase(move.rate(), move.qty(), move.freeQty(), move.gst());
    return new Totals(
        split.taxable(), split.cgst(), split.sgst(), split.tax(), split.total(), move.qty());
  }

  public static Totals sum(List<Move> moves) {
    BigDecimal taxable = ReportMoney.ZERO;
    BigDecimal tax = ReportMoney.ZERO;
    BigDecimal total = ReportMoney.ZERO;
    int qty = 0;
    for (Move move : moves) {
      Totals one = of(move);
      taxable = ReportMoney.money(taxable.add(one.taxable()));
      tax = ReportMoney.money(tax.add(one.tax()));
      total = ReportMoney.money(total.add(one.total()));
      qty += one.qty();
    }
    BigDecimal cgst = ReportMoney.money(tax.divide(BigDecimal.valueOf(2), 2, RoundingMode.HALF_UP));
    BigDecimal sgst = ReportMoney.money(tax.subtract(cgst));
    return new Totals(taxable, cgst, sgst, tax, total, qty);
  }

  private static Purchase purchase(ReportBooks books, String code) {
    for (Purchase purchase : books.purchases()) {
      if (purchase.code().equals(code)) {
        return purchase;
      }
    }
    return null;
  }

  private static PurchaseLine line(Purchase purchase, int position) {
    for (PurchaseLine line : purchase.lines()) {
      if (line.position() == position) {
        return line;
      }
    }
    return null;
  }
}
