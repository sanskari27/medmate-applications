package in.medmate.pharmacy.application.crm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.application.crm.PatientService.PatientBody;
import in.medmate.pharmacy.application.privacy.HealthAccessLog;
import in.medmate.pharmacy.domain.crm.CreditRepayment;
import in.medmate.pharmacy.domain.crm.CreditRepaymentCounter;
import in.medmate.pharmacy.domain.crm.CrmCampaign;
import in.medmate.pharmacy.domain.crm.LoyaltyRedemption;
import in.medmate.pharmacy.domain.crm.Patient;
import in.medmate.pharmacy.domain.crm.PatientExport;
import in.medmate.pharmacy.domain.crm.PatientFeedback;
import in.medmate.pharmacy.domain.crm.PatientReminder;
import in.medmate.pharmacy.domain.crm.PatientRules;
import in.medmate.pharmacy.domain.crm.PatientSale;
import in.medmate.pharmacy.domain.crm.PatientUdhaar;
import in.medmate.pharmacy.domain.identity.Pharmacy;
import in.medmate.pharmacy.persistence.crm.CreditRepaymentCounterRepository;
import in.medmate.pharmacy.persistence.crm.CreditRepaymentRepository;
import in.medmate.pharmacy.persistence.crm.CrmCampaignRepository;
import in.medmate.pharmacy.persistence.crm.LoyaltyRedemptionRepository;
import in.medmate.pharmacy.persistence.crm.PatientExportRepository;
import in.medmate.pharmacy.persistence.crm.PatientFeedbackRepository;
import in.medmate.pharmacy.persistence.crm.PatientReminderRepository;
import in.medmate.pharmacy.persistence.crm.PatientRepository;
import in.medmate.pharmacy.persistence.crm.PatientSaleRepository;
import in.medmate.pharmacy.persistence.crm.PatientUdhaarRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;

class PatientServiceTest {

  private static final Instant NOW = Instant.parse("2026-12-13T04:30:00Z");
  private static final ObjectMapper JSON = new ObjectMapper();
  private static final String PHONE = "9999999999";

  private final PatientRepository patients = mock(PatientRepository.class);
  private final PatientSaleRepository sales = mock(PatientSaleRepository.class);
  private final PatientUdhaarRepository udhaar = mock(PatientUdhaarRepository.class);
  private final CreditRepaymentRepository repayments = mock(CreditRepaymentRepository.class);
  private final CreditRepaymentCounterRepository counters =
      mock(CreditRepaymentCounterRepository.class);
  private final PatientReminderRepository reminders = mock(PatientReminderRepository.class);
  private final LoyaltyRedemptionRepository redemptions = mock(LoyaltyRedemptionRepository.class);
  private final PatientFeedbackRepository feedback = mock(PatientFeedbackRepository.class);
  private final CrmCampaignRepository campaigns = mock(CrmCampaignRepository.class);
  private final PatientExportRepository exports = mock(PatientExportRepository.class);
  private final PharmacyRepository pharmacies = mock(PharmacyRepository.class);
  private final HealthAccessLog access = mock(HealthAccessLog.class);
  private final AppClock clock = new AppClock(Clock.fixed(NOW, ZoneId.of("Asia/Kolkata")));
  private final PatientService service =
      new PatientService(
          patients,
          sales,
          udhaar,
          repayments,
          counters,
          reminders,
          redemptions,
          feedback,
          campaigns,
          exports,
          pharmacies,
          access,
          clock);

  private final UUID accountId = UUID.randomUUID();
  private final UUID pharmacyId = UUID.randomUUID();
  private final List<Patient> patientRows = new ArrayList<>();
  private final List<PatientSale> saleRows = new ArrayList<>();
  private final List<PatientUdhaar> udhaarRows = new ArrayList<>();
  private final List<CreditRepayment> repaymentRows = new ArrayList<>();
  private final List<PatientReminder> reminderRows = new ArrayList<>();
  private final List<LoyaltyRedemption> redemptionRows = new ArrayList<>();
  private final List<PatientFeedback> feedbackRows = new ArrayList<>();
  private final List<CrmCampaign> campaignRows = new ArrayList<>();
  private final List<PatientExport> exportRows = new ArrayList<>();
  private CreditRepaymentCounter counter;
  private final Deque<Optional<CreditRepayment>> scriptedRepayments = new ArrayDeque<>();

