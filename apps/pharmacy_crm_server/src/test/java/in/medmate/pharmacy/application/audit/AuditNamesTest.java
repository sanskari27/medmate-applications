package in.medmate.pharmacy.application.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import in.medmate.pharmacy.domain.audit.AuditEntry;
import in.medmate.pharmacy.domain.audit.StaffAuditRow;
import in.medmate.pharmacy.domain.audit.StaffAuditRow.Origin;
import in.medmate.pharmacy.domain.audit.StaffAuditRow.Person;
import in.medmate.pharmacy.domain.catalog.Drug;
import in.medmate.pharmacy.domain.catalog.Fmcg;
import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.persistence.catalog.DrugRepository;
import in.medmate.pharmacy.persistence.catalog.FmcgRepository;
import in.medmate.pharmacy.persistence.coupons.CouponRepository;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.persistence.riders.RiderProfileRepository;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;

class AuditNamesTest {

  private final AccountRepository accounts = mock(AccountRepository.class);
  private final DrugRepository drugs = mock(DrugRepository.class);
  private final FmcgRepository fmcg = mock(FmcgRepository.class);
  private final AuditNames names =
      new AuditNames(
          accounts,
          mock(RiderProfileRepository.class),
          mock(PharmacyRepository.class),
          mock(CouponRepository.class),
          drugs,
          fmcg);

  private static StaffAuditRow row(AuditEntry entry) {
    return StaffAuditRow.of(
        entry, new Person(null, "System", ""), new Origin(null, null), null, null, Instant.EPOCH);
  }

  @Test
  void aProductShowsTheNameThatCustomersSee() {
    Drug plain = mock(Drug.class);
    when(plain.getProductId()).thenReturn("DR1");
    when(plain.getProductName()).thenReturn("Crocin 650");
    Fmcg shown = mock(Fmcg.class);
    when(shown.getProductId()).thenReturn("OT1");
    when(shown.getProductName()).thenReturn("SOAP 75G");
    when(shown.getDisplayName()).thenReturn("Soap");
    when(drugs.findByProductIdIn(any())).thenReturn(List.of(plain));
    when(fmcg.findByProductIdIn(any())).thenReturn(List.of(shown));
    List<StaffAuditRow> rows =
        List.of(
            row(AuditEntry.of("catalog.change", "product", "DR1")),
            row(AuditEntry.of("catalog.change", "product", "OT1")));

    assertThat(names.records(rows)).isEqualTo(Map.of("DR1", "Crocin 650", "OT1", "Soap"));
  }

  @Test
  void theLogStaysReadableWithoutTheCatalogue() {
    UUID id = UUID.randomUUID();
    when(accounts.findAllById(any()))
        .thenReturn(List.of(new Account(id, "+919800000001", "staff", "Asha", Instant.EPOCH)));
    when(drugs.findByProductIdIn(any())).thenThrow(new DataAccessResourceFailureException("down"));
    List<StaffAuditRow> rows =
        List.of(
            row(AuditEntry.of("catalog.change", "product", "DR1")),
            row(AuditEntry.of("staff.change", "staff", id)));

    assertThat(names.records(rows)).isEqualTo(Map.of(id.toString(), "Asha"));
  }

  @Test
  void onlyIdsInTheValuesAreLookedUp() {
    UUID rider = UUID.randomUUID();
    UUID shop = UUID.randomUUID();
    when(accounts.findAllById(Set.of(rider, shop)))
        .thenReturn(List.of(new Account(rider, "+919800000002", "rider", "Ravi", Instant.EPOCH)));
    StaffAuditRow row =
        row(
            AuditEntry.of("order.reassign", "order", 1)
                .change("riderId", rider, null)
                .change("held", 5, 6)
                .change("title", "x".repeat(36), "Offer")
                .change("lines", null, List.of(Map.of("pharmacyIds", List.of(shop.toString())))));

    assertThat(names.values(row)).isEqualTo(Map.of(rider.toString(), "Ravi"));
  }
}
