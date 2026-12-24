package in.medmate.pharmacy.application.oversight;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import in.medmate.pharmacy.application.dashboard.DashboardHome.Snapshot;
import in.medmate.pharmacy.application.oversight.InsightHome.Fleet;
import in.medmate.pharmacy.application.oversight.InsightHome.Outlet;
import in.medmate.pharmacy.application.oversight.InsightHome.Profile;
import in.medmate.pharmacy.application.oversight.InsightHome.Row;
import in.medmate.pharmacy.application.reports.ReportBooks;
import in.medmate.pharmacy.application.reports.ReportBooks.Batch;
import in.medmate.pharmacy.application.reports.ReportBooks.Product;
import in.medmate.pharmacy.application.reports.ReportHome;
import in.medmate.pharmacy.application.reports.ReportService;
import in.medmate.pharmacy.domain.identity.Pharmacy;
import in.medmate.pharmacy.domain.reports.ReportMoney;
import in.medmate.pharmacy.persistence.billing.BillRepository;
import in.medmate.pharmacy.persistence.billing.LatestSale;
import in.medmate.pharmacy.persistence.billing.PayableTotal;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.persistence.support.OpenCase;
import in.medmate.pharmacy.persistence.support.SupportCaseRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class InsightServiceTest {

  private static final UUID ALPHA = UUID.fromString("00000000-0000-4000-8000-000000000001");
  private static final UUID BETA = UUID.fromString("00000000-0000-4000-8000-000000000002");
  private static final Instant SOLD_AT = Instant.parse("2026-12-01T00:00:00Z");

  private final PharmacyRepository pharmacies = mock(PharmacyRepository.class);
  private final BillRepository bills = mock(BillRepository.class);
  private final SupportCaseRepository cases = mock(SupportCaseRepository.class);
  private final ReportService reports = mock(ReportService.class);
  private final AppClock clock =
      new AppClock(Clock.fixed(Instant.parse("2026-12-13T08:00:00Z"), ZoneId.of("Asia/Kolkata")));
  private final InsightService service =
      new InsightService(pharmacies, bills, cases, reports, clock);

  @BeforeEach
  void emptyFleet() {
    when(pharmacies.findAll()).thenReturn(List.of());
    when(bills.latestSales()).thenReturn(List.of());
    when(bills.payableTotals()).thenReturn(List.of());
    when(cases.openCases()).thenReturn(List.of());
  }

  @AfterEach
  void clear() {
    CurrentPrincipal.clear();
  }

  @Test
  void aPharmacyOwnerIsForbiddenAndAnExpiredBatchIsNotExpiring() {
    new InsightHome();
    actor(AccountKind.PHARMACY_OWNER, false, UUID.randomUUID());
    assertThatThrownBy(service::list)
        .isInstanceOf(ApiException.class)
        .hasMessage(InsightHome.CANNOT_READ)
        .extracting(exception -> ((ApiException) exception).getStatus())
        .isEqualTo(HttpStatus.FORBIDDEN);
    assertThatThrownBy(() -> service.one(ALPHA)).hasMessage(InsightHome.CANNOT_READ);

    actor(AccountKind.CUSTOMER, false, null);
    assertThatThrownBy(service::list).hasMessage(InsightHome.CANNOT_READ);
    actor(AccountKind.PHARMACY_STAFF, false, UUID.randomUUID());
    assertThatThrownBy(() -> service.one(ALPHA)).hasMessage(InsightHome.CANNOT_READ);

    actor(AccountKind.ADMIN, false, null);
    when(reports.load(ALPHA)).thenReturn(new ReportHome(books(), 0));
    Snapshot snapshot = service.one(ALPHA);
    assertThat(snapshot.worksheet()).isTrue();
    assertThat(snapshot.disclaimer()).isEqualTo(ReportMoney.DISCLAIMER);
    assertThat(snapshot.range()).isEqualTo("30d");
    assertThat(snapshot.stock().expiring()).isEqualTo(1);
    assertThat(snapshot.stock().expired()).isEqualTo(1);
    assertThat(snapshot.stock().low()).isEqualTo(1);
    assertThat(snapshot.today().sales().inclusive()).isEqualTo("0.00");
    assertThat(snapshot.today().purchases().total()).isEqualTo("0.00");
    assertThat(snapshot.dues().patients()).isEqualTo("0.00");
    assertThat(snapshot.dues().hospitals()).isEqualTo("0.00");
    assertThat(snapshot.dues().distributors()).isZero();
  }

  @Test
  void platformStaffListsOutletsAndADisabledAdminIsForbidden() {
    actor(AccountKind.ADMIN, true, null);
    assertThatThrownBy(service::list).hasMessage(InsightHome.CANNOT_READ);

    actor(AccountKind.PLATFORM_STAFF, false, null, "compliance");
    Fleet empty = service.list();
    assertThat(empty.outlets()).isEmpty();
    assertThat(empty.flagsEnabled().eInvoicing()).isZero();
    assertThat(empty.flagsEnabled().looseSelling()).isZero();
    assertThat(empty.flagsEnabled().note()).isEqualTo(InsightHome.FLAG_NOTE);

    Pharmacy alphaPharmacy = pharmacy(ALPHA, "Alpha", "approved", true, false);
    Pharmacy betaPharmacy = pharmacy(BETA, "Beta", "incomplete", false, true);
    when(pharmacies.findAll()).thenReturn(List.of(alphaPharmacy, betaPharmacy));
    when(bills.latestSales()).thenReturn(List.of(new LatestSale(ALPHA, SOLD_AT)));
    when(bills.payableTotals())
        .thenReturn(List.of(new PayableTotal(ALPHA, new BigDecimal("40.00"))));
    when(cases.openCases()).thenReturn(List.of(new OpenCase(BETA, 2L)));

    Fleet fleet = service.list();
    assertThat(fleet.outlets()).extracting(Outlet::pharmacyId).containsExactly(ALPHA, BETA);
    Outlet alpha = fleet.outlets().get(0);
    assertThat(alpha.rank()).isEqualTo(1);
    assertThat(alpha.name()).isEqualTo("Alpha");
    assertThat(alpha.approvalStatus()).isEqualTo("approved");
    assertThat(alpha.lastActivity()).isEqualTo(SOLD_AT);
    assertThat(alpha.openSupportCases()).isZero();
    Outlet beta = fleet.outlets().get(1);
    assertThat(beta.rank()).isEqualTo(2);
    assertThat(beta.approvalStatus()).isEqualTo("incomplete");
    assertThat(beta.lastActivity()).isNull();
    assertThat(beta.openSupportCases()).isEqualTo(2);
    assertThat(fleet.flagsEnabled().eInvoicing()).isEqualTo(1);
    assertThat(fleet.flagsEnabled().looseSelling()).isEqualTo(1);
    assertThat(fleet.board().total()).isEqualTo(2);
    assertThat(fleet.board().approved()).isEqualTo(1);
    assertThat(fleet.board().other()).isEqualTo(1);
    assertThat(fleet.board().payable())
        .extracting(InsightHome.Rank::value)
        .containsExactly("40.00");

    // 01 AC-3: support gets the outlets, but nothing that shows what they sell.
    clearInvocations(bills);
    actor(AccountKind.PLATFORM_STAFF, false, null, "support");
    Fleet basic = service.list();
    assertThat(basic.outlets()).hasSize(2);
    assertThat(basic.board().payable()).isEmpty();
    verify(bills, never()).payableTotals();
    assertThatThrownBy(() -> service.one(ALPHA)).hasMessage(InsightHome.CANNOT_READ);

    assertThat(fleet.board().tickets()).extracting(InsightHome.Rank::value).containsExactly("2");
    assertThat(fleet.board().daysToSubmit()).isNull();
  }

  @Test
  void boardFoldsSlicesAndCapsQuietOutlets() {
    Instant created = Instant.parse("2026-01-01T00:00:00Z");
    List<Row> rows = new ArrayList<>();
    String[] statuses = {
      "approved", "pending_compliance", "pending_admin", "rejected", "incomplete", null
    };
    for (int index = 0; index < statuses.length; index++) {
      rows.add(
          new Row(
              id(index + 1),
              "N" + index,
              statuses[index],
              index == 0 ? null : SOLD_AT,
              index == 1 ? 3 : 0,
              index == 2 ? null : new BigDecimal(index == 3 ? "0.00" : "5.00"),
              false,
              false,
              new Profile(
                  "City" + index,
                  index == 4 ? "  " : "retail",
                  null,
                  index == 0,
                  index == 1,
                  false,
                  created,
                  index == 5 ? created.minusSeconds(1) : created.plus(index, ChronoUnit.DAYS))));
    }
    rows.add(
        new Row(
            id(7),
            "Late",
            "approved",
            SOLD_AT,
            0,
            new BigDecimal("8.00"),
            false,
            false,
            new Profile(
                "City6",
                "retail",
                null,
                false,
                false,
                false,
                created,
                created.plus(8, ChronoUnit.DAYS))));
    rows.add(
        new Row(id(8), "Bare", "approved", null, 0, new BigDecimal("1.00"), false, false, null));
    Fleet fleet = InsightHome.fleet(rows);
    assertThat(fleet.board().approved()).isEqualTo(3);
    assertThat(fleet.board().pendingCompliance()).isEqualTo(1);
    assertThat(fleet.board().pendingAdmin()).isEqualTo(1);
    assertThat(fleet.board().rejected()).isEqualTo(1);
    assertThat(fleet.board().other()).isEqualTo(2);
    assertThat(fleet.board().byCity()).hasSize(6);
    assertThat(fleet.board().byCity().get(5).label()).isEqualTo("Other");
    assertThat(fleet.board().byType()).extracting(InsightHome.Slice::label).contains("Unknown");
    assertThat(fleet.board().daysToSubmit()).isEqualTo("2");
    assertThat(fleet.board().onlineOrders()).isEqualTo(1);
    assertThat(fleet.board().kiosk()).isEqualTo(1);
    assertThat(fleet.board().quiet()).isNotEmpty();

    List<Row> quiet = new ArrayList<>();
    for (int index = 0; index < 6; index++) {
      quiet.add(
          new Row(
              id(index + 1),
              "Q" + index,
              "approved",
              null,
              1,
              new BigDecimal("9.00"),
              false,
              false,
              profile("Pune")));
    }
    Fleet capped = InsightHome.fleet(quiet);
    assertThat(capped.board().dormant()).isEqualTo(6);
    assertThat(capped.board().quiet()).hasSize(5);
    assertThat(capped.board().payable()).hasSize(5);
    assertThat(capped.board().tickets()).hasSize(5);

    Fleet odd =
        InsightHome.fleet(
            List.of(
                new Row(
                    id(1),
                    "Odd",
                    "approved",
                    SOLD_AT,
                    0,
                    new BigDecimal("-1.00"),
                    false,
                    false,
                    new Profile(
                        "Pune",
                        "retail",
                        "gst",
                        false,
                        false,
                        false,
                        created,
                        created.plus(1, ChronoUnit.DAYS))),
                new Row(
                    id(2),
                    "Open",
                    "approved",
                    SOLD_AT,
                    0,
                    new BigDecimal("0.00"),
                    false,
                    false,
                    new Profile("Pune", "retail", "gst", false, false, false, created, null))));
    assertThat(odd.board().daysToSubmit()).isEqualTo("1");
    assertThat(odd.board().payable()).isEmpty();
  }

  @Test
  void tiedPayableRanksTheLowerPharmacyIdFirst() {
    Fleet fleet =
        InsightHome.fleet(
            List.of(row(BETA, new BigDecimal("10.00")), row(ALPHA, new BigDecimal("10.00"))));
    assertThat(fleet.outlets()).extracting(Outlet::pharmacyId).containsExactly(ALPHA, BETA);
    assertThat(fleet.outlets()).extracting(Outlet::rank).containsExactly(1, 2);
  }

  private static Row row(UUID id, BigDecimal payable) {
    return new Row(id, "Outlet", "approved", null, 0, payable, false, false, profile("Pune"));
  }

  private static Profile profile(String city) {
    return new Profile(city, "retail", "gst", false, false, true, null, null);
  }

  private static UUID id(int index) {
    return UUID.fromString("00000000-0000-4000-8000-00000000000" + index);
  }

  private static Pharmacy pharmacy(
      UUID id, String name, String status, boolean invoicing, boolean loose) {
    Pharmacy pharmacy = mock(Pharmacy.class);
    when(pharmacy.getId()).thenReturn(id);
    when(pharmacy.getName()).thenReturn(name);
    when(pharmacy.reviewStatus()).thenReturn(status);
    when(pharmacy.isEInvoicing()).thenReturn(invoicing);
    when(pharmacy.isLooseSelling()).thenReturn(loose);
    return pharmacy;
  }

  private static ReportBooks books() {
    return new ReportBooks(
        List.of(),
        List.of(),
        List.of(),
        List.of(),
        List.of(),
        List.of(),
        List.of(),
        List.of(
            new Product(
                "para",
                "Paracetamol",
                "",
                "",
                10,
                "",
                "",
                List.of(
                    new Batch(
                        "old", "2026-10", 2, new BigDecimal("1.00"), new BigDecimal("2.00"), 0),
                    new Batch(
                        "now", "2026-12", 1, new BigDecimal("1.00"), new BigDecimal("2.00"), 0),
                    new Batch(
                        "empty",
                        "2026-09",
                        0,
                        new BigDecimal("1.00"),
                        new BigDecimal("2.00"),
                        0)))),
        List.of(),
        List.of(),
        List.of());
  }

  private void actor(AccountKind kind, boolean disabled, UUID pharmacyId, String... roles) {
    CurrentPrincipal.set(
        new Principal(
            UUID.randomUUID(), kind, pharmacyId, disabled, false, null, List.of(), List.of(roles)));
  }
}
