package in.medmate.pharmacy.application.riders;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.application.approvals.ApprovalAction;
import in.medmate.pharmacy.application.riders.RiderAdminService.Bonus;
import in.medmate.pharmacy.application.riders.RiderAdminService.Rates;
import in.medmate.pharmacy.domain.audit.AuditEntry;
import in.medmate.pharmacy.domain.identity.StaffRight;
import in.medmate.pharmacy.domain.riders.RiderBonusStage;
import in.medmate.pharmacy.domain.riders.RiderRules;
import in.medmate.pharmacy.domain.riders.RiderRules.Work;
import in.medmate.pharmacy.domain.riders.RiderWorkRates;
import in.medmate.pharmacy.persistence.riders.RiderBonusStageRepository;
import in.medmate.pharmacy.persistence.riders.RiderWorkRatesRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** What riders earn. The rates change only when a second person has approved them. */
@Component
class RiderRates implements ApprovalAction {

  static final String TYPE = "rider.rates";

  private final RiderWorkRatesRepository rates;
  private final RiderBonusStageRepository stages;

  RiderRates(RiderWorkRatesRepository rates, RiderBonusStageRepository stages) {
    this.rates = rates;
    this.stages = stages;
  }

  Rates read() {
    RiderWorkRates row = rates.findById((short) 1).orElse(null);
    List<Bonus> bonuses = new ArrayList<>();
    for (RiderBonusStage stage : stages.findAllByOrderByOrderCountAsc()) {
      bonuses.add(new Bonus(stage.getOrderCount(), RiderRules.rupees(stage.getBonusRupees())));
    }
    return new Rates(
        row == null ? null : money(row.getPerOrderRupees()),
        row == null ? null : money(row.getPerKmRupees()),
        bonuses);
  }

  static Rates of(Work work) {
    return new Rates(
        money(work.perOrderRupees()),
        money(work.perKmRupees()),
        work.dailyBonuses().stream()
            .map(stage -> new Bonus(stage.orderCount(), RiderRules.rupees(stage.bonusRupees())))
            .toList());
  }

  @Override
  public String type() {
    return TYPE;
  }

  @Override
  public String title() {
    return "Change the rider rates";
  }

  @Override
  public StaffRight right() {
    return StaffRight.RIDER_RATES_PREPARE;
  }

  @Override
  public boolean pays() {
    return false;
  }

  @Override
  public Map<String, Object> state(JsonNode values) {
    rates.lock();
    return fields(read());
  }

  @Override
  public void run(Run run) {
    Work work = RiderRules.rates(run.values());
    Rates before = read();
    replace(work, run.at());
    run.audit()
        .accept(
            AuditEntry.of("rider.rates", "rider_rates", "all")
                .change(fields(before), fields(of(work))));
  }

  @Override
  public Sheet sheet(UUID requestId, JsonNode values, JsonNode state) {
    Rates after = of(RiderRules.rates(values));
    // The saved amounts are text with two decimals, which the same reader takes.
    Rates before = of(RiderRules.rates(state));
    List<Change> changes = new ArrayList<>();
    add(changes, "For each order", "money", before.perOrderRupees(), after.perOrderRupees());
    add(changes, "For each kilometre", "money", before.perKmRupees(), after.perKmRupees());
    add(
        changes,
        "Daily bonuses",
        "text",
        words(before.dailyBonuses()),
        words(after.dailyBonuses()));
    return new Sheet(
        List.of(
            Fact.text("Applies to", "Every order that is offered to a rider after the approval")),
        changes,
        List.of(),
        List.of());
  }

  private static void add(
      List<Change> changes, String label, String kind, String before, String after) {
    if (!Objects.equals(before, after)) {
      changes.add(new Change(label, kind, before, after));
    }
  }

  private static String words(List<Bonus> bonuses) {
    return bonuses.isEmpty()
        ? "None"
        : String.join(
            ", ",
            bonuses.stream()
                .map(bonus -> bonus.orderCount() + " orders: ₹" + bonus.bonusRupees())
                .toList());
  }

  private void replace(Work work, Instant now) {
    RiderWorkRates row = rates.lock().orElseGet(() -> RiderWorkRates.open(now));
    row.replace(work.perOrderRupees(), work.perKmRupees(), now);
    rates.save(row);
    // The old rows are loaded by now, so they must leave the session before the same steps return.
    stages.deleteAll();
    stages.flush();
    for (RiderRules.Stage stage : work.dailyBonuses()) {
      stages.save(RiderBonusStage.create(stage.orderCount(), stage.bonusRupees()));
    }
  }

  private static Map<String, Object> fields(Rates rates) {
    Map<String, Object> fields = new LinkedHashMap<>();
    fields.put("perOrderRupees", rates.perOrderRupees());
    fields.put("perKmRupees", rates.perKmRupees());
    fields.put(
        "dailyBonuses",
        rates.dailyBonuses().stream()
            .map(
                bonus ->
                    Map.of("orderCount", bonus.orderCount(), "bonusRupees", bonus.bonusRupees()))
            .toList());
    return fields;
  }

  private static String money(Integer rupees) {
    return rupees == null ? null : RiderRules.rupees(rupees);
  }
}
