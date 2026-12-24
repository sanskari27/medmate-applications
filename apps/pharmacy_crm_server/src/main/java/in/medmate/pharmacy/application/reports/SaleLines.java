package in.medmate.pharmacy.application.reports;

import in.medmate.pharmacy.application.reports.ReportBooks.Bill;
import in.medmate.pharmacy.application.reports.ReportBooks.Line;
import in.medmate.pharmacy.application.reports.ReportBooks.ReturnLine;
import in.medmate.pharmacy.application.reports.ReportBooks.SaleReturn;
import in.medmate.pharmacy.domain.reports.ReportMoney;
import in.medmate.pharmacy.domain.reports.ReportMoney.Split;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public final class SaleLines {

  public record Move(
      LocalDate day,
      String number,
      String phone,
      String party,
      String tender,
      String productId,
      String name,
      int qty,
      int gst,
      BigDecimal inclusive,
      BigDecimal frozenRate,
      BigDecimal collected,
      int looseQty,
      Integer unitsPerPack,
      String channel,
      boolean interstate) {
    public Move(
        LocalDate day,
        String number,
        String phone,
        String party,
        String tender,
        String productId,
        String name,
        int qty,
        int gst,
        BigDecimal inclusive,
        BigDecimal frozenRate,
        BigDecimal collected) {
      this(
          day,
          number,
          phone,
          party,
          tender,
          productId,
          name,
          qty,
          gst,
          inclusive,
          frozenRate,
          collected,
          0,
          null,
          "",
          false);
    }

    public int units() {
      return qty + looseQty;
    }
  }

  public record Totals(
      BigDecimal taxable,
      BigDecimal cgst,
      BigDecimal sgst,
      BigDecimal igst,
      BigDecimal tax,
      BigDecimal inclusive,
      BigDecimal cogs,
      int qty) {}

  SaleLines() {}

  public static List<Move> moves(ReportBooks books) {
    List<Move> moves = new ArrayList<>();
    for (Bill bill : books.postedSales()) {
      for (Line line : bill.lines()) {
        moves.add(move(bill, line));
      }
    }
    for (SaleReturn returned : books.saleReturns()) {
      Bill bill = bill(books, returned.billId());
      if (returned.lines().isEmpty()) {
        BigDecimal inclusive = returned.amount().negate();
        moves.add(
            new Move(
                returned.on(),
                returned.billNumber(),
                returned.phone(),
                returned.party(),
                returned.tender(),
                "",
                "",
                0,
                0,
                inclusive,
                null,
                collected(bill, inclusive),
                0,
                null,
                bill == null ? "" : bill.channel(),
                interstate(bill)));
        continue;
      }
      for (ReturnLine line : returned.lines()) {
        Line sold = bill == null ? null : line(bill, line.billPosition());
        BigDecimal inclusive = line.amount().negate();
        moves.add(
            new Move(
                returned.on(),
                returned.billNumber(),
                returned.phone(),
                returned.party(),
                returned.tender(),
                sold == null ? "" : sold.productId(),
                sold == null ? "" : sold.name(),
                -line.qty(),
                sold == null ? 0 : sold.gst(),
                inclusive,
                sold == null ? null : sold.rate(),
                collected(bill, inclusive),
                -line.looseQty(),
                sold == null ? null : sold.unitsPerPack(),
                bill == null ? "" : bill.channel(),
                interstate(bill)));
      }
    }
    return List.copyOf(moves);
  }

  /** A return whose bill is gone counts as a sale within the state. */
  static boolean interstate(Bill bill) {
    return bill != null && bill.interstate();
  }

  public static Totals of(Move move) {
    return totals(
        ReportMoney.sale(move.inclusive(), move.gst(), move.interstate()),
        ReportMoney.cogs(move.frozenRate(), move.qty(), move.looseQty(), move.unitsPerPack()),
        move.units());
  }

  private static Totals totals(Split split, BigDecimal cogs, int qty) {
    return new Totals(
        split.taxable(),
        split.cgst(),
        split.sgst(),
        split.igst(),
        split.tax(),
        split.total(),
        cogs,
        qty);
  }

  public static Totals sum(List<Move> moves) {
    BigDecimal taxable = ReportMoney.ZERO;
    BigDecimal tax = ReportMoney.ZERO;
    BigDecimal igst = ReportMoney.ZERO;
    BigDecimal inclusive = ReportMoney.ZERO;
    BigDecimal cogs = ReportMoney.ZERO;
    int qty = 0;
    for (Move move : moves) {
      Totals one = of(move);
      taxable = ReportMoney.money(taxable.add(one.taxable()));
      tax = ReportMoney.money(tax.add(one.tax()));
      igst = ReportMoney.money(igst.add(one.igst()));
      inclusive = ReportMoney.money(inclusive.add(one.inclusive()));
      cogs = ReportMoney.money(cogs.add(one.cogs()));
      qty += one.qty();
    }
    return totals(ReportMoney.split(taxable, tax, igst, inclusive), cogs, qty);
  }

  private static Move move(Bill bill, Line line) {
    return new Move(
        bill.soldOn(),
        bill.number(),
        bill.phone(),
        bill.party(),
        bill.tender(),
        line.productId(),
        line.name(),
        line.qty(),
        line.gst(),
        line.amount(),
        line.rate(),
        collected(bill, line.amount()),
        line.looseQty(),
        line.unitsPerPack(),
        bill.channel(),
        bill.interstate());
  }

  private static BigDecimal collected(Bill bill, BigDecimal inclusive) {
    if (bill == null) {
      return inclusive;
    }
    return ReportMoney.collected(bill.payable(), bill.paid(), inclusive);
  }

  private static Bill bill(ReportBooks books, java.util.UUID id) {
    for (Bill bill : books.bills()) {
      if (bill.id().equals(id)) {
        return bill;
      }
    }
    return null;
  }

  private static Line line(Bill bill, int position) {
    for (Line line : bill.lines()) {
      if (line.position() == position) {
        return line;
      }
    }
    return null;
  }
}