  @BeforeEach
  void setUp() {
    patientRows.clear();
    saleRows.clear();
    udhaarRows.clear();
    repaymentRows.clear();
    reminderRows.clear();
    redemptionRows.clear();
    feedbackRows.clear();
    campaignRows.clear();
    exportRows.clear();
    counter = null;
    scriptedRepayments.clear();
    Pharmacy pharmacy = new Pharmacy(pharmacyId, accountId, NOW);
    when(pharmacies.findById(pharmacyId)).thenReturn(Optional.of(pharmacy));
    when(pharmacies.lockById(pharmacyId)).thenReturn(Optional.of(pharmacy));
    when(patients.save(any()))
        .thenAnswer(invocation -> keep(patientRows, invocation.getArgument(0)));
    when(patients.saveAndFlush(any()))
        .thenAnswer(invocation -> keep(patientRows, invocation.getArgument(0)));
    when(patients.findByPharmacyIdAndPhone(any(), any()))
        .thenAnswer(
            invocation ->
                patientRows.stream()
                    .filter(row -> row.getPhone().equals(invocation.getArgument(1)))
                    .findFirst());
    when(patients.findByPharmacyIdOrderByPhoneAsc(any()))
        .thenAnswer(invocation -> List.copyOf(patientRows));
    when(patients.maxSpent(any()))
        .thenAnswer(
            invocation ->
                patientRows.stream()
                    .map(Patient::getSpent)
                    .max(BigDecimal::compareTo)
                    .orElse(BigDecimal.ZERO));
    when(sales.save(any())).thenAnswer(invocation -> add(saleRows, invocation.getArgument(0)));
    when(sales.findByPharmacyIdAndNumber(any(), any()))
        .thenAnswer(
            invocation ->
                saleRows.stream()
                    .filter(row -> row.getNumber().equals(invocation.getArgument(1)))
                    .findFirst());
    when(sales.findByPharmacyIdAndPhone(any(), any()))
        .thenAnswer(
            invocation ->
                saleRows.stream()
                    .filter(row -> row.getPhone().equals(invocation.getArgument(1)))
                    .toList());
    when(sales.findByPharmacyId(any())).thenAnswer(invocation -> List.copyOf(saleRows));
    when(udhaar.save(any())).thenAnswer(invocation -> keep(udhaarRows, invocation.getArgument(0)));
    when(udhaar.findByPharmacyIdAndNumber(any(), any()))
        .thenAnswer(
            invocation ->
                udhaarRows.stream()
                    .filter(row -> row.getNumber().equals(invocation.getArgument(1)))
                    .findFirst());
    when(udhaar.findByPharmacyId(any())).thenAnswer(invocation -> List.copyOf(udhaarRows));
    when(udhaar.findByPharmacyIdAndPhone(any(), any()))
        .thenAnswer(
            invocation ->
                udhaarRows.stream()
                    .filter(row -> row.getPhone().equals(invocation.getArgument(1)))
                    .toList());
    when(repayments.saveAndFlush(any()))
        .thenAnswer(invocation -> add(repaymentRows, invocation.getArgument(0)));
    when(repayments.findByPharmacyIdAndPhoneAndIdempotencyKey(any(), any(), any()))
        .thenAnswer(
            invocation -> {
              if (!scriptedRepayments.isEmpty()) {
                return scriptedRepayments.removeFirst();
              }
              String phone = invocation.getArgument(1);
              String key = invocation.getArgument(2);
              if (phone == null || key == null) {
                return Optional.empty();
              }
              return repaymentRows.stream()
                  .filter(
                      row -> phone.equals(row.getPhone()) && key.equals(row.getIdempotencyKey()))
                  .findFirst();
            });
    when(repayments.findByPharmacyIdAndPhoneOrderByRecordedAtDesc(any(), any()))
        .thenAnswer(
            invocation ->
                repaymentRows.stream()
                    .filter(row -> row.getPhone().equals(invocation.getArgument(1)))
                    .toList());
    when(counters.lock(any())).thenAnswer(invocation -> Optional.ofNullable(counter));
    when(counters.saveAndFlush(any()))
        .thenAnswer(
            invocation -> {
              counter = invocation.getArgument(0);
              return counter;
            });
    when(reminders.save(any()))
        .thenAnswer(invocation -> add(reminderRows, invocation.getArgument(0)));
    when(reminders.findByPharmacyIdOrderByRunAtDesc(any()))
        .thenAnswer(invocation -> List.copyOf(reminderRows));
    when(reminders.findByPharmacyIdAndPhoneOrderByRunAtDesc(any(), any()))
        .thenAnswer(
            invocation ->
                reminderRows.stream()
                    .filter(row -> row.getPhone().equals(invocation.getArgument(1)))
                    .toList());
    when(redemptions.save(any()))
        .thenAnswer(invocation -> add(redemptionRows, invocation.getArgument(0)));
    when(redemptions.findByPharmacyIdAndPhoneOrderByRecordedAtDesc(any(), any()))
        .thenAnswer(
            invocation ->
                redemptionRows.stream()
                    .filter(row -> row.getPhone().equals(invocation.getArgument(1)))
                    .toList());
    when(feedback.save(any()))
        .thenAnswer(invocation -> add(feedbackRows, invocation.getArgument(0)));
    when(feedback.findByPharmacyIdOrderByRecordedAtDesc(any()))
        .thenAnswer(invocation -> List.copyOf(feedbackRows));
    when(feedback.findByPharmacyIdAndPhoneOrderByRecordedAtDesc(any(), any()))
        .thenAnswer(
            invocation ->
                feedbackRows.stream()
                    .filter(row -> row.getPhone().equals(invocation.getArgument(1)))
                    .toList());
    when(campaigns.save(any()))
        .thenAnswer(invocation -> add(campaignRows, invocation.getArgument(0)));
    when(campaigns.findByPharmacyIdOrderByRunAtDesc(any()))
        .thenAnswer(invocation -> List.copyOf(campaignRows));
    when(exports.save(any())).thenAnswer(invocation -> add(exportRows, invocation.getArgument(0)));
    owner();
  }

