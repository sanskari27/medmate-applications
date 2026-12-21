package in.medmate.pharmacy.application.hospital;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.application.hospital.HospitalSales.Movement;
import in.medmate.pharmacy.application.hospital.HospitalService.HospitalBody;
import in.medmate.pharmacy.application.hospital.HospitalService.RepaymentBody;
import in.medmate.pharmacy.domain.hospital.Hospital;
import in.medmate.pharmacy.domain.hospital.HospitalRepayment;
import in.medmate.pharmacy.domain.hospital.HospitalRepaymentCounter;
import in.medmate.pharmacy.domain.hospital.HospitalRules;
import in.medmate.pharmacy.domain.identity.Pharmacy;
import in.medmate.pharmacy.persistence.hospital.HospitalRepaymentCounterRepository;
import in.medmate.pharmacy.persistence.hospital.HospitalRepaymentRepository;
import in.medmate.pharmacy.persistence.hospital.HospitalRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

class HospitalServiceTest {

  private static final Instant NOW = Instant.parse("2026-12-13T04:30:00Z");
  private static final ObjectMapper JSON = new ObjectMapper();

  private final HospitalRepository hospitals = mock(HospitalRepository.class);
  private final HospitalRepaymentRepository repayments = mock(HospitalRepaymentRepository.class);
  private final HospitalRepaymentCounterRepository counters =
      mock(HospitalRepaymentCounterRepository.class);
  private final PharmacyRepository pharmacies = mock(PharmacyRepository.class);
  private final HospitalSales sales = mock(HospitalSales.class);
  private final AppClock clock = new AppClock(Clock.fixed(NOW, ZoneId.of("Asia/Kolkata")));
  private final HospitalService service =
      new HospitalService(hospitals, repayments, counters, pharmacies, sales, clock);
  private final UUID accountId = UUID.randomUUID();
  private final UUID pharmacyId = UUID.randomUUID();
  private final List<Hospital> rows = new ArrayList<>();
  private final List<HospitalRepayment> paid = new ArrayList<>();
  private HospitalRepaymentCounter counter;

