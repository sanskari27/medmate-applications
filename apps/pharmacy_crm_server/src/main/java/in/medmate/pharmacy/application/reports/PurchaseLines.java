package in.medmate.pharmacy.application.reports;

import in.medmate.pharmacy.application.reports.ReportBooks.Purchase;
import in.medmate.pharmacy.application.reports.ReportBooks.PurchaseLine;
import in.medmate.pharmacy.application.reports.ReportBooks.PurchaseReturn;
import in.medmate.pharmacy.application.reports.ReportBooks.PurchaseReturnLine;
import in.medmate.pharmacy.domain.reports.ReportMoney;
import in.medmate.pharmacy.domain.reports.ReportMoney.Split;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public final class PurchaseLines {

  public record Move(
      LocalDate day,
      String productId,
      int qty,
      int freeQty,
      int gst,
      BigDecimal rate,
      BigDecimal discount,
      boolean interstate) {}

  public record Totals(
      BigDecimal taxable,
      BigDecimal cgst,
      BigDecimal sgst,
      BigDecimal igst,
      BigDecimal tax,
      BigDecimal total,
      int qty) {}

  PurchaseLines() {}

  public static List<Move> moves(ReportBooks books) {
    List<Move> moves = new ArrayList<>();
    for (Purchase purchase : books.purchases()) {
      for (PurchaseLine line : purchase.lines()) {
        moves.add(bought(purchase, line));
      }
    }
    for (PurchaseReturn returned : books.purchaseReturns()) {
      Purchase purchase = purchase(books, returned.purchaseCode());
      for (PurchaseReturnLine line : returned.lines()) {
        PurchaseLine source = purchase == null ? null : line(purchase, line.position());
        if (source == null) {
          continue;
        }
        moves.add(sentBack(returned.on(), line, purchase, source));
      }
    }
    return List.copyOf(moves);
  }

  public static Move bought(Purchase purchase, PurchaseLine line) {
    return new Move(
        purchase.on(),
        line.productId(),
        line.qty(),
        line.freeQty(),
        line.gst(),
        line.rate(),
        line.discount(),
        purchase.interstate());
  }

  public static Move sentBack(
      LocalDate day, PurchaseReturnLine line, Purchase purchase, PurchaseLine source) {
    return new Move(
        day,
        source.productId(),
        -line.qty(),
        line.freeQty(),
        source.gst(),
        source.rate(),
        source.discount(),
        purchase.interstate());
  }

  public static Totals of(Move move) {
    return totals(
        ReportMoney.purchase(
            move.rate(),
            move.qty(),
            move.freeQty(),
            move.gst(),
            move.discount(),
            move.interstate()),
        move.qty());
  }

  private static Totals totals(Split split, int qty) {
    return new Totals(
        split.taxable(), split.cgst(), split.sgst(), split.igst(), split.tax(), split.total(), qty);
  }

  public static Totals sum(List<Move> moves) {
    BigDecimal taxable = ReportMoney.ZERO;
    BigDecimal tax = ReportMoney.ZERO;
    BigDecimal igst = ReportMoney.ZERO;
    BigDecimal total = ReportMoney.ZERO;
    int qty = 0;
    for (Move move : moves) {
      Totals one = of(move);
      taxable = ReportMoney.money(taxable.add(one.taxable()));
      tax = ReportMoney.money(tax.add(one.tax()));
      igst = ReportMoney.money(igst.add(one.igst()));
      total = ReportMoney.money(total.add(one.total()));
      qty += one.qty();
    }
    return totals(ReportMoney.split(taxable, tax, igst, total), qty);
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