  @AfterEach
  void tearDown() {
    CurrentPrincipal.clear();
  }

  @Test
  void linkAccountStoresTheCustomerIdAndSkipsAnUnknownPhone() {
    service.recordSale(
        pharmacyId, "INV-L", "Ada", PHONE, null, "cash", new BigDecimal("10.00"), 1, NOW);
    when(patients.findPharmacyIdsByPhone(PHONE)).thenReturn(List.of(pharmacyId));
    when(patients.findPharmacyIdsByPhone("0000000000")).thenReturn(List.of());
    UUID customer = UUID.randomUUID();
    service.linkAccount(PHONE, customer);
    assertThat(patientRows.get(0).getCustomerAccountId()).isEqualTo(customer);
    assertThat(patientRows.get(0).getNote()).isNull();
    service.linkAccount("0000000000", customer);
    assertThat(patientRows.get(0).getCustomerAccountId()).isEqualTo(customer);
  }

  @Test
  void queueRefillInsertsOneRowPerMatchingPharmacy() {
    assertThat(service.queueRefill(null, NOW)).isZero();
    when(patients.findPharmacyIdsByPhone(PHONE)).thenReturn(List.of());
    assertThat(service.queueRefill(PHONE, NOW)).isZero();
    UUID other = UUID.randomUUID();
    when(patients.findPharmacyIdsByPhone(PHONE)).thenReturn(List.of(pharmacyId, other));
    assertThat(service.queueRefill(PHONE, NOW)).isEqualTo(2);
    assertThat(reminderRows).hasSize(2);
    assertThat(reminderRows.get(0).getKind()).isEqualTo("refill");
    assertThat(reminderRows.get(0).getChannel()).isEqualTo("sms");
    assertThat(reminderRows.get(0).getStatus()).isEqualTo("pending");
    assertThat(reminderRows.get(0).getSentAt()).isNull();
    assertThat(reminderRows.get(0).getRunAt()).isEqualTo(NOW);
    assertThat(reminderRows.get(1).getPhone()).isEqualTo(PHONE);
  }

