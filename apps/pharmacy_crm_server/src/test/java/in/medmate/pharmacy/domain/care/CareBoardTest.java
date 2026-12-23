package in.medmate.pharmacy.domain.care;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import in.medmate.pharmacy.application.care.CareViews;
import in.medmate.pharmacy.domain.care.CareBoard.DoseRow;
import in.medmate.pharmacy.domain.care.CareBoard.MedicineRow;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CareBoardTest {

  private static final LocalDate TODAY = LocalDate.of(2026, 12, 8);
  private static final Instant NOW = Instant.parse("2026-12-08T04:30:00Z");
  private static final UUID LOW = UUID.fromString("00000000-0000-4000-8000-000000000001");
  private static final UUID HIGH = UUID.fromString("00000000-0000-4000-8000-000000000002");
  private static final UUID SAME = UUID.fromString("00000000-0000-4000-8000-000000000003");
  private static final UUID LATER = UUID.fromString("00000000-0000-4000-8000-000000000004");

  @Test
  void boardWindowAndStockDelta() {
    new CareBoard();
    List<LocalDate> days = CareBoard.window(TODAY);
    assertThat(days).hasSize(7);
    assertThat(days.get(0)).isEqualTo(TODAY.minusDays(6));
    assertThat(days.get(6)).isEqualTo(TODAY);
    assertThat(CareBoard.selected(TODAY, null)).isEqualTo(TODAY);
    assertThat(CareBoard.selected(TODAY, "  ")).isEqualTo(TODAY);
    assertThat(CareBoard.selected(TODAY, " 2026-12-02 ")).isEqualTo(TODAY.minusDays(6));
    assertThatThrownBy(() -> CareBoard.selected(TODAY, "08-12-2026"))
        .isInstanceOf(Invalid.class)
        .hasMessage("Date must be yyyy-mm-dd");
    assertThatThrownBy(() -> CareBoard.selected(TODAY, "2026-12-01"))
        .hasMessage("Choose a day from this week");
    assertThatThrownBy(() -> CareBoard.selected(TODAY, "2026-12-09"))
        .hasMessage("Choose a day from this week");

    assertThat(CareBoard.delta("pending", "taken", decimal("5"), decimal("2"), null))
        .isEqualTo(new CareBoard.Delta("taken", decimal("-2"), decimal("2")));
    assertThat(
            CareBoard.delta("pending", "taken", decimal("1"), decimal("10"), null).unitsRemoved())
        .isEqualByComparingTo("1");
    assertThat(CareBoard.delta("pending", "taken", decimal("1"), decimal("0"), null).change())
        .isEqualByComparingTo("0");
    assertThat(CareBoard.delta("pending", "skipped", decimal("1"), decimal("10"), null).change())
        .isEqualByComparingTo("0");
    assertThat(CareBoard.delta("taken", "pending", decimal("1"), decimal("10"), null).change())
        .isEqualByComparingTo("0");
    assertThat(
            CareBoard.delta("taken", "pending", decimal("1"), decimal("10"), decimal("0.40"))
                .change())
        .isEqualByComparingTo("0.40");
    assertThat(CareBoard.delta("skipped", "pending", decimal("1"), decimal("10"), null).status())
        .isEqualTo("pending");
    assertThat(CareBoard.delta("taken", "skipped", decimal("1"), decimal("10"), decimal("1")))
        .isNull();
    assertThat(CareBoard.delta("taken", "taken", decimal("1"), decimal("10"), decimal("1")))
        .isNull();
    assertThat(CareBoard.delta("pending", "nope", decimal("1"), decimal("10"), null)).isNull();
    assertThat(CareBoard.delta("skipped", "taken", decimal("1"), decimal("10"), null)).isNull();
  }

  @Test
  void courseSupplySlotsAndLabels() {
    assertThat(CareBoard.selfName(null)).isEqualTo("You");
    assertThat(CareBoard.selfName("  ")).isEqualTo("You");
    assertThat(CareBoard.selfName("  Asha  ")).isEqualTo("Asha");
    assertThat(CareBoard.selfName("n".repeat(81))).hasSize(80);
    assertThat(CareBoard.age(62, null, TODAY)).isEqualTo(62);
    assertThat(CareBoard.age(null, null, TODAY)).isNull();
    assertThat(CareBoard.age(null, TODAY.plusDays(1), TODAY)).isNull();
    assertThat(CareBoard.age(null, LocalDate.of(2000, 1, 1), TODAY)).isEqualTo(26);
    assertThat(CareBoard.age(null, LocalDate.of(2000, 12, 31), TODAY)).isEqualTo(25);

    assertThat(CareBoard.serves(TODAY.minusDays(1), TODAY, null, "1111111")).isFalse();
    assertThat(CareBoard.serves(TODAY.plusDays(1), TODAY, TODAY, "1111111")).isFalse();
    assertThat(CareBoard.serves(TODAY, TODAY, null, "0000001")).isFalse();
    assertThat(CareBoard.serves(TODAY, TODAY, TODAY, "0100000")).isTrue();
    assertThat(CareBoard.completeEndsOn(TODAY.minusDays(2), TODAY.minusDays(1), TODAY))
        .isEqualTo(TODAY.minusDays(1));
    assertThat(CareBoard.completeEndsOn(TODAY, TODAY, TODAY)).isEqualTo(TODAY);
    assertThat(CareBoard.completeEndsOn(TODAY.plusDays(3), TODAY.plusDays(9), TODAY))
        .isEqualTo(TODAY.plusDays(3));
    assertThat(CareBoard.completeEndsOn(TODAY.minusDays(1), null, TODAY)).isEqualTo(TODAY);
    assertThat(CareBoard.runAt(TODAY, LocalTime.of(20, 0)))
        .isEqualTo(Instant.parse("2026-12-08T14:30:00Z"));

    assertThat(CareBoard.supplyDays(decimal("10"), decimal("1"), "1111111", 2)).isEqualTo(5);
    assertThat(CareBoard.supplyDays(decimal("4"), decimal("1"), "1010000", 1)).isEqualTo(14);
    assertThat(CareBoard.supplyDays(decimal("4"), decimal("1"), "0000000", 1)).isZero();
    assertThat(CareBoard.supplyDays(decimal("4"), decimal("0"), "1111111", 1)).isZero();
    assertThat(CareBoard.slot(LocalTime.of(4, 59))).isEqualTo("night");
    assertThat(CareBoard.slot(LocalTime.of(5, 0))).isEqualTo("morning");
    assertThat(CareBoard.slot(LocalTime.of(11, 59))).isEqualTo("morning");
    assertThat(CareBoard.slot(LocalTime.NOON)).isEqualTo("afternoon");
    assertThat(CareBoard.slot(LocalTime.of(16, 59))).isEqualTo("afternoon");
    assertThat(CareBoard.slot(LocalTime.of(17, 0))).isEqualTo("evening");
    assertThat(CareBoard.slot(LocalTime.of(21, 59))).isEqualTo("evening");
    assertThat(CareBoard.slot(LocalTime.of(22, 0))).isEqualTo("night");
    assertThat(CareBoard.plain(new BigDecimal("10"))).isEqualTo("10");
    assertThat(CareBoard.plain(new BigDecimal("1.50"))).isEqualTo("1.5");
    assertThat(CareBoard.timeLabel(LocalTime.MIDNIGHT)).isEqualTo("12:00 am");
    assertThat(CareBoard.timeLabel(LocalTime.of(8, 5))).isEqualTo("8:05 am");
    assertThat(CareBoard.timeLabel(LocalTime.NOON)).isEqualTo("12:00 pm");
    assertThat(CareBoard.timeLabel(LocalTime.of(20, 0))).isEqualTo("8:00 pm");
  }

  @Test
  void presentGroupsTheSelectedDayAndKeepsTodayAsTheHeadline() {
    UUID person = UUID.randomUUID();
    UUID mid = UUID.fromString("00000000-0000-4000-8000-000000000005");
    UUID end = UUID.fromString("00000000-0000-4000-8000-000000000006");
    DoseRow earlierSlot =
        dose(mid, person, "Mid", "1", "tablet", "after", TODAY, LocalTime.of(8, 0), "pending");
    DoseRow half =
        dose(LOW, person, "Half", "0.5", "tablet", "before", TODAY, LocalTime.of(8, 0), "pending");
    DoseRow laterSlot =
        dose(end, person, "End", "1", "tablet", "after", TODAY, LocalTime.of(8, 0), "pending");
    DoseRow laterSame =
        dose(HIGH, person, "Half", "0.5", "tablet", "before", TODAY, LocalTime.of(8, 0), "taken");
    DoseRow evening =
        dose(
            SAME,
            person,
            "Capsule",
            "2",
            "capsule",
            "after",
            TODAY,
            LocalTime.of(20, 0),
            "pending");
    DoseRow afterBest =
        dose(
            UUID.randomUUID(),
            person,
            "After",
            "1",
            "tablet",
            "after",
            TODAY,
            LocalTime.of(21, 0),
            "pending");
    DoseRow night =
        dose(LATER, person, "Syrup", "2", "ml", "any", TODAY, LocalTime.of(23, 30), "skipped");
    DoseRow yesterday =
        dose(
            UUID.randomUUID(),
            person,
            "Old",
            "1",
            "tablet",
            "after",
            TODAY.minusDays(1),
            LocalTime.of(8, 0),
            "taken");
    MedicineRow beta =
        medicine(HIGH, "Beta", null, "5.40", "1", "tablet", "1111111", List.of(LocalTime.of(8, 0)));
    MedicineRow alpha =
        medicine(LOW, "Alpha", "EX", "5", "1", "tablet", "1111111", List.of(LocalTime.of(8, 0)));
    MedicineRow eta =
        medicine(
            UUID.randomUUID(),
            "Eta",
            "EX",
            "5.90",
            "1",
            "tablet",
            "1111111",
            List.of(LocalTime.of(8, 0)));
    MedicineRow gamma =
        medicine(SAME, "Gamma", "EX", "5", "1", "tablet", "1111111", List.of(LocalTime.of(8, 0)));
    MedicineRow aardvark =
        medicine(
            UUID.randomUUID(),
            "Aardvark",
            "EX",
            "5",
            "1",
            "tablet",
            "1111111",
            List.of(LocalTime.of(8, 0)));
    MedicineRow zed =
        medicine(
            UUID.randomUUID(),
            "Zed",
            "EX",
            "1",
            "1",
            "tablet",
            "1111111",
            List.of(LocalTime.of(8, 0)));
    MedicineRow midDays =
        medicine(
            UUID.randomUUID(),
            "Mid",
            "EX",
            "3",
            "1",
            "tablet",
            "1111111",
            List.of(LocalTime.of(8, 0)));
    MedicineRow week =
        medicine(LATER, "Delta", "EX", "4", "1", "tablet", "1010000", List.of(LocalTime.of(8, 0)));
    MedicineRow echo =
        medicine(
            UUID.randomUUID(),
            "Echo",
            "EX",
            "20",
            "1",
            "tablet",
            "1111111",
            List.of(LocalTime.of(8, 0), LocalTime.of(20, 0)));
    MedicineRow plenty =
        medicine(
            UUID.randomUUID(),
            "Plenty",
            "EX",
            "8",
            "1",
            "tablet",
            "1111111",
            List.of(LocalTime.of(8, 0)));

    var board =
        CareViews.present(
            TODAY,
            TODAY,
            NOW,
            person,
            List.of(new CareBoard.Person(person, "Asha", "self")),
            List.of(evening, earlierSlot, half, laterSlot, afterBest, laterSame, night, yesterday),
            List.of(beta, alpha, eta, gamma, aardvark, zed, midDays, week, echo, plenty),
            person);

    assertThat(board.date()).isEqualTo("2026-12-08");
    assertThat(board.today()).isEqualTo("2026-12-08");
    assertThat(board.memberId()).isEqualTo(person);
    assertThat(board.people()).hasSize(1);
    assertThat(board.progress().taken()).isEqualTo(1);
    assertThat(board.progress().total()).isEqualTo(7);
    assertThat(board.progress().percent()).isEqualTo(14);
    assertThat(board.progress().next()).isEqualTo("Half · 8:00 am");
    assertThat(board.week()).hasSize(7);
    assertThat(board.week().get(5).complete()).isTrue();
    assertThat(board.week().get(5).today()).isFalse();
    assertThat(board.week().get(6).weekday()).isEqualTo("Tue");
    assertThat(board.week().get(6).selected()).isTrue();
    assertThat(board.week().get(6).complete()).isFalse();
    assertThat(board.week().get(0).percent()).isZero();
    assertThat(board.week())
        .extracting(CareViews.WeekDay::total)
        .containsExactly(0, 0, 0, 0, 0, 1, 7);
    assertThat(board.groups())
        .extracting(CareViews.Group::slot)
        .containsExactly("morning", "evening", "night");
    assertThat(board.groups().get(0).doses())
        .extracting(CareViews.DoseView::due)
        .containsExactly(true, false, false, false);
    assertThat(board.groups().get(0).doses().get(0).detail()).isEqualTo("½ tablet · before food");
    assertThat(board.groups().get(1).doses().get(0).detail()).isEqualTo("2 capsules · after food");
    assertThat(board.groups().get(2).doses().get(0).detail()).isEqualTo("2 ml · any time");
    assertThat(board.groups().get(0).taken()).isEqualTo(1);
    assertThat(board.lowStock().medicineId()).isEqualTo(zed.id());
    assertThat(board.lowStock().title()).isEqualTo("Zed · 1 left");
    assertThat(board.lowStock().detail()).isEqualTo("About 1 days of supply");
    assertThat(board.medicines())
        .extracting(CareViews.MedicineCard::name)
        .containsExactly(
            "Aardvark", "Alpha", "Beta", "Delta", "Echo", "Eta", "Gamma", "Mid", "Plenty", "Zed");
    assertThat(board.medicines().get(1).summary()).isEqualTo("1 tablet · 8:00 am · Every day");
    assertThat(board.medicines().get(1).stockLine())
        .isEqualTo("5 left · about 5 days · refill soon");
    assertThat(board.medicines().get(3).summary()).isEqualTo("1 tablet · 8:00 am · Mon, Wed");
    assertThat(board.medicines().get(3).stockLine()).isEqualTo("4 left · about 14 days");
    assertThat(board.medicines().get(4).summary())
        .isEqualTo("1 tablet · 8:00 am, 8:00 pm · Every day");
    assertThat(board.prescriptionId()).isEqualTo(person);

    var yesterdayBoard =
        CareViews.present(
            TODAY, TODAY.minusDays(1), NOW, null, List.of(), List.of(evening), List.of(), null);
    assertThat(yesterdayBoard.memberId()).isNull();
    assertThat(yesterdayBoard.progress().next()).isEqualTo("Capsule · 8:00 pm");
    assertThat(yesterdayBoard.groups()).isEmpty();
    assertThat(yesterdayBoard.lowStock()).isNull();
    assertThat(yesterdayBoard.prescriptionId()).isNull();
    assertThat(yesterdayBoard.week().get(6).selected()).isFalse();
    assertThat(yesterdayBoard.groups()).isEmpty();
    var empty = CareViews.present(TODAY, TODAY, NOW, null, List.of(), List.of(), List.of(), null);
    assertThat(empty.progress().next()).isNull();
    assertThat(empty.lowStock()).isNull();
    DoseRow later =
        dose(LOW, person, "Later", "1", "tablet", "after", TODAY, LocalTime.of(20, 0), "pending");
    var notDue =
        CareViews.present(TODAY, TODAY, NOW, null, List.of(), List.of(later), List.of(), null);
    assertThat(notDue.groups().get(0).doses().get(0).due()).isFalse();
    assertThat(notDue.progress().next()).isEqualTo("Later · 8:00 pm");
  }

  private static DoseRow dose(
      UUID id,
      UUID medicineId,
      String name,
      String amount,
      String unit,
      String food,
      LocalDate day,
      LocalTime time,
      String status) {
    return new DoseRow(id, medicineId, name, decimal(amount), unit, food, day, time, status);
  }

  private static MedicineRow medicine(
      UUID id,
      String name,
      String productId,
      String stock,
      String perDose,
      String unit,
      String weekdays,
      List<LocalTime> times) {
    return new MedicineRow(
        id, name, productId, decimal(stock), decimal(perDose), unit, weekdays, times);
  }

  private static BigDecimal decimal(String value) {
    return new BigDecimal(value);
  }
}
