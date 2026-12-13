package in.medmate.pharmacy.application.reports;

import in.medmate.pharmacy.domain.distributors.Distributor;
import in.medmate.pharmacy.domain.distributors.DistributorRules;
import in.medmate.pharmacy.domain.distributors.DistributorRules.Line;
import in.medmate.pharmacy.domain.distributors.DistributorTransaction;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class DistributorDues {

  DistributorDues() {}

  public static long owed(
      List<Distributor> distributors, List<DistributorTransaction> transactions) {
    Map<UUID, List<Line>> lines = new LinkedHashMap<>();
    for (DistributorTransaction transaction : transactions) {
      lines
          .computeIfAbsent(transaction.getDistributorId(), ignored -> new ArrayList<>())
          .add(new Line(transaction.getType(), transaction.getAmountRupees()));
    }
    long total = 0;
    for (Distributor distributor : distributors) {
      total +=
          DistributorRules.outstanding(
              distributor.draft().openingBalanceRupees(),
              lines.getOrDefault(distributor.getId(), List.of()));
    }
    return total;
  }
}