  @Test
  void billCreatesThePatientAndCardDoesNotIncreaseUdhaar() {
    service.recordSale(pharmacyId, "INV-1", "Walk-in", PHONE, null, "cash", money("30.00"), 1, NOW);
    service.recordSale(
        pharmacyId, "INV-2", "Kiosk (self-order)", PHONE, null, "cash", money("30.00"), 1, NOW);
    service.recordSale(
        pharmacyId, "INV-2", "Ada", PHONE, "Dr Shah", "cash", money("30.00"), 1, NOW);
    assertThat(patientRows).hasSize(1);
    assertThat(patientRows.get(0).getOrders()).isEqualTo(1);
    service.recordSale(pharmacyId, "INV-2", "Ada", PHONE, null, "cash", money("30.00"), 1, NOW);
    assertThat(patientRows.get(0).getOrders()).isEqualTo(1);
    service.recordSale(
        pharmacyId, "INV-3", "Online customer", PHONE, null, "card", money("120.00"), 4, NOW);
    assertThat(patientRows.get(0).outstanding()).isEqualByComparingTo("0.00");
    assertThat(patientRows.get(0).getPaidSpend()).isEqualByComparingTo("150.00");
    assertThat(udhaarRows).isEmpty();
    service.recordSale(pharmacyId, "INV-4", "Ada", PHONE, null, "udhaar", money("60.00"), 2, NOW);
    assertThat(patientRows.get(0).outstanding()).isEqualByComparingTo("60.00");
    service.recordSale(
        pharmacyId, "INV-P", "Ada", PHONE, null, "cash", money("40.00"), money("10.00"), 1, NOW);
    assertThat(patientRows.get(0).outstanding()).isEqualByComparingTo("90.00");
    assertThat(udhaarRows).hasSize(2);
    service.recordReturn(pharmacyId, "Ada", PHONE, "cash", "INV-P", money("40.00"));
    service.recordReturn(pharmacyId, "Ada", PHONE, "cash", "INV-P", money("10.00"));
    assertThat(patientRows.get(0).outstanding()).isEqualByComparingTo("60.00");
    assertThat(patientRows.get(0).getPaidSpend()).isEqualByComparingTo("160.00");
    var known = service.counterCustomer(pharmacyId, PHONE);
    assertThat(known.known()).isTrue();
    assertThat(known.name()).isEqualTo("Ada");
    assertThat(known.creditLimit()).isEqualTo("0.00");
    assertThat(known.outstanding()).isEqualTo("60.00");
    var unknown = service.counterCustomer(pharmacyId, "9000000000");
    assertThat(unknown.known()).isFalse();
    assertThat(unknown.creditLimit()).isEqualTo("0.00");
    assertThat(unknown.outstanding()).isEqualTo("0.00");
    service.recordReturn(pharmacyId, "Walk-in", PHONE, "udhaar", "INV-4", money("10.00"));
    service.recordReturn(pharmacyId, "Ada", PHONE, "cash", "INV-3", money("10.00"));
    service.recordReturn(pharmacyId, "Ada", PHONE, "udhaar", "MISSING", money("10.00"));
    service.recordReturn(pharmacyId, "Ada", "9000000000", "udhaar", "INV-4", money("10.00"));
    service.recordReturn(pharmacyId, "Ada", PHONE, "udhaar", "INV-4", money("20.00"));
    assertThat(patientRows.get(0).outstanding()).isEqualByComparingTo("40.00");
    assertThat(patientRows.get(0).getPaidSpend()).isEqualByComparingTo("160.00");

    var page = service.list(null, null, null, null, null);
    assertThat(page.patients()).hasSize(1);
    assertThat(page.patients().get(0).creditOutstanding()).isEqualTo("40.00");
    assertThat(page.patients().get(0).points()).isEqualTo(1);
    assertThat(page.summary().avgRating()).isNull();
    assertThat(page.summary().chronic()).isZero();
    assertThat(page.aging()).hasSize(4);
    assertThat(page.aging().get(0).amount()).isEqualTo("40.00");
    assertThat(page.aging().get(0).count()).isEqualTo(1);
    assertThat(page.aging().get(1).count()).isZero();
    assertThat(page.aging().get(2).count()).isZero();
    assertThat(page.aging().get(3).count()).isZero();
    assertThat(page.total()).isEqualTo(1);

    PatientBody detail = service.get(PHONE);
    assertThat(detail.patient().outstanding()).isEqualTo("40.00");
    assertThat(detail.patient().purchases()).hasSize(4);
    assertThat(detail.patient().purchases().get(0).tender()).isEqualTo("cash");
    assertThat(detail.patient().creditLimit()).isEqualTo("0.00");
    assertThat(detail.patient().profile().creditLimit()).isEqualTo("0.00");
    assertThat(detail.patient().rx()).isTrue();
    assertThat(detail.patient().profile().consent()).isFalse();

    var repayment =
        service.repay(
            PHONE,
            " repay-1 ",
            json("{\"amount\":\"10.00\",\"mode\":\"upi\",\"note\":\"Counter\"}"));
    assertThat(repayment.repayment().code()).isEqualTo("CR-001");
    assertThat(repayment.repayment().amount()).isEqualTo("10.00");
    var again = service.repay(PHONE, "repay-1", null);
    assertThat(again.repayment().code()).isEqualTo("CR-001");
    assertThat(repaymentRows).hasSize(1);
    assertThat(patientRows.get(0).outstanding()).isEqualByComparingTo("30.00");
    var second = service.repay(PHONE, "repay-2", json("{\"amount\":10.5,\"mode\":\"cash\"}"));
    assertThat(second.repayment().code()).isEqualTo("CR-002");
    assertThat(second.repayment().note()).isNull();

    service.patch(
        PHONE,
        json(
            "{\"note\":\"morning dose\",\"consent\":true,\"chronic\":true,\"age\":40,\"gender\":\"Female\",\"dob\":\"1990-01-02\",\"address\":\"12 Road\",\"creditLimit\":\"500.00\"}"));
    assertThat(service.get(PHONE).patient().profile().chronic()).isTrue();
    assertThat(service.get(PHONE).patient().profile().dob()).isEqualTo("1990-01-02");
    assertThat(service.get(PHONE).patient().profile().address()).isEqualTo("12 Road");
    assertThat(service.get(PHONE).patient().creditLimit()).isEqualTo("500.00");
    service.patch(PHONE, json("{\"address\":\" \",\"creditLimit\":\"\"}"));
    assertThat(service.get(PHONE).patient().profile().dob()).isEqualTo("1990-01-02");
    assertThat(service.get(PHONE).patient().profile().address()).isNull();
    assertThat(service.get(PHONE).patient().creditLimit()).isEqualTo("0.00");
    assertThat(service.get(PHONE).patient().segments()).contains("chronic");
    UUID customer = UUID.randomUUID();
    service.linkByPhone(pharmacyId, "0000000000", customer);
    service.linkByPhone(pharmacyId, PHONE, customer);
    assertThat(patientRows.get(0).getCustomerAccountId()).isEqualTo(customer);
    assertThat(patientRows.get(0).getNote()).isEqualTo("morning dose");

    var reminder = service.remind(PHONE, json("{\"kind\":\"refill\",\"channel\":\"sms\"}"));
    assertThat(reminder.reminder().status()).isEqualTo("pending");
    assertThat(reminder.reminder().sentAt()).isNull();
    assertThat(reminder.reminder().runAt()).isEqualTo(NOW);
    service.remind(
        PHONE,
        json("{\"kind\":\"refill\",\"channel\":\"whatsapp\",\"runAt\":\"2026-12-20T04:30:00Z\"}"));
    assertThat(service.list("1", "25", null, "spent", null).summary().refillsDue()).isEqualTo(1);
    assertThat(service.reminders().reminders()).hasSize(2);

    assertThat(service.redeem(PHONE).redemption().points()).isEqualTo(1);
    service.recordSale(
        pharmacyId, "INV-5", "Ada", PHONE, null, "cash", money("10000.00"), 1, NOW.plusSeconds(60));
    var redeemed = service.redeem(PHONE);
    assertThat(redeemed.redemption().points()).isEqualTo(50);
    assertThat(
            saleRows.stream()
                .filter(row -> row.getNumber().equals("INV-4"))
                .findFirst()
                .orElseThrow()
                .getPayable())
        .isEqualByComparingTo("60.00");

    service.feedback(PHONE, json("{\"rating\":5,\"nps\":9,\"comment\":\"Quick billing\"}"));
    assertThat(service.feedbackList().feedback()).hasSize(1);
    assertThat(service.list(null, null, "ada", "recent", "all").summary().avgRating())
        .isEqualTo("5.00");

    var missed =
        service.addCampaign(
            json("{\"segment\":\"lapsed\",\"channel\":\"sms\",\"message\":\"Come back\"}"));
    assertThat(missed.first()).isNull();
    assertThat(missed.campaign().reach()).isZero();
    assertThat(missed.campaign().sentAt()).isNull();
    assertThat(missed.campaign().status()).isEqualTo("pending");
    var blast =
        service.addCampaign(
            json(
                "{\"segment\":\"all\",\"channel\":\"whatsapp\",\"message\":\"Visit us\",\"offerLabel\":\"10 off\"}"));
    assertThat(blast.first().phone()).isEqualTo(PHONE);
    assertThat(blast.campaign().name()).isEqualTo("All blast");
    assertThat(service.campaigns().campaigns()).hasSize(2);
    assertThat(service.analytics().campaignSales()).isNotNull();
    assertThat(service.analytics().leaders()).isNotEmpty();

    String csv = service.export(null, "orders", null);
    assertThat(csv).contains(PHONE).doesNotContain("{");
    assertThat(exportRows).hasSize(1);
    assertThat(exportRows.get(0).getActorAccountId()).isEqualTo(accountId);
    assertThat(service.get(PHONE).patient().ledger()).isNotEmpty();
    assertThat(service.get(PHONE).patient().redemptions()).hasSize(2);
    assertThat(service.get(PHONE).patient().feedback()).hasSize(1);
  }

