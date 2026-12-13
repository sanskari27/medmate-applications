package in.medmate.pharmacy.application.distributors;

import in.medmate.pharmacy.application.distributors.DistributorLedger.LedgerEntry;
import in.medmate.pharmacy.application.distributors.DistributorLedger.Posted;
import in.medmate.pharmacy.domain.distributors.Distributor;
import in.medmate.pharmacy.domain.distributors.DistributorRules;
import in.medmate.pharmacy.domain.distributors.DistributorTransaction;
import in.medmate.pharmacy.persistence.distributors.DistributorRepository;
import in.medmate.pharmacy.persistence.distributors.DistributorTransactionRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import java.util.function.Supplier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DistributorLedgerService implements DistributorLedger {

  private final DistributorRepository distributors;
  private final DistributorTransactionRepository transactions;
  private final PharmacyRepository pharmacies;
  private final AppClock clock;

  public DistributorLedgerService(
      DistributorRepository distributors,
      DistributorTransactionRepository transactions,
      PharmacyRepository pharmacies,
      AppClock clock) {
    this.distributors = distributors;
    this.transactions = transactions;
    this.pharmacies = pharmacies;
    this.clock = clock;
  }

  @Override
  @Transactional
  public Posted post(LedgerEntry entry) {
    pharmacies
        .lockById(entry.pharmacyId())
        .orElseThrow(() -> ApiException.notFound(DistributorRules.PHARMACY_MISSING));
    Distributor distributor =
        distributors
            .findByPharmacyIdAndCode(entry.pharmacyId(), entry.distributorCode())
            .orElseThrow(() -> ApiException.notFound(DistributorRules.MISSING));
    if (!distributor.draft().active()) {
      throw ApiException.badRequest(DistributorRules.INACTIVE);
    }
    check(
        () -> {
          DistributorRules.movement(entry.type(), entry.amountRupees());
          return null;
        });
    int number =
        check(() -> DistributorRules.nextNumber(transactions.codeNumbers(entry.pharmacyId())));
    DistributorTransaction saved =
        transactions.saveAndFlush(
            DistributorTransaction.create(
                entry.pharmacyId(),
                distributor.getId(),
                number,
                entry.type(),
                entry.amountRupees(),
                entry.reference(),
                entry.note(),
                null,
                null,
                entry.actorAccountId(),
                clock.instant()));
    return new Posted(
        saved.getCode(),
        distributor.getCode(),
        saved.getType(),
        saved.getAmountRupees(),
        saved.getRecordedAt());
  }

  private static <T> T check(Supplier<T> call) {
    try {
      return call.get();
    } catch (DistributorRules.Invalid invalid) {
      throw ApiException.badRequest(invalid.getMessage());
    }
  }
}
