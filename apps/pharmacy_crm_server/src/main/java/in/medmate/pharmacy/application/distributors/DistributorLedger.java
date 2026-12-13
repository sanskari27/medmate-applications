package in.medmate.pharmacy.application.distributors;

import java.time.Instant;
import java.util.UUID;

public interface DistributorLedger {

  Posted post(LedgerEntry entry);

  record LedgerEntry(
      UUID pharmacyId,
      UUID actorAccountId,
      String distributorCode,
      String type,
      int amountRupees,
      String reference,
      String note) {}

  record Posted(
      String code, String distributorCode, String type, int amountRupees, Instant recordedAt) {}
}