  @Test
  void permissionsPharmacyAndInvalidWrites() {
    CurrentPrincipal.clear();
    assertStatus(
        () -> service.list(null, null, null, null, null),
        HttpStatus.UNAUTHORIZED,
        "Sign in to continue.");
    signIn(AccountKind.PHARMACY_STAFF, "approved", List.of());
    assertStatus(
        () -> service.list(null, null, null, null, null),
        HttpStatus.FORBIDDEN,
        PatientRules.CANNOT_READ);
    assertStatus(
        () -> service.export(null, null, null), HttpStatus.FORBIDDEN, PatientRules.CANNOT_UPDATE);
    signIn(AccountKind.PHARMACY_STAFF, "approved", List.of(PatientRules.UPDATE));
    assertStatus(() -> service.get(PHONE), HttpStatus.FORBIDDEN, PatientRules.CANNOT_READ);
    assertStatus(() -> service.campaigns(), HttpStatus.FORBIDDEN, PatientRules.CANNOT_READ);
    assertStatus(() -> service.reminders(), HttpStatus.FORBIDDEN, PatientRules.CANNOT_READ);
    assertStatus(() -> service.feedbackList(), HttpStatus.FORBIDDEN, PatientRules.CANNOT_READ);
    assertStatus(() -> service.analytics(), HttpStatus.FORBIDDEN, PatientRules.CANNOT_READ);
    signIn(AccountKind.PHARMACY_STAFF, "approved", List.of(PatientRules.READ));
    assertStatus(
        () -> service.patch(PHONE, json("{}")), HttpStatus.FORBIDDEN, PatientRules.CANNOT_UPDATE);
    assertStatus(
        () -> service.repay(PHONE, "k", json("{}")),
        HttpStatus.FORBIDDEN,
        PatientRules.CANNOT_UPDATE);
    assertStatus(
        () -> service.remind(PHONE, json("{}")), HttpStatus.FORBIDDEN, PatientRules.CANNOT_UPDATE);
    assertStatus(() -> service.redeem(PHONE), HttpStatus.FORBIDDEN, PatientRules.CANNOT_UPDATE);
    assertStatus(
        () -> service.feedback(PHONE, json("{}")),
        HttpStatus.FORBIDDEN,
        PatientRules.CANNOT_UPDATE);
    assertStatus(
        () -> service.addCampaign(json("{}")), HttpStatus.FORBIDDEN, PatientRules.CANNOT_UPDATE);
    signIn(AccountKind.PHARMACY_OWNER, "pending", List.of());
    assertStatus(
        () -> service.list(null, null, null, null, null),
        HttpStatus.FORBIDDEN,
        PatientRules.CANNOT_READ);
    owner();
    when(pharmacies.findById(pharmacyId)).thenReturn(Optional.empty());
    assertStatus(
        () -> service.list(null, null, null, null, null),
        HttpStatus.NOT_FOUND,
        PatientRules.PHARMACY_MISSING);
    when(pharmacies.findById(pharmacyId))
        .thenReturn(Optional.of(new Pharmacy(pharmacyId, accountId, NOW)));
    when(pharmacies.lockById(pharmacyId)).thenReturn(Optional.empty());
    assertStatus(
        () -> service.export(null, null, null),
        HttpStatus.NOT_FOUND,
        PatientRules.PHARMACY_MISSING);
    when(pharmacies.lockById(pharmacyId))
        .thenReturn(Optional.of(new Pharmacy(pharmacyId, accountId, NOW)));
    assertStatus(
        () -> service.list("nope", "25", null, null, null),
        HttpStatus.BAD_REQUEST,
        PatientRules.PAGE);
    assertStatus(
        () -> service.list("1", "25", null, "nope", null),
        HttpStatus.BAD_REQUEST,
        PatientRules.SORT);
    assertStatus(
        () -> service.list("1", "25", null, null, "nope"),
        HttpStatus.BAD_REQUEST,
        PatientRules.FILTER);
    assertThat(service.list("2", "25", null, null, null).patients()).isEmpty();
    assertStatus(() -> service.get(PHONE), HttpStatus.NOT_FOUND, PatientRules.NOT_FOUND);
    assertStatus(() -> service.patch(PHONE, null), HttpStatus.NOT_FOUND, PatientRules.NOT_FOUND);
    service.recordSale(pharmacyId, "INV-1", "Ada", PHONE, null, "cash", money("10.00"), 1, NOW);
    assertStatus(() -> service.patch(PHONE, null), HttpStatus.BAD_REQUEST, PatientRules.PROFILE);
    assertStatus(
        () -> service.patch(PHONE, json("[]")), HttpStatus.BAD_REQUEST, PatientRules.PROFILE);
    assertStatus(
        () -> service.patch(PHONE, json("{\"age\":-1}")),
        HttpStatus.BAD_REQUEST,
        PatientRules.PROFILE);
    assertStatus(
        () -> service.repay(PHONE, null, json("{}")),
        HttpStatus.BAD_REQUEST,
        PatientRules.KEY_REQUIRED);
    assertStatus(
        () -> service.repay(PHONE, "repay-1", json("{}")),
        HttpStatus.BAD_REQUEST,
        PatientRules.REPAYMENT);
    assertStatus(
        () -> service.repay(PHONE, "repay-1", json("{\"amount\":\"1.00\",\"mode\":\"upi\"}")),
        HttpStatus.BAD_REQUEST,
        PatientRules.TOO_MUCH);
    assertStatus(
        () -> service.remind(PHONE, json("[]")), HttpStatus.BAD_REQUEST, PatientRules.REMINDER);
    assertStatus(
        () -> service.remind("0000000000", json("{\"kind\":\"refill\",\"channel\":\"sms\"}")),
        HttpStatus.NOT_FOUND,
        PatientRules.NOT_FOUND);
    assertStatus(
        () -> service.feedback(PHONE, json("{\"rating\":9}")),
        HttpStatus.BAD_REQUEST,
        PatientRules.FEEDBACK);
    assertStatus(
        () -> service.addCampaign(json("{\"segment\":\"nope\"}")),
        HttpStatus.BAD_REQUEST,
        PatientRules.CAMPAIGN);
    assertStatus(() -> service.redeem(PHONE), HttpStatus.BAD_REQUEST, PatientRules.NO_POINTS);
    limit(patientRows.get(0), "10.00");
    service.recordSale(pharmacyId, "INV-9", "Ada", PHONE, null, "udhaar", money("10.00"), 1, NOW);
    patientRows.get(0).addRepaid(patientRows.get(0).outstanding());
    service.recordSale(pharmacyId, "INV-8", "Ada", PHONE, null, "cash", money("200.00"), 1, NOW);
    assertStatus(() -> service.redeem(PHONE), HttpStatus.BAD_REQUEST, PatientRules.NOTHING_OWED);
  }