  @BeforeEach
  void setUp() {
    rows.clear();
    paid.clear();
    counter = null;
    Pharmacy pharmacy = new Pharmacy(pharmacyId, accountId, NOW);
    when(pharmacies.findById(pharmacyId)).thenReturn(Optional.of(pharmacy));
    when(pharmacies.lockById(pharmacyId)).thenReturn(Optional.of(pharmacy));
    when(hospitals.saveAndFlush(any()))
        .thenAnswer(
            invocation -> {
              Hospital row = invocation.getArgument(0);
              if (rows.stream().noneMatch(item -> item.getId().equals(row.getId()))) {
                rows.add(row);
              }
              return row;
            });
    when(hospitals.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    when(hospitals.findByPharmacyIdAndId(any(), any()))
        .thenAnswer(
            invocation ->
                rows.stream()
                    .filter(row -> row.getId().equals(invocation.getArgument(1)))
                    .findFirst());
    when(repayments.findByPharmacyIdAndHospitalIdAndIdempotencyKey(any(), any(), any()))
        .thenAnswer(
            invocation ->
                paid.stream()
                    .filter(row -> row.getIdempotencyKey().equals(invocation.getArgument(2)))
                    .findFirst());
    when(repayments.saveAndFlush(any()))
        .thenAnswer(
            invocation -> {
              paid.add(invocation.getArgument(0));
              return invocation.getArgument(0);
            });
    when(counters.lock(any())).thenAnswer(invocation -> Optional.ofNullable(counter));
    when(counters.saveAndFlush(any()))
        .thenAnswer(
            invocation -> {
              counter = invocation.getArgument(0);
              return counter;
            });
    when(sales.movements(any(), any())).thenReturn(List.of());
    when(hospitals.findByPharmacyIdOrderByNameAsc(any()))
        .thenAnswer(invocation -> List.copyOf(rows));
    when(repayments.findByPharmacyIdAndHospitalIdOrderByRecordedAtDesc(any(), any()))
        .thenAnswer(
            invocation ->
                paid.stream()
                    .filter(row -> row.getHospitalId().equals(invocation.getArgument(1)))
                    .toList());
    CurrentPrincipal.set(
        new Principal(
            accountId,
            AccountKind.PHARMACY_OWNER,
            pharmacyId,
            false,
            false,
            "approved",
            List.of(),
            List.of()));
  }

  @AfterEach
  void clear() {
    CurrentPrincipal.clear();
  }

  @Test
  void saleReturnAndRepaymentMoveTheBalance() throws Exception {
    HospitalBody created =
        service.create(
            JSON.readTree("{\"name\":\"City\",\"phone\":\"9999999999\",\"contactName\":\"Ada\"}"));
    assertThat(created.hospital().outstanding()).isEqualTo("0.00");
    assertThat(created.hospital().advance()).isEqualTo("0.00");
    UUID id = created.hospital().id();
    service.recordSale(pharmacyId, id, new BigDecimal("40.00"));
    assertThat(service.get(id).hospital().outstanding()).isEqualTo("40.00");
    service.recordReturn(pharmacyId, id, new BigDecimal("10.00"));
    assertThat(service.get(id).hospital().outstanding()).isEqualTo("30.00");
    RepaymentBody paid =
        service.repay(
            id, "pay-1", JSON.readTree("{\"amount\":\"40.00\",\"mode\":\"upi\",\"note\":\"ref\"}"));
    assertThat(paid.repayment().code()).isEqualTo("HR-001");
    assertThat(paid.repayment().outstanding()).isEqualTo("0.00");
    assertThat(paid.repayment().advance()).isEqualTo("10.00");
    RepaymentBody retry =
        service.repay(id, "pay-1", JSON.readTree("{\"amount\":\"40.00\",\"mode\":\"upi\"}"));
    assertThat(retry.repayment().code()).isEqualTo("HR-001");
    assertThat(service.get(id).hospital().outstanding()).isEqualTo("0.00");
    assertThat(service.get(id).hospital().advance()).isEqualTo("10.00");
    service.recordSale(pharmacyId, id, new BigDecimal("25.00"));
    assertThat(service.get(id).hospital().outstanding()).isEqualTo("15.00");
    assertThat(service.get(id).hospital().advance()).isEqualTo("0.00");
    assertThat(
            service
                .repay(id, "pay-2", JSON.readTree("{\"amount\":\"15.00\",\"mode\":\"cash\"}"))
                .repayment()
                .code())
        .isEqualTo("HR-002");
  }

  @Test
  void listFiltersNamePhoneAndContact() throws Exception {
    service.create(profile("City Hospital", "9999999999", "Ada"));
    service.create(profile("Other", "8888888888", "Bea"));
    assertThat(service.list(null).hospitals()).hasSize(2);
    assertThat(service.list("  ").hospitals()).hasSize(2);
    assertThat(service.list("city").hospitals())
        .extracting(row -> row.name())
        .containsExactly("City Hospital");
    assertThat(service.list("8888").hospitals())
        .extracting(row -> row.phone())
        .containsExactly("8888888888");
    assertThat(service.list("bea").hospitals())
        .extracting(row -> row.contactName())
        .containsExactly("Bea");
    assertThat(service.list("zzz").hospitals()).isEmpty();
  }

  @Test
  void patchRenamesAndADuplicatePhoneIsRejected() throws Exception {
    UUID id = service.create(profile("City", "9999999999", "Ada")).hospital().id();
    assertThat(service.patch(id, profile("City Care", "9999999999", "Bea")).hospital().name())
        .isEqualTo("City Care");
    doThrow(new DataIntegrityViolationException("phone")).when(hospitals).saveAndFlush(any());
    assertThatThrownBy(() -> service.patch(id, profile("City", "8888888888", "Ada")))
        .isInstanceOf(ApiException.class)
        .hasMessage(HospitalRules.PHONE_USED);
    assertThatThrownBy(() -> service.create(profile("Next", "7777777777", "Cara")))
        .isInstanceOf(ApiException.class)
        .hasMessage(HospitalRules.PHONE_USED);
  }

  @Test
  void ledgerSortsSalesReturnsAndRepayments() throws Exception {
    UUID id = service.create(profile("City", "9999999999", "Ada")).hospital().id();
    service.recordSale(pharmacyId, id, new BigDecimal("40.00"));
    when(sales.movements(pharmacyId, id))
        .thenReturn(
            List.of(
                new Movement("sale", "AAA", "AAA", new BigDecimal("40.00"), NOW.plusSeconds(1)),
                new Movement("return", "RET-1", "AAA", new BigDecimal("10.00"), NOW)));
    service.repay(id, "pay-1", JSON.readTree("{\"amount\":10.5,\"mode\":\"cash\"}"));
    assertThat(service.get(id).transactions())
        .extracting(txn -> txn.number())
        .containsExactly("AAA", "RET-1", "HR-001");
    assertThat(service.buyer(pharmacyId, id).name()).isEqualTo("City");
  }

  @Test
  void repaymentRaceReturnsTheWinnerOrRethrows() throws Exception {
    UUID id = service.create(profile("City", "9999999999", "Ada")).hospital().id();
    service.recordSale(pharmacyId, id, new BigDecimal("40.00"));
    HospitalRepayment winner =
        HospitalRepayment.create(
            pharmacyId,
            id,
            "HR-009",
            HospitalRules.repayment(Map.of("amount", "10.00", "mode", "card")),
            "pay-race",
            accountId,
            NOW);
    doReturn(Optional.empty(), Optional.of(winner))
        .when(repayments)
        .findByPharmacyIdAndHospitalIdAndIdempotencyKey(any(), any(), any());
    doThrow(new DataIntegrityViolationException("dup")).when(repayments).saveAndFlush(any());
    assertThat(
            service
                .repay(id, "pay-race", JSON.readTree("{\"amount\":\"10.00\",\"mode\":\"card\"}"))
                .repayment()
                .code())
        .isEqualTo("HR-009");
    assertThat(service.get(id).hospital().outstanding()).isEqualTo("40.00");

    doReturn(Optional.empty())
        .when(repayments)
        .findByPharmacyIdAndHospitalIdAndIdempotencyKey(any(), any(), any());
    assertThatThrownBy(
            () ->
                service.repay(
                    id, "pay-lost", JSON.readTree("{\"amount\":\"10.00\",\"mode\":\"cash\"}")))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void missingHospitalPharmacyAndPermissionAreRejected() throws Exception {
    assertThatThrownBy(() -> service.get(UUID.randomUUID()))
        .isInstanceOf(ApiException.class)
        .hasMessage(HospitalRules.NOT_FOUND);
    assertThatThrownBy(() -> service.buyer(pharmacyId, null))
        .isInstanceOf(ApiException.class)
        .hasMessage(HospitalRules.NOT_FOUND);
    assertThatThrownBy(() -> service.create(JSON.readTree("[]")))
        .isInstanceOf(ApiException.class)
        .hasMessage(HospitalRules.PROFILE);
    assertThatThrownBy(() -> service.create(null))
        .isInstanceOf(ApiException.class)
        .hasMessage(HospitalRules.PROFILE);
    UUID id = service.create(profile("City", "9999999999", "Ada")).hospital().id();
    assertThatThrownBy(() -> service.repay(id, "pay-missing", JSON.readTree("{\"mode\":\"cash\"}")))
        .isInstanceOf(ApiException.class)
        .hasMessage(HospitalRules.REPAYMENT);
    assertThatThrownBy(
            () -> service.repay(id, " ", JSON.readTree("{\"amount\":\"1.00\",\"mode\":\"cash\"}")))
        .isInstanceOf(ApiException.class)
        .hasMessage(HospitalRules.KEY_REQUIRED);
    assertThatThrownBy(
            () ->
                service.repay(
                    id, "k".repeat(65), JSON.readTree("{\"amount\":\"1.00\",\"mode\":\"cash\"}")))
        .isInstanceOf(ApiException.class)
        .hasMessage(HospitalRules.KEY_LONG);

    CurrentPrincipal.set(
        new Principal(
            accountId,
            AccountKind.PHARMACY_STAFF,
            pharmacyId,
            false,
            false,
            "approved",
            List.of(),
            List.of()));
    assertThatThrownBy(() -> service.list(null))
        .isInstanceOf(ApiException.class)
        .hasMessage(HospitalRules.CANNOT_READ);

    CurrentPrincipal.set(
        new Principal(
            accountId,
            AccountKind.PHARMACY_OWNER,
            pharmacyId,
            false,
            false,
            "approved",
            List.of(),
            List.of()));
    when(pharmacies.findById(pharmacyId)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.list(null))
        .isInstanceOf(ApiException.class)
        .hasMessage(HospitalRules.PHARMACY_MISSING);
    when(pharmacies.lockById(pharmacyId)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.create(profile("Next", "8888888888", "Bea")))
        .isInstanceOf(ApiException.class)
        .hasMessage(HospitalRules.PHARMACY_MISSING);
  }

  private com.fasterxml.jackson.databind.JsonNode profile(String name, String phone, String contact)
      throws Exception {
    return JSON.readTree(
        "{\"name\":\""
            + name
            + "\",\"phone\":\""
            + phone
            + "\",\"contactName\":\""
            + contact
            + "\"}");
  }
}
