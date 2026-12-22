package in.medmate.pharmacy.application.crm;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.domain.crm.CreditRepayment;
import in.medmate.pharmacy.domain.crm.CreditRepaymentCounter;
import in.medmate.pharmacy.domain.crm.CrmCampaign;
import in.medmate.pharmacy.domain.crm.LoyaltyRedemption;
import in.medmate.pharmacy.domain.crm.Patient;
import in.medmate.pharmacy.domain.crm.PatientExport;
import in.medmate.pharmacy.domain.crm.PatientFeedback;
import in.medmate.pharmacy.domain.crm.PatientReminder;
import in.medmate.pharmacy.domain.crm.PatientRules;
import in.medmate.pharmacy.domain.crm.PatientRules.CampaignDraft;
import in.medmate.pharmacy.domain.crm.PatientRules.Derived;
import in.medmate.pharmacy.domain.crm.PatientRules.FeedbackNote;
import in.medmate.pharmacy.domain.crm.PatientRules.Query;
import in.medmate.pharmacy.domain.crm.PatientRules.Reminder;
import in.medmate.pharmacy.domain.crm.PatientRules.Repayment;
import in.medmate.pharmacy.domain.crm.PatientRules.Split;
import in.medmate.pharmacy.domain.crm.PatientRules.Summary;
import in.medmate.pharmacy.domain.crm.PatientSale;
import in.medmate.pharmacy.domain.crm.PatientUdhaar;
import in.medmate.pharmacy.domain.identity.AccessPolicy;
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
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PatientService {

  // shortcut: nothing sends reminders or campaigns, a worker sends these when a sender exists
  private static final String PENDING = "pending";
  private static final BigDecimal ZERO = new BigDecimal("0.00");
  private static final ObjectMapper JSON = new ObjectMapper();
  private static final TypeReference<Map<String, Object>> MAP = new TypeReference<>() {};

  private final PatientRepository patients;
  private final PatientSaleRepository sales;
  private final PatientUdhaarRepository udhaar;
  private final CreditRepaymentRepository repayments;
  private final CreditRepaymentCounterRepository counters;
  private final PatientReminderRepository reminders;
  private final LoyaltyRedemptionRepository redemptions;
  private final PatientFeedbackRepository feedback;
  private final CrmCampaignRepository campaigns;
  private final PatientExportRepository exports;
  private final PharmacyRepository pharmacies;
  private final AppClock clock;

  public PatientService(
      PatientRepository patients,
      PatientSaleRepository sales,
      PatientUdhaarRepository udhaar,
      CreditRepaymentRepository repayments,
      CreditRepaymentCounterRepository counters,
      PatientReminderRepository reminders,
      LoyaltyRedemptionRepository redemptions,
      PatientFeedbackRepository feedback,
      CrmCampaignRepository campaigns,
      PatientExportRepository exports,
      PharmacyRepository pharmacies,
      AppClock clock) {
    this.patients = patients;
    this.sales = sales;
    this.udhaar = udhaar;
    this.repayments = repayments;
    this.counters = counters;
    this.reminders = reminders;
    this.redemptions = redemptions;
    this.feedback = feedback;
    this.campaigns = campaigns;
    this.exports = exports;
    this.pharmacies = pharmacies;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public PatientPage list(String page, String size, String q, String sort, String segment) {
    return list(page, size, q, sort, segment, null, null, null, null, null, null, null, null, null);
  }

  @Transactional(readOnly = true)
  public PatientPage list(
      String page,
      String size,
      String q,
      String sort,
      String segment,
      String credit,
      String rx,
      String chronic,
      String tier,
      String lastVisit,
      String minSpent,
      String maxSpent,
      String minOrders,
      String maxOrders) {
    UUID pharmacyId = open(PatientRules.READ, PatientRules.CANNOT_READ).pharmacyId();
    pharmacy(pharmacyId, false);
    PatientRules.Page queryPage = check(() -> PatientRules.page(page, size));
    Query query = check(() -> PatientRules.query(q, sort, segment));
    Instant now = clock.instant();
    List<Derived> all = directory(pharmacyId, now);
    Summary summary = PatientRules.summarize(all, refills(pharmacyId, now), rating(pharmacyId));
    List<Derived> matched =
        PatientRules.order(
            check(
                () ->
                    PatientRules.filter(
                        all,
                        query.q(),
                        query.segment(),
                        credit,
                        rx,
                        chronic,
                        tier,
                        lastVisit,
                        minSpent,
                        maxSpent,
                        minOrders,
                        maxOrders)),
            query.sort());
    List<Row> visible = new ArrayList<>();
    for (Derived row : PatientRules.slice(matched, queryPage.page(), queryPage.size())) {
      visible.add(row(row));
    }
    return new PatientPage(
        visible,
        summary(summary),
        aging(PatientRules.aging(all, udhaarBills(pharmacyId), now)),
        queryPage.page(),
        queryPage.size(),
        matched.size());
  }

  @Transactional
  public String export(String q, String sort, String segment) {
    Principal actor = open(PatientRules.UPDATE, PatientRules.CANNOT_UPDATE);
    UUID pharmacyId = actor.pharmacyId();
    pharmacy(pharmacyId, true);
    Query query = check(() -> PatientRules.query(q, sort, segment));
    List<Derived> matched =
        PatientRules.order(
            PatientRules.filter(directory(pharmacyId, clock.instant()), query.q(), query.segment()),
            query.sort());
    exports.save(PatientExport.create(pharmacyId, actor.accountId(), clock.instant()));
    return PatientRules.csv(matched);
  }

  @Transactional(readOnly = true)
  public CounterCustomer counterCustomer(UUID pharmacyId, String phone) {
    return patients
        .findByPharmacyIdAndPhone(pharmacyId, phone)
        .map(
            patient ->
                new CounterCustomer(
                    true,
                    patient.getPhone(),
                    patient.getName(),
                    PatientRules.money(patient.getCreditLimit()),
                    PatientRules.money(patient.outstanding())))
        .orElse(new CounterCustomer(false, phone, null, "0.00", "0.00"));
  }

  @Transactional(readOnly = true)
  public PatientBody get(String phone) {
    UUID pharmacyId = open(PatientRules.READ, PatientRules.CANNOT_READ).pharmacyId();
    pharmacy(pharmacyId, false);
    return new PatientBody(detail(pharmacyId, require(pharmacyId, phone)));
  }

  @Transactional
  public PatientBody patch(String phone, JsonNode body) {
    UUID pharmacyId = open(PatientRules.UPDATE, PatientRules.CANNOT_UPDATE).pharmacyId();
    pharmacy(pharmacyId, true);
    Patient patient = require(pharmacyId, phone);
    PatientRules.Profile merged =
        check(() -> PatientRules.merge(profile(patient), object(body, PatientRules.PROFILE)));
    patient.profile(merged);
    patients.save(patient);
    return new PatientBody(detail(pharmacyId, patient));
  }

  @Transactional
  public RepaymentBody repay(String phone, String idempotencyKey, JsonNode body) {
    Principal actor = open(PatientRules.UPDATE, PatientRules.CANNOT_UPDATE);
    UUID pharmacyId = actor.pharmacyId();
    pharmacy(pharmacyId, true);
    String key = check(() -> PatientRules.idempotency(idempotencyKey));
    Optional<CreditRepayment> existing =
        repayments.findByPharmacyIdAndPhoneAndIdempotencyKey(pharmacyId, phone, key);
    if (existing.isPresent()) {
      return repaymentBody(existing.get());
    }
    Repayment draft = check(() -> PatientRules.repayment(repaymentFields(body)));
    Patient patient = require(pharmacyId, phone);
    if (draft.amount().compareTo(patient.outstanding()) > 0) {
      throw ApiException.badRequest(PatientRules.TOO_MUCH);
    }
    CreditRepaymentCounter counter =
        counters.lock(pharmacyId).orElseGet(() -> CreditRepaymentCounter.open(pharmacyId));
    int seq = counter.issue();
    counters.saveAndFlush(counter);
    CreditRepayment row =
        CreditRepayment.create(
            pharmacyId,
            phone,
            PatientRules.repaymentCode(seq),
            draft,
            key,
            actor.accountId(),
            clock.instant());
    try {
      repayments.saveAndFlush(row);
    } catch (DataIntegrityViolationException exception) {
      Optional<CreditRepayment> raced =
          repayments.findByPharmacyIdAndPhoneAndIdempotencyKey(pharmacyId, phone, key);
      if (raced.isEmpty()) {
        throw exception;
      }
      return repaymentBody(raced.get());
    }
    patient.addRepaid(draft.amount());
    patients.save(patient);
    return repaymentBody(row);
  }

  @Transactional
  public ReminderBody remind(String phone, JsonNode body) {
    UUID pharmacyId = open(PatientRules.UPDATE, PatientRules.CANNOT_UPDATE).pharmacyId();
    pharmacy(pharmacyId, true);
    require(pharmacyId, phone);
    Reminder draft = check(() -> PatientRules.reminder(object(body, PatientRules.REMINDER)));
    Instant runAt = draft.runAt() == null ? clock.instant() : draft.runAt();
    PatientReminder row =
        PatientReminder.create(pharmacyId, phone, draft.kind(), draft.channel(), runAt, PENDING);
    reminders.save(row);
    return new ReminderBody(reminder(row));
  }

  @Transactional
  public RedemptionBody redeem(String phone) {
    UUID pharmacyId = open(PatientRules.UPDATE, PatientRules.CANNOT_UPDATE).pharmacyId();
    pharmacy(pharmacyId, true);
    Patient patient = require(pharmacyId, phone);
    int points = check(() -> PatientRules.burn(patient.availablePoints(), patient.outstanding()));
    patient.addRedeemed(points);
    patients.save(patient);
    LoyaltyRedemption row = LoyaltyRedemption.create(pharmacyId, phone, points, clock.instant());
    redemptions.save(row);
    return new RedemptionBody(redemption(row));
  }

  @Transactional
  public FeedbackBody feedback(String phone, JsonNode body) {
    UUID pharmacyId = open(PatientRules.UPDATE, PatientRules.CANNOT_UPDATE).pharmacyId();
    pharmacy(pharmacyId, true);
    require(pharmacyId, phone);
    FeedbackNote note = check(() -> PatientRules.feedback(object(body, PatientRules.FEEDBACK)));
    PatientFeedback row = PatientFeedback.create(pharmacyId, phone, note, clock.instant());
    feedback.save(row);
    return new FeedbackBody(feedback(row));
  }

  @Transactional(readOnly = true)
  public CampaignList campaigns() {
    UUID pharmacyId = open(PatientRules.READ, PatientRules.CANNOT_READ).pharmacyId();
    pharmacy(pharmacyId, false);
    List<CampaignView> rows = new ArrayList<>();
    for (CrmCampaign campaign : campaigns.findByPharmacyIdOrderByRunAtDesc(pharmacyId)) {
      rows.add(campaign(campaign));
    }
    return new CampaignList(rows);
  }

  @Transactional
  public CampaignBody addCampaign(JsonNode body) {
    UUID pharmacyId = open(PatientRules.UPDATE, PatientRules.CANNOT_UPDATE).pharmacyId();
    pharmacy(pharmacyId, true);
    CampaignDraft draft = check(() -> PatientRules.campaign(object(body, PatientRules.CAMPAIGN)));
    List<Derived> audience =
        PatientRules.audience(directory(pharmacyId, clock.instant()), draft.segment());
    List<String> phones = new ArrayList<>();
    for (Derived row : audience) {
      phones.add(row.phone());
    }
    CrmCampaign row =
        CrmCampaign.create(
            pharmacyId,
            PatientRules.campaignName(draft.segment()),
            draft.segment(),
            draft.channel(),
            draft.message(),
            draft.offerLabel(),
            phones,
            clock.instant(),
            PENDING);
    campaigns.save(row);
    First first =
        audience.isEmpty() ? null : new First(audience.get(0).phone(), audience.get(0).name());
    return new CampaignBody(campaign(row), first);
  }

  @Transactional(readOnly = true)
  public ReminderList reminders() {
    UUID pharmacyId = open(PatientRules.READ, PatientRules.CANNOT_READ).pharmacyId();
    pharmacy(pharmacyId, false);
    List<ReminderView> rows = new ArrayList<>();
    for (PatientReminder row : reminders.findByPharmacyIdOrderByRunAtDesc(pharmacyId)) {
      rows.add(reminder(row));
    }
    return new ReminderList(rows);
  }

  @Transactional(readOnly = true)
  public FeedbackList feedbackList() {
    UUID pharmacyId = open(PatientRules.READ, PatientRules.CANNOT_READ).pharmacyId();
    pharmacy(pharmacyId, false);
    List<FeedbackView> rows = new ArrayList<>();
    for (PatientFeedback row : feedback.findByPharmacyIdOrderByRecordedAtDesc(pharmacyId)) {
      rows.add(feedback(row));
    }
    return new FeedbackList(rows);
  }

  @Transactional(readOnly = true)
  public Analytics analytics() {
    UUID pharmacyId = open(PatientRules.READ, PatientRules.CANNOT_READ).pharmacyId();
    pharmacy(pharmacyId, false);
    Instant now = clock.instant();
    List<Derived> rows = directory(pharmacyId, now);
    Summary summary = PatientRules.summarize(rows, refills(pharmacyId, now), rating(pharmacyId));
    List<Derived> leaders = PatientRules.leaders(rows);
    List<PatientRules.CampaignHit> hits = new ArrayList<>();
    for (CrmCampaign campaign : campaigns.findByPharmacyIdOrderByRunAtDesc(pharmacyId)) {
      hits.add(
          new PatientRules.CampaignHit(
              campaign.getId().toString(),
              campaign.getRunAt(),
              new HashSet<>(campaign.audience())));
    }
    List<PatientRules.SaleHit> sold = new ArrayList<>();
    for (PatientSale sale : sales.findByPharmacyId(pharmacyId)) {
      sold.add(
          new PatientRules.SaleHit(
              sale.getPhone(),
              sale.getNumber(),
              sale.getSoldAt(),
              sale.getPayable(),
              sale.getTender(),
              sale.getUnits()));
    }
    List<Leader> leaderRows = new ArrayList<>();
    for (Derived leader : leaders) {
      leaderRows.add(
          new Leader(
              leader.phone(),
              leader.name(),
              leader.r(),
              leader.f(),
              leader.m(),
              leader.score(),
              leader.orders(),
              PatientRules.money(leader.spent()),
              leader.segments()));
    }
    return new Analytics(
        PatientRules.money(PatientRules.averageLifetime(summary.lifetimeSales(), rows.size())),
        PatientRules.retention(summary.repeat(), rows.size()),
        summary.atRisk(),
        PatientRules.money(PatientRules.campaignSales(hits, sold)),
        leaders.size(),
        leaderRows);
  }

  @Transactional
  public void recordSale(
      UUID pharmacyId,
      String number,
      String patientName,
      String patientPhone,
      String prescribedBy,
      String tender,
      BigDecimal payable,
      int units,
      Instant soldAt) {
    recordSale(
        pharmacyId,
        number,
        patientName,
        patientPhone,
        prescribedBy,
        tender,
        payable,
        null,
        units,
        soldAt);
  }

  @Transactional
  public void recordSale(
      UUID pharmacyId,
      String number,
      String patientName,
      String patientPhone,
      String prescribedBy,
      String tender,
      BigDecimal payable,
      BigDecimal paid,
      int units,
      Instant soldAt) {
    if (!PatientRules.included(patientName)) {
      return;
    }
    check(
        () -> {
          applySale(
              pharmacyId,
              number,
              patientName,
              patientPhone,
              prescribedBy,
              tender,
              payable,
              paid,
              units,
              soldAt);
          return null;
        });
  }

  @Transactional
  public void recordReturn(
      UUID pharmacyId,
      String patientName,
      String patientPhone,
      String tender,
      String number,
      BigDecimal amount) {
    if (!PatientRules.included(patientName)) {
      return;
    }
    Optional<PatientUdhaar> bill = udhaar.findByPharmacyIdAndNumber(pharmacyId, number);
    if (bill.isEmpty()) {
      return;
    }
    Optional<Patient> patient = patients.findByPharmacyIdAndPhone(pharmacyId, patientPhone);
    if (patient.isEmpty()) {
      return;
    }
    BigDecimal open = bill.get().getPayable().subtract(bill.get().getReturned());
    if (open.signum() <= 0) {
      return;
    }
    BigDecimal applied = amount.compareTo(open) > 0 ? open : amount;
    bill.get().addReturned(applied);
    patient.get().addReturned(applied);
    udhaar.save(bill.get());
    patients.save(patient.get());
  }

  @Transactional
  public void linkByPhone(UUID pharmacyId, String phone, UUID customerAccountId) {
    Optional<Patient> patient = patients.findByPharmacyIdAndPhone(pharmacyId, phone);
    if (patient.isEmpty()) {
      return;
    }
    patient.get().link(customerAccountId);
    patients.save(patient.get());
  }

  @Transactional
  public int queueRefill(String phone, Instant runAt) {
    if (phone == null) {
      return 0;
    }
    int created = 0;
    for (UUID pharmacyId : patients.findPharmacyIdsByPhone(phone)) {
      reminders.save(PatientReminder.create(pharmacyId, phone, "refill", "sms", runAt, PENDING));
      created++;
    }
    return created;
  }

  @Transactional
  public void linkAccount(String phone, UUID customerAccountId) {
    for (UUID pharmacyId : patients.findPharmacyIdsByPhone(phone)) {
      linkByPhone(pharmacyId, phone, customerAccountId);
    }
  }

  public record Row(
      String phone,
      String name,
      int orders,
      String spent,
      int units,
      Instant lastAt,
      boolean rx,
      int points,
      String tier,
      List<String> segments,
      String creditOutstanding,
      long daysSince) {}

  public record SummaryView(
      int named,
      String lifetimeSales,
      int repeat,
      int chronic,
      String creditOutstanding,
      int active30,
      int atRisk,
      long refillsDue,
      int loyaltyPoints,
      String avgRating) {}

  public record AgingView(String key, String label, String amount, int count) {}

  public record PatientPage(
      List<Row> patients,
      SummaryView summary,
      List<AgingView> aging,
      int page,
      int size,
      int total) {}

  public record ProfileView(
      Integer age,
      String gender,
      String bloodGroup,
      String dob,
      String address,
      String conditions,
      String allergies,
      String note,
      boolean consent,
      boolean chronic,
      String creditLimit) {}

  public record PurchaseView(
      String number, Instant soldAt, String payable, String tender, int units) {}

  public record LedgerView(Instant at, String kind, String label, String amount, String ref) {}

  public record ReminderView(
      UUID id,
      String phone,
      String kind,
      String channel,
      Instant runAt,
      String status,
      Instant sentAt) {}

  public record FeedbackView(
      UUID id, String phone, int rating, Integer nps, String comment, Instant at) {}

  public record RedemptionView(UUID id, String phone, int points, Instant at) {}

  public record Detail(
      String phone,
      String name,
      int orders,
      String spent,
      int units,
      Instant firstAt,
      Instant lastAt,
      boolean rx,
      int points,
      int availablePoints,
      String tier,
      List<String> segments,
      String creditOutstanding,
      String given,
      String repaid,
      String outstanding,
      String creditLimit,
      long daysSince,
      ProfileView profile,
      List<PurchaseView> purchases,
      List<LedgerView> ledger,
      List<ReminderView> reminders,
      List<FeedbackView> feedback,
      List<RedemptionView> redemptions) {}

  public record PatientBody(Detail patient) {}

  public record CounterCustomer(
      boolean known, String phone, String name, String creditLimit, String outstanding) {}

  public record RepaymentView(
      String code, String phone, String amount, String mode, String note, Instant at) {}

  public record RepaymentBody(RepaymentView repayment) {}

  public record ReminderBody(ReminderView reminder) {}

  public record RedemptionBody(RedemptionView redemption) {}

  public record FeedbackBody(FeedbackView feedback) {}

  public record CampaignView(
      UUID id,
      String name,
      String segment,
      String channel,
      String message,
      String offerLabel,
      int reach,
      Instant runAt,
      String status,
      Instant sentAt) {}

  public record First(String phone, String name) {}

  public record CampaignBody(CampaignView campaign, First first) {}

  public record CampaignList(List<CampaignView> campaigns) {}

  public record ReminderList(List<ReminderView> reminders) {}

  public record FeedbackList(List<FeedbackView> feedback) {}

  public record Leader(
      String phone,
      String name,
      int r,
      int f,
      int m,
      int score,
      int orders,
      String spent,
      List<String> segments) {}

  public record Analytics(
      String averageLifetimeValue,
      int retentionPercent,
      int churnRisk,
      String campaignSales,
      int rfmLeaders,
      List<Leader> leaders) {}

  private void applySale(
      UUID pharmacyId,
      String number,
      String patientName,
      String patientPhone,
      String prescribedBy,
      String tender,
      BigDecimal payable,
      BigDecimal paid,
      int units,
      Instant soldAt) {
    if (sales.findByPharmacyIdAndNumber(pharmacyId, number).isPresent()) {
      return;
    }
    Optional<Patient> existing = patients.findByPharmacyIdAndPhone(pharmacyId, patientPhone);
    Split split = PatientRules.split(tender, payable, paid);
    if (split.udhaar().signum() > 0) {
      PatientRules.allowUdhaar(
          "udhaar",
          existing.map(Patient::outstanding).orElse(ZERO),
          existing.map(Patient::getCreditLimit).orElse(ZERO),
          split.udhaar());
    }
    Patient patient =
        existing.orElseGet(
            () -> Patient.open(pharmacyId, patientPhone, patientName, number, soldAt));
    patient.addSale(
        patientName,
        number,
        soldAt,
        units,
        payable,
        split.paid(),
        split.udhaar(),
        PatientRules.prescribed(prescribedBy));
    patients.saveAndFlush(patient);
    sales.save(
        PatientSale.create(
            pharmacyId,
            patientPhone,
            number,
            soldAt,
            payable,
            tender,
            units,
            PatientRules.prescribed(prescribedBy)));
    if (split.udhaar().signum() > 0) {
      udhaar.save(PatientUdhaar.open(pharmacyId, patientPhone, number, soldAt, split.udhaar()));
    }
  }

  private Detail detail(UUID pharmacyId, Patient patient) {
    Instant now = clock.instant();
    List<PatientRules.Fact> facts = new ArrayList<>();
    for (Patient stored : patients.findByPharmacyIdOrderByPhoneAsc(pharmacyId)) {
      facts.add(fact(stored));
    }
    Derived row = PatientRules.derive(fact(patient), PatientRules.maxSpent(facts), now);
    List<PurchaseView> purchases = new ArrayList<>();
    for (PatientRules.SaleHit sale :
        PatientRules.purchases(
            saleHits(sales.findByPharmacyIdAndPhone(pharmacyId, patient.getPhone())))) {
      purchases.add(
          new PurchaseView(
              sale.number(),
              sale.soldAt(),
              PatientRules.money(sale.payable()),
              sale.tender(),
              sale.units()));
    }
    List<PatientRules.UdhaarBill> bills = new ArrayList<>();
    for (PatientUdhaar bill : udhaar.findByPharmacyIdAndPhone(pharmacyId, patient.getPhone())) {
      bills.add(
          new PatientRules.UdhaarBill(
              bill.getPhone(),
              bill.getNumber(),
              bill.getSoldAt(),
              bill.getPayable(),
              bill.getReturned()));
    }
    List<PatientRules.RepaymentHit> repaid = new ArrayList<>();
    for (CreditRepayment repayment :
        repayments.findByPharmacyIdAndPhoneOrderByRecordedAtDesc(pharmacyId, patient.getPhone())) {
      repaid.add(
          new PatientRules.RepaymentHit(
              repayment.getRecordedAt(),
              repayment.getCode(),
              repayment.getMode(),
              repayment.getNote(),
              repayment.getAmount()));
    }
    List<PatientRules.RedemptionHit> redeemed = new ArrayList<>();
    for (LoyaltyRedemption redemption :
        redemptions.findByPharmacyIdAndPhoneOrderByRecordedAtDesc(pharmacyId, patient.getPhone())) {
      redeemed.add(
          new PatientRules.RedemptionHit(
              redemption.getRecordedAt(), redemption.getId().toString(), redemption.getPoints()));
    }
    List<LedgerView> ledger = new ArrayList<>();
    for (PatientRules.LedgerLine line : PatientRules.ledger(bills, repaid, redeemed)) {
      ledger.add(
          new LedgerView(
              line.at(), line.kind(), line.label(), PatientRules.money(line.amount()), line.ref()));
    }
    List<ReminderView> reminderRows = new ArrayList<>();
    for (PatientReminder reminder :
        reminders.findByPharmacyIdAndPhoneOrderByRunAtDesc(pharmacyId, patient.getPhone())) {
      reminderRows.add(reminder(reminder));
    }
    List<FeedbackView> feedbackRows = new ArrayList<>();
    for (PatientFeedback note :
        feedback.findByPharmacyIdAndPhoneOrderByRecordedAtDesc(pharmacyId, patient.getPhone())) {
      feedbackRows.add(feedback(note));
    }
    List<RedemptionView> redemptionRows = new ArrayList<>();
    for (LoyaltyRedemption redemption :
        redemptions.findByPharmacyIdAndPhoneOrderByRecordedAtDesc(pharmacyId, patient.getPhone())) {
      redemptionRows.add(redemption(redemption));
    }
    return new Detail(
        row.phone(),
        row.name(),
        row.orders(),
        PatientRules.money(row.spent()),
        row.units(),
        row.firstAt(),
        row.lastAt(),
        row.rx(),
        row.points(),
        row.availablePoints(),
        row.tier(),
        row.segments(),
        PatientRules.money(row.outstanding()),
        PatientRules.money(row.given()),
        PatientRules.money(row.repaid()),
        PatientRules.money(row.outstanding()),
        PatientRules.money(patient.getCreditLimit()),
        row.daysSince(),
        new ProfileView(
            row.age(),
            row.gender(),
            row.bloodGroup(),
            patient.getDob(),
            patient.getAddress(),
            row.conditions(),
            row.allergies(),
            row.note(),
            row.consent(),
            row.chronic(),
            PatientRules.money(patient.getCreditLimit())),
        purchases,
        ledger,
        reminderRows,
        feedbackRows,
        redemptionRows);
  }

  private static List<PatientRules.SaleHit> saleHits(List<PatientSale> rows) {
    List<PatientRules.SaleHit> hits = new ArrayList<>();
    for (PatientSale sale : rows) {
      hits.add(
          new PatientRules.SaleHit(
              sale.getPhone(),
              sale.getNumber(),
              sale.getSoldAt(),
              sale.getPayable(),
              sale.getTender(),
              sale.getUnits()));
    }
    return hits;
  }

  private List<Derived> directory(UUID pharmacyId, Instant now) {
    List<PatientRules.Fact> facts = new ArrayList<>();
    for (Patient patient : patients.findByPharmacyIdOrderByPhoneAsc(pharmacyId)) {
      facts.add(fact(patient));
    }
    BigDecimal max = PatientRules.maxSpent(facts);
    List<Derived> rows = new ArrayList<>();
    for (PatientRules.Fact fact : facts) {
      rows.add(PatientRules.derive(fact, max, now));
    }
    return rows;
  }

  private long refills(UUID pharmacyId, Instant now) {
    List<PatientRules.ReminderMark> marks = new ArrayList<>();
    for (PatientReminder row : reminders.findByPharmacyIdOrderByRunAtDesc(pharmacyId)) {
      marks.add(new PatientRules.ReminderMark(row.getKind(), row.getRunAt(), row.getSentAt()));
    }
    return PatientRules.refillsDue(marks, now);
  }

  private BigDecimal rating(UUID pharmacyId) {
    List<Integer> ratings = new ArrayList<>();
    for (PatientFeedback row : feedback.findByPharmacyIdOrderByRecordedAtDesc(pharmacyId)) {
      ratings.add(row.getRating());
    }
    return PatientRules.avgRating(ratings);
  }

  private List<PatientRules.UdhaarBill> udhaarBills(UUID pharmacyId) {
    List<PatientRules.UdhaarBill> bills = new ArrayList<>();
    for (PatientUdhaar row : udhaar.findByPharmacyId(pharmacyId)) {
      bills.add(
          new PatientRules.UdhaarBill(
              row.getPhone(),
              row.getNumber(),
              row.getSoldAt(),
              row.getPayable(),
              row.getReturned()));
    }
    return bills;
  }

  private static PatientRules.Fact fact(Patient patient) {
    return new PatientRules.Fact(
        patient.getPhone(),
        patient.getName(),
        patient.getOrders(),
        patient.getUnits(),
        patient.getSpent(),
        patient.getPaidSpend(),
        patient.isRx(),
        patient.getFirstAt(),
        patient.getLastAt(),
        patient.getUdhaarGiven(),
        patient.getUdhaarReturned(),
        patient.getRepaid(),
        patient.getRedeemedPoints(),
        patient.getAge(),
        patient.getGender(),
        patient.getBloodGroup(),
        patient.getConditions(),
        patient.getAllergies(),
        patient.getNote(),
        patient.isConsent(),
        patient.isChronic());
  }

  private static PatientRules.Profile profile(Patient patient) {
    return new PatientRules.Profile(
        patient.getAge(),
        patient.getGender(),
        patient.getBloodGroup(),
        patient.getDob(),
        patient.getAddress(),
        patient.getConditions(),
        patient.getAllergies(),
        patient.getNote(),
        patient.isConsent(),
        patient.isChronic(),
        patient.getCreditLimit());
  }

  private static Row row(Derived row) {
    return new Row(
        row.phone(),
        row.name(),
        row.orders(),
        PatientRules.money(row.spent()),
        row.units(),
        row.lastAt(),
        row.rx(),
        row.points(),
        row.tier(),
        row.segments(),
        PatientRules.money(row.outstanding()),
        row.daysSince());
  }

  private static SummaryView summary(Summary summary) {
    return new SummaryView(
        summary.named(),
        PatientRules.money(summary.lifetimeSales()),
        summary.repeat(),
        summary.chronic(),
        PatientRules.money(summary.creditOutstanding()),
        summary.active30(),
        summary.atRisk(),
        summary.refillsDue(),
        summary.loyaltyPoints(),
        summary.avgRating() == null ? null : PatientRules.money(summary.avgRating()));
  }

  private static List<AgingView> aging(List<PatientRules.Bucket> buckets) {
    List<AgingView> rows = new ArrayList<>();
    for (PatientRules.Bucket bucket : buckets) {
      rows.add(
          new AgingView(
              bucket.key(), bucket.label(), PatientRules.money(bucket.amount()), bucket.count()));
    }
    return rows;
  }

  private static RepaymentBody repaymentBody(CreditRepayment row) {
    return new RepaymentBody(
        new RepaymentView(
            row.getCode(),
            row.getPhone(),
            PatientRules.money(row.getAmount()),
            row.getMode(),
            row.getNote(),
            row.getRecordedAt()));
  }

  private static ReminderView reminder(PatientReminder row) {
    return new ReminderView(
        row.getId(),
        row.getPhone(),
        row.getKind(),
        row.getChannel(),
        row.getRunAt(),
        row.getStatus(),
        row.getSentAt());
  }

  private static FeedbackView feedback(PatientFeedback row) {
    return new FeedbackView(
        row.getId(),
        row.getPhone(),
        row.getRating(),
        row.getNps(),
        row.getComment(),
        row.getRecordedAt());
  }

  private static RedemptionView redemption(LoyaltyRedemption row) {
    return new RedemptionView(row.getId(), row.getPhone(), row.getPoints(), row.getRecordedAt());
  }

  private static CampaignView campaign(CrmCampaign row) {
    return new CampaignView(
        row.getId(),
        row.getName(),
        row.getSegment(),
        row.getChannel(),
        row.getMessage(),
        row.getOfferLabel(),
        row.getReach(),
        row.getRunAt(),
        row.getStatus(),
        row.getSentAt());
  }

  private Patient require(UUID pharmacyId, String phone) {
    return patients
        .findByPharmacyIdAndPhone(pharmacyId, phone)
        .orElseThrow(() -> ApiException.notFound(PatientRules.NOT_FOUND));
  }

  private Principal open(String key, String denied) {
    Principal actor = CurrentPrincipal.require();
    if (!AccessPolicy.pharmacy(actor, actor.pharmacyId(), key)) {
      throw ApiException.forbidden(denied);
    }
    return actor;
  }

  private void pharmacy(UUID pharmacyId, boolean lock) {
    Optional<Pharmacy> row =
        lock ? pharmacies.lockById(pharmacyId) : pharmacies.findById(pharmacyId);
    if (row.isEmpty()) {
      throw ApiException.notFound(PatientRules.PHARMACY_MISSING);
    }
  }

  private Map<String, Object> repaymentFields(JsonNode body) {
    Map<String, Object> fields = object(body, PatientRules.REPAYMENT);
    JsonNode amount = body.get("amount");
    if (amount != null && amount.isNumber()) {
      fields.put("amount", amount.decimalValue().toPlainString());
    }
    return fields;
  }

  private static Map<String, Object> object(JsonNode body, String message) {
    if (body == null || !body.isObject()) {
      throw ApiException.badRequest(message);
    }
    return JSON.convertValue(body, MAP);
  }

  private static <T> T check(Supplier<T> call) {
    try {
      return call.get();
    } catch (PatientRules.Invalid invalid) {
      throw ApiException.badRequest(invalid.getMessage());
    }
  }
}