  @Test
  void repaymentRaceReturnsTheStoredRowOrRethrows() {
    service.recordSale(pharmacyId, "INV-1", "Ada", PHONE, null, "cash", money("10.00"), 1, NOW);
    limit(patientRows.get(0), "100.00");
    service.recordSale(pharmacyId, "INV-2", "Ada", PHONE, null, "udhaar", money("20.00"), 1, NOW);
    CreditRepayment stored =
        CreditRepayment.create(
            pharmacyId,
            PHONE,
            "CR-009",
            new PatientRules.Repayment(money("1.00"), "card", null),
            "race",
            accountId,
            NOW);
    doThrow(new DataIntegrityViolationException("dup")).when(repayments).saveAndFlush(any());
    scriptedRepayments.add(Optional.empty());
    scriptedRepayments.add(Optional.of(stored));
    assertThat(
            service
                .repay(PHONE, "race", json("{\"amount\":\"1.00\",\"mode\":\"card\"}"))
                .repayment()
                .code())
        .isEqualTo("CR-009");
    assertThat(patientRows.get(0).getRepaid()).isEqualByComparingTo("0.00");

    scriptedRepayments.add(Optional.empty());
    scriptedRepayments.add(Optional.empty());
    assertThatThrownBy(
            () -> service.repay(PHONE, "race-2", json("{\"amount\":\"1.00\",\"mode\":\"card\"}")))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  private static <T> T keep(List<T> rows, T row) {
    rows.remove(row);
    rows.add(row);
    return row;
  }

  private static <T> T add(List<T> rows, T row) {
    rows.add(row);
    return row;
  }

  private static void limit(Patient patient, String amount) {
    try {
      Field field = Patient.class.getDeclaredField("creditLimit");
      field.setAccessible(true);
      field.set(patient, new BigDecimal(amount));
    } catch (ReflectiveOperationException exception) {
      throw new AssertionError(exception);
    }
  }

  private void owner() {
    signIn(AccountKind.PHARMACY_OWNER, "approved", List.of());
  }

  private void signIn(AccountKind kind, String status, List<String> permissions) {
    CurrentPrincipal.set(
        new Principal(accountId, kind, pharmacyId, false, false, status, permissions, List.of()));
  }

  private static JsonNode json(String body) {
    try {
      return JSON.readTree(body);
    } catch (Exception exception) {
      throw new IllegalStateException(exception);
    }
  }

  private static BigDecimal money(String value) {
    return new BigDecimal(value);
  }

  private static void assertStatus(
      org.assertj.core.api.ThrowableAssert.ThrowingCallable call,
      HttpStatus status,
      String message) {
    assertThatThrownBy(call)
        .isInstanceOf(ApiException.class)
        .hasMessage(message)
        .extracting(thrown -> ((ApiException) thrown).getStatus())
        .isEqualTo(status);
  }
}
