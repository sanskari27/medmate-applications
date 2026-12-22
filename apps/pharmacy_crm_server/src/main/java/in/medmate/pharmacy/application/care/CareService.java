package in.medmate.pharmacy.application.care;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.application.care.CareViews.Board;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.DrugPublic;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.PublicProducts;
import in.medmate.pharmacy.application.catalog.CatalogProductService;
import in.medmate.pharmacy.application.crm.PatientService;
import in.medmate.pharmacy.application.customer.CustomerProfileService;
import in.medmate.pharmacy.application.notifications.Notice;
import in.medmate.pharmacy.application.notifications.ports.Notices;
import in.medmate.pharmacy.domain.care.CareBoard;
import in.medmate.pharmacy.domain.care.CareBoard.DoseRow;
import in.medmate.pharmacy.domain.care.CareBoard.MedicineRow;
import in.medmate.pharmacy.domain.care.CareBoard.Person;
import in.medmate.pharmacy.domain.care.CareReminder;
import in.medmate.pharmacy.domain.care.CareRequests;
import in.medmate.pharmacy.domain.care.CareRequests.LineDraft;
import in.medmate.pharmacy.domain.care.CareRequests.MedicineDraft;
import in.medmate.pharmacy.domain.care.CareRequests.MemberDraft;
import in.medmate.pharmacy.domain.care.CareRequests.PrescriptionDraft;
import in.medmate.pharmacy.domain.care.CareRequests.ScheduleDraft;
import in.medmate.pharmacy.domain.care.CareRequests.ScheduleLine;
import in.medmate.pharmacy.domain.care.CustomerDose;
import in.medmate.pharmacy.domain.care.CustomerMedicine;
import in.medmate.pharmacy.domain.care.CustomerMedicineTime;
import in.medmate.pharmacy.domain.care.CustomerPrescription;
import in.medmate.pharmacy.domain.care.CustomerPrescriptionLine;
import in.medmate.pharmacy.domain.care.FamilyMember;
import in.medmate.pharmacy.domain.care.Invalid;
import in.medmate.pharmacy.domain.customer.CustomerAccess;
import in.medmate.pharmacy.domain.customer.ProfileRules;
import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.domain.notifications.Audience;
import in.medmate.pharmacy.persistence.care.CareReminderRepository;
import in.medmate.pharmacy.persistence.care.CustomerDoseRepository;
import in.medmate.pharmacy.persistence.care.CustomerMedicineRepository;
import in.medmate.pharmacy.persistence.care.CustomerMedicineTimeRepository;
import in.medmate.pharmacy.persistence.care.CustomerPrescriptionLineRepository;
import in.medmate.pharmacy.persistence.care.CustomerPrescriptionRepository;
import in.medmate.pharmacy.persistence.care.FamilyMemberRepository;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CareService {

  private static final String DOSE_MISSING = "Dose was not found";
  private static final String CANNOT = "This dose cannot be changed";
  private static final String MEMBER_MISSING = "Family member was not found";
  private static final String MEDICINE_MISSING = "Medicine was not found";
  private static final String COMPLETE = "This medicine course is already complete";
  private static final String PRESCRIPTION_MISSING = "Prescription was not found";
  private static final String ALREADY = "This medicine is already on a schedule";
  private static final String CATALOGUE = "Medicine was not found in the catalogue";
  private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm");

  private final AccountRepository accounts;
  private final CustomerProfileService profiles;
  private final PatientService patients;
  private final CatalogProductService catalog;
  private final FamilyMemberRepository members;
  private final CustomerPrescriptionRepository prescriptions;
  private final CustomerPrescriptionLineRepository lines;
  private final CustomerMedicineRepository medicines;
  private final CustomerMedicineTimeRepository times;
  private final CustomerDoseRepository doses;
  private final CareReminderRepository reminders;
  private final Notices notices;
  private final AppClock clock;

  public CareService(
      AccountRepository accounts,
      CustomerProfileService profiles,
      PatientService patients,
      CatalogProductService catalog,
      FamilyMemberRepository members,
      CustomerPrescriptionRepository prescriptions,
      CustomerPrescriptionLineRepository lines,
      CustomerMedicineRepository medicines,
      CustomerMedicineTimeRepository times,
      CustomerDoseRepository doses,
      CareReminderRepository reminders,
      Notices notices,
      AppClock clock) {
    this.accounts = accounts;
    this.profiles = profiles;
    this.patients = patients;
    this.catalog = catalog;
    this.members = members;
    this.prescriptions = prescriptions;
    this.lines = lines;
    this.medicines = medicines;
    this.times = times;
    this.doses = doses;
    this.reminders = reminders;
    this.notices = notices;
    this.clock = clock;
  }

  @Transactional
  public MemberList listMembers() {
    Account account = account();
    LocalDate today = clock.today();
    ensureSelf(account);
    materialize(account.getId(), today);
    return new MemberList(today.toString(), views(account.getId(), today));
  }

  @Transactional
  public MemberBody createMember(JsonNode body) {
    Account account = account();
    MemberDraft draft = check(() -> CareRequests.member(body, clock.today()));
    FamilyMember row =
        members.save(
            FamilyMember.create(
                account.getId(),
                draft.displayName(),
                draft.relation(),
                draft.ageYears(),
                draft.birthday(),
                CareRequests.join(draft.conditions()),
                CareRequests.join(draft.allergies()),
                draft.mobile(),
                clock.instant()));
    return view(row, null, clock.today());
  }

  @Transactional(readOnly = true)
  public MemberBody member(UUID id) {
    Account account = account();
    FamilyMember row = requireMember(account.getId(), id);
    return view(row, count(account.getId(), clock.today()).get(row.getId()), clock.today());
  }

  @Transactional
  public MemberBody updateMember(UUID id, JsonNode body) {
    Account account = account();
    FamilyMember row = requireMember(account.getId(), id);
    MemberDraft next = check(() -> CareRequests.member(body, draft(row), clock.today()));
    row.apply(
        next.displayName(),
        next.relation(),
        next.ageYears(),
        next.birthday(),
        CareRequests.join(next.conditions()),
        CareRequests.join(next.allergies()),
        next.mobile(),
        next.consent(),
        clock.instant());
    members.save(row);
    return view(row, count(account.getId(), clock.today()).get(row.getId()), clock.today());
  }

  @Transactional
  public Board board(String memberId, String date) {
    Account account = account();
    LocalDate today = clock.today();
    LocalDate selected = check(() -> CareBoard.selected(today, date));
    ensureSelf(account);
    materialize(account.getId(), today);
    UUID filter = filter(account.getId(), memberId);
    List<FamilyMember> people = sorted(account.getId());
    List<Person> names = new ArrayList<>();
    for (FamilyMember person : people) {
      names.add(new Person(person.getId(), person.getDisplayName(), person.getRelation()));
    }
    List<CustomerMedicine> active = medicines.findByAccountIdAndCompletedAtIsNull(account.getId());
    Map<UUID, CustomerMedicine> shown = new HashMap<>();
    for (CustomerMedicine medicine : active) {
      if (filter == null || filter.equals(medicine.getMemberId())) {
        shown.put(medicine.getId(), medicine);
      }
    }
    Map<UUID, List<LocalTime>> clocks = timesOf(new ArrayList<>(shown.values()));
    List<DoseRow> rows = new ArrayList<>();
    for (CustomerDose dose :
        doses.findByAccountIdAndScheduledOnBetween(account.getId(), today.minusDays(6), today)) {
      CustomerMedicine medicine = shown.get(dose.getMedicineId());
      if (medicine == null) {
        continue;
      }
      rows.add(
          new DoseRow(
              dose.getId(),
              medicine.getId(),
              medicine.getName(),
              medicine.getDoseAmount(),
              medicine.getDoseUnit(),
              medicine.getFood(),
              dose.getScheduledOn(),
              dose.getScheduledAt(),
              dose.getStatus()));
    }
    List<MedicineRow> cards = new ArrayList<>();
    for (CustomerMedicine medicine : shown.values()) {
      cards.add(
          new MedicineRow(
              medicine.getId(),
              medicine.getName(),
              medicine.getProductId(),
              medicine.getStockUnits(),
              medicine.getUnitsPerDose(),
              medicine.getDoseUnit(),
              medicine.getWeekdays(),
              clocks.getOrDefault(medicine.getId(), List.of())));
    }
    return CareViews.present(
        today,
        selected,
        clock.instant(),
        filter,
        names,
        rows,
        cards,
        openPrescription(account.getId()));
  }

  @Transactional
  public DoseBody mark(UUID id, String action) {
    Account account = account();
    CustomerDose dose =
        doses
            .findByIdAndAccountId(id, account.getId())
            .orElseThrow(() -> ApiException.notFound(DOSE_MISSING));
    CustomerMedicine medicine =
        medicines
            .lock(dose.getMedicineId(), account.getId())
            .orElseThrow(() -> ApiException.notFound(MEDICINE_MISSING));
    CareBoard.Delta delta =
        CareBoard.delta(
            dose.getStatus(),
            action,
            medicine.getUnitsPerDose(),
            medicine.getStockUnits(),
            dose.getUnitsRemoved());
    if (delta == null) {
      throw ApiException.badRequest(CANNOT);
    }
    Instant acted = "pending".equals(delta.status()) ? null : clock.instant();
    int updated =
        doses.changeStatus(
            dose.getId(),
            account.getId(),
            dose.getStatus(),
            delta.status(),
            acted,
            delta.unitsRemoved());
    if (updated == 0) {
      throw ApiException.badRequest(CANNOT);
    }
    if (delta.change().signum() != 0) {
      medicine.addStock(delta.change(), clock.instant());
      medicines.save(medicine);
    }
    return new DoseBody(new DoseView(dose.getId(), delta.status()));
  }

  @Transactional
  public MedicineBody createMedicine(JsonNode body) {
    Account account = account();
    ensureSelf(account);
    MedicineDraft draft = check(() -> CareRequests.medicine(body, clock.today()));
    requireMember(account.getId(), draft.memberId());
    if (draft.checkProduct()) {
      requireProduct(draft.productId());
    }
    CustomerMedicine row =
        medicines.save(
            CustomerMedicine.create(
                account.getId(),
                draft.memberId(),
                null,
                draft.productId(),
                draft.name(),
                draft.doseAmount(),
                draft.doseUnit(),
                draft.food(),
                draft.weekdays(),
                draft.startsOn(),
                draft.endsOn(),
                draft.stockUnits(),
                draft.reminders(),
                draft.note(),
                clock.instant()));
    replaceTimes(row.getId(), draft.times());
    return medicineView(row, draft.times());
  }

  @Transactional(readOnly = true)
  public MedicineBody medicine(UUID id) {
    Account account = account();
    CustomerMedicine row = requireMedicine(account.getId(), id);
    return medicineView(row, timesOf(List.of(row)).getOrDefault(row.getId(), List.of()));
  }

  @Transactional
  public MedicineBody updateMedicine(UUID id, JsonNode body) {
    Account account = account();
    CustomerMedicine row = requireMedicine(account.getId(), id);
    if (row.getCompletedAt() != null) {
      throw ApiException.badRequest(COMPLETE);
    }
    MedicineDraft current =
        new MedicineDraft(
            row.getMemberId(),
            row.getProductId(),
            false,
            row.getName(),
            row.getDoseAmount(),
            row.getDoseUnit(),
            row.getFood(),
            row.getWeekdays(),
            row.getStartsOn(),
            row.getEndsOn(),
            row.getStockUnits(),
            row.isReminders(),
            row.getNote(),
            timesOf(List.of(row)).getOrDefault(row.getId(), List.of()));
    MedicineDraft next = check(() -> CareRequests.medicine(body, current, clock.today()));
    requireMember(account.getId(), next.memberId());
    if (next.checkProduct()) {
      requireProduct(next.productId());
    }
    row.apply(
        next.memberId(),
        next.productId(),
        next.name(),
        next.doseAmount(),
        next.doseUnit(),
        next.food(),
        next.weekdays(),
        next.startsOn(),
        next.endsOn(),
        next.stockUnits(),
        next.reminders(),
        next.note(),
        clock.instant());
    medicines.save(row);
    replaceTimes(row.getId(), next.times());
    doses.deletePendingFrom(row.getId(), account.getId(), clock.today());
    return medicineView(row, next.times());
  }

  @Transactional
  public MedicineBody complete(UUID id) {
    Account account = account();
    CustomerMedicine row = requireMedicine(account.getId(), id);
    if (row.getCompletedAt() != null) {
      throw ApiException.badRequest(COMPLETE);
    }
    LocalDate ends = CareBoard.completeEndsOn(row.getStartsOn(), row.getEndsOn(), clock.today());
    int updated = medicines.complete(row.getId(), account.getId(), ends, clock.instant());
    if (updated == 0) {
      throw ApiException.badRequest(COMPLETE);
    }
    row.markComplete(ends, clock.instant());
    doses.deletePendingFrom(row.getId(), account.getId(), clock.today());
    return medicineView(row, timesOf(List.of(row)).getOrDefault(row.getId(), List.of()));
  }

  @Transactional
  public RefillBody refill(UUID id) {
    Account account = account();
    CustomerMedicine row = requireMedicine(account.getId(), id);
    int days =
        CareBoard.supplyDays(
            row.getStockUnits(),
            row.getUnitsPerDose(),
            row.getWeekdays(),
            timesOf(List.of(row)).getOrDefault(row.getId(), List.of()).size());
    if (row.getCompletedAt() != null || days > 7 || !profiles.sharesHealth(account.getId())) {
      return new RefillBody(false);
    }
    int created = patients.queueRefill(ProfileRules.national(account.getPhone()), clock.instant());
    return new RefillBody(created > 0);
  }

  @Transactional
  public PrescriptionBody createPrescription(JsonNode body) {
    Account account = account();
    PrescriptionDraft draft = check(() -> CareRequests.prescription(body));
    for (LineDraft line : draft.lines()) {
      requireProduct(line.productId());
    }
    CustomerPrescription row =
        prescriptions.save(
            CustomerPrescription.create(
                account.getId(), draft.source(), draft.issuedOn(), clock.instant()));
    List<CustomerPrescriptionLine> stored = new ArrayList<>();
    for (LineDraft line : draft.lines()) {
      stored.add(
          lines.save(
              CustomerPrescriptionLine.create(
                  row.getId(), line.productId(), line.name(), line.doseLabel())));
    }
    return new PrescriptionBody(prescription(row, stored));
  }

  @Transactional(readOnly = true)
  public PrescriptionList listPrescriptions() {
    Account account = account();
    List<CustomerPrescription> rows =
        prescriptions.findByAccountIdOrderByIssuedOnDescCreatedAtDescIdDesc(account.getId());
    Map<UUID, Boolean> open = openLines(rows);
    List<PrescriptionItem> items = new ArrayList<>();
    for (CustomerPrescription row : rows) {
      items.add(
          new PrescriptionItem(
              row.getId(),
              row.getSource(),
              row.getIssuedOn().toString(),
              open.getOrDefault(row.getId(), false)));
    }
    return new PrescriptionList(items);
  }

  @Transactional(readOnly = true)
  public PrescriptionBody prescription(UUID id) {
    Account account = account();
    CustomerPrescription row =
        prescriptions
            .findByIdAndAccountId(id, account.getId())
            .orElseThrow(() -> ApiException.notFound(PRESCRIPTION_MISSING));
    return new PrescriptionBody(
        prescription(row, lines.findByPrescriptionIdOrderByNameAscIdAsc(row.getId())));
  }

  @Transactional
  public ScheduledBody schedule(UUID id, JsonNode body) {
    Account account = account();
    ensureSelf(account);
    CustomerPrescription prescription =
        prescriptions
            .findByIdAndAccountId(id, account.getId())
            .orElseThrow(() -> ApiException.notFound(PRESCRIPTION_MISSING));
    ScheduleDraft draft = check(() -> CareRequests.schedule(body));
    requireMember(account.getId(), draft.memberId());
    int scheduled = 0;
    for (ScheduleLine line : draft.lines()) {
      CustomerPrescriptionLine stored =
          lines
              .findById(line.lineId())
              .orElseThrow(() -> ApiException.notFound(PRESCRIPTION_MISSING));
      if (!prescription.getId().equals(stored.getPrescriptionId())) {
        throw ApiException.notFound(PRESCRIPTION_MISSING);
      }
      requireProduct(stored.getProductId());
      if (lines.claim(stored.getId(), prescription.getId()) == 0) {
        throw ApiException.badRequest(ALREADY);
      }
      LocalDate starts = clock.today();
      CustomerMedicine row =
          CustomerMedicine.create(
              account.getId(),
              draft.memberId(),
              stored.getId(),
              stored.getProductId(),
              stored.getName(),
              line.doseAmount(),
              line.doseUnit(),
              line.food(),
              line.weekdays(),
              starts,
              starts.plusDays(line.days() - 1L),
              line.stockUnits(),
              true,
              null,
              clock.instant());
      try {
        medicines.saveAndFlush(row);
      } catch (DataIntegrityViolationException ex) {
        throw ApiException.badRequest(ALREADY);
      }
      replaceTimes(row.getId(), line.times());
      scheduled++;
    }
    return new ScheduledBody(scheduled);
  }

  private void materialize(UUID accountId, LocalDate today) {
    List<CustomerMedicine> active = medicines.findByAccountIdAndCompletedAtIsNull(accountId);
    if (active.isEmpty()) {
      return;
    }
    Map<UUID, List<LocalTime>> clocks = timesOf(active);
    Map<String, CustomerDose> have = new HashMap<>();
    for (CustomerDose dose :
        doses.findByAccountIdAndScheduledOnBetween(accountId, today.minusDays(6), today)) {
      have.put(key(dose.getMedicineId(), dose.getScheduledOn(), dose.getScheduledAt()), dose);
    }
    for (CustomerMedicine medicine : active) {
      for (LocalDate day : CareBoard.window(today)) {
        if (!CareBoard.serves(
            day, medicine.getStartsOn(), medicine.getEndsOn(), medicine.getWeekdays())) {
          continue;
        }
        for (LocalTime time : clocks.getOrDefault(medicine.getId(), List.of())) {
          CustomerDose dose = have.get(key(medicine.getId(), day, time));
          if (dose == null) {
            dose = insertDose(accountId, medicine, day, time);
            have.put(key(medicine.getId(), day, time), dose);
          }
          if (medicine.isReminders() && !reminders.existsByDoseId(dose.getId())) {
            queue(accountId, dose, day, time);
          }
        }
      }
    }
  }

  private CustomerDose insertDose(
      UUID accountId, CustomerMedicine medicine, LocalDate day, LocalTime time) {
    CustomerDose pending =
        CustomerDose.pending(accountId, medicine.getId(), medicine.getMemberId(), day, time);
    doses.insertPending(
        pending.getId(), accountId, medicine.getId(), medicine.getMemberId(), day, time);
    return doses
        .findByMedicineIdAndScheduledOnAndScheduledAt(medicine.getId(), day, time)
        .orElseThrow();
  }

  private void queue(UUID accountId, CustomerDose dose, LocalDate day, LocalTime time) {
    CareReminder pending = CareReminder.queue(accountId, dose.getId(), CareBoard.runAt(day, time));
    if (reminders.insertIgnore(pending.getId(), accountId, dose.getId(), pending.getRunAt()) == 0) {
      return;
    }
    CareReminder row = reminders.findByDoseId(dose.getId()).orElseThrow();
    if (notices.send(
        new Notice(
            accountId,
            Audience.CUSTOMER,
            "care_reminder",
            "Time for your medicine",
            "A dose is due.",
            dose.getId().toString()))) {
      row.markSent(clock.instant());
    }
  }

  private FamilyMember ensureSelf(Account account) {
    return members
        .findByAccountIdAndRelation(account.getId(), "self")
        .orElseGet(() -> insertSelf(account));
  }

  private FamilyMember insertSelf(Account account) {
    FamilyMember row =
        FamilyMember.self(
            account.getId(), CareBoard.selfName(account.getDisplayName()), clock.instant());
    try {
      return members.saveAndFlush(row);
    } catch (DataIntegrityViolationException ex) {
      return members.findByAccountIdAndRelation(account.getId(), "self").orElseThrow(() -> ex);
    }
  }

  private UUID openPrescription(UUID accountId) {
    List<CustomerPrescription> rows =
        prescriptions.findByAccountIdOrderByIssuedOnDescCreatedAtDescIdDesc(accountId);
    Map<UUID, Boolean> open = openLines(rows);
    for (CustomerPrescription row : rows) {
      if (open.getOrDefault(row.getId(), false)) {
        return row.getId();
      }
    }
    return null;
  }

  private Map<UUID, Boolean> openLines(List<CustomerPrescription> rows) {
    Map<UUID, Boolean> open = new HashMap<>();
    if (rows.isEmpty()) {
      return open;
    }
    List<UUID> ids = new ArrayList<>();
    for (CustomerPrescription row : rows) {
      ids.add(row.getId());
      open.put(row.getId(), false);
    }
    for (CustomerPrescriptionLine line : lines.findByPrescriptionIdIn(ids)) {
      if (!line.isScheduled()) {
        open.put(line.getPrescriptionId(), true);
      }
    }
    return open;
  }

  private PrescriptionView prescription(
      CustomerPrescription row, List<CustomerPrescriptionLine> stored) {
    Map<String, Boolean> rx = rx(stored);
    List<LineView> views = new ArrayList<>();
    for (CustomerPrescriptionLine line : stored) {
      boolean required =
          line.getProductId() != null && Boolean.TRUE.equals(rx.get(line.getProductId()));
      views.add(
          new LineView(
              line.getId(),
              line.getProductId(),
              line.getName(),
              line.getDoseLabel(),
              line.isScheduled(),
              required));
    }
    return new PrescriptionView(row.getId(), row.getSource(), row.getIssuedOn().toString(), views);
  }

  private Map<String, Boolean> rx(List<CustomerPrescriptionLine> stored) {
    Set<String> ids = new LinkedHashSet<>();
    for (CustomerPrescriptionLine line : stored) {
      if (line.getProductId() != null) {
        ids.add(line.getProductId());
      }
    }
    Map<String, Boolean> flags = new HashMap<>();
    if (ids.isEmpty()) {
      return flags;
    }
    PublicProducts found = catalog.many(String.join(",", ids));
    for (DrugPublic drug : found.drug()) {
      flags.put(drug.productId(), drug.prescriptionRequired());
    }
    return flags;
  }

  private void requireProduct(String productId) {
    if (productId == null) {
      return;
    }
    PublicProducts found = catalog.many(productId);
    if (found.drug().isEmpty() && found.fmcg().isEmpty()) {
      throw ApiException.badRequest(CATALOGUE);
    }
  }

  private List<MemberView> views(UUID accountId, LocalDate today) {
    Map<UUID, Count> counts = count(accountId, today);
    List<MemberView> views = new ArrayList<>();
    for (FamilyMember member : sorted(accountId)) {
      views.add(view(member, counts.get(member.getId()), today).member());
    }
    return views;
  }

  private Map<UUID, Count> count(UUID accountId, LocalDate today) {
    Map<UUID, Count> counts = new HashMap<>();
    Set<UUID> active = new HashSet<>();
    for (CustomerMedicine medicine : medicines.findByAccountIdAndCompletedAtIsNull(accountId)) {
      active.add(medicine.getId());
      count(counts, medicine.getMemberId()).medicines++;
    }
    for (CustomerDose dose : doses.findByAccountIdAndScheduledOn(accountId, today)) {
      if (!active.contains(dose.getMedicineId())) {
        continue;
      }
      Count count = count(counts, dose.getMemberId());
      count.total++;
      if ("taken".equals(dose.getStatus())) {
        count.taken++;
      }
    }
    return counts;
  }

  private static Count count(Map<UUID, Count> counts, UUID memberId) {
    Count count = counts.get(memberId);
    if (count == null) {
      count = new Count();
      counts.put(memberId, count);
    }
    return count;
  }

  private List<FamilyMember> sorted(UUID accountId) {
    List<FamilyMember> rows = new ArrayList<>(members.findByAccountId(accountId));
    rows.sort(
        Comparator.comparing((FamilyMember member) -> !"self".equals(member.getRelation()))
            .thenComparing(FamilyMember::getDisplayName)
            .thenComparing(FamilyMember::getId));
    return rows;
  }

  private MemberBody view(FamilyMember member, Count count, LocalDate today) {
    Count safe = count == null ? new Count() : count;
    return new MemberBody(
        new MemberView(
            member.getId(),
            member.getDisplayName(),
            member.getRelation(),
            CareBoard.age(member.getAgeYears(), member.getBirthday(), today),
            member.getBirthday() == null ? null : member.getBirthday().toString(),
            CareRequests.split(member.getConditions()),
            CareRequests.split(member.getAllergies()),
            member.getMobile(),
            member.isConsent(),
            safe.medicines,
            safe.taken,
            safe.total));
  }

  private static MemberDraft draft(FamilyMember member) {
    return new MemberDraft(
        member.getDisplayName(),
        member.getRelation(),
        member.getAgeYears(),
        member.getBirthday(),
        CareRequests.split(member.getConditions()),
        CareRequests.split(member.getAllergies()),
        member.getMobile(),
        member.isConsent());
  }

  private MedicineBody medicineView(CustomerMedicine row, List<LocalTime> clockTimes) {
    List<String> labels = new ArrayList<>();
    for (LocalTime time : clockTimes) {
      labels.add(CLOCK.format(time));
    }
    return new MedicineBody(
        new MedicineView(
            row.getId(),
            row.getMemberId(),
            row.getProductId(),
            row.getName(),
            shown(row.getDoseAmount()),
            row.getDoseUnit(),
            row.getFood(),
            row.getWeekdays(),
            row.getStartsOn().toString(),
            row.getEndsOn() == null ? null : row.getEndsOn().toString(),
            shown(row.getStockUnits()),
            shown(row.getUnitsPerDose()),
            row.isReminders(),
            row.getNote(),
            labels,
            CareBoard.supplyDays(
                row.getStockUnits(), row.getUnitsPerDose(), row.getWeekdays(), clockTimes.size())));
  }

  private Map<UUID, List<LocalTime>> timesOf(List<CustomerMedicine> rows) {
    Map<UUID, List<LocalTime>> clocks = new HashMap<>();
    if (rows.isEmpty()) {
      return clocks;
    }
    List<UUID> ids = new ArrayList<>();
    for (CustomerMedicine row : rows) {
      ids.add(row.getId());
      clocks.put(row.getId(), new ArrayList<>());
    }
    for (CustomerMedicineTime time : times.findByMedicineIdIn(ids)) {
      clocks.get(time.getMedicineId()).add(time.getLocalTime());
    }
    for (List<LocalTime> clockTimes : clocks.values()) {
      clockTimes.sort(LocalTime::compareTo);
    }
    return clocks;
  }

  private void replaceTimes(UUID medicineId, List<LocalTime> clockTimes) {
    times.deleteForMedicine(medicineId);
    for (LocalTime time : clockTimes) {
      times.save(CustomerMedicineTime.create(medicineId, time));
    }
  }

  private UUID filter(UUID accountId, String raw) {
    UUID id = check(() -> CareRequests.memberFilter(raw));
    if (id == null) {
      return null;
    }
    requireMember(accountId, id);
    return id;
  }

  private FamilyMember requireMember(UUID accountId, UUID id) {
    return members
        .findByIdAndAccountId(id, accountId)
        .orElseThrow(() -> ApiException.notFound(MEMBER_MISSING));
  }

  private CustomerMedicine requireMedicine(UUID accountId, UUID id) {
    return medicines
        .findByIdAndAccountId(id, accountId)
        .orElseThrow(() -> ApiException.notFound(MEDICINE_MISSING));
  }

  private Account account() {
    Principal actor = CurrentPrincipal.require();
    if (!CustomerAccess.customer(actor)) {
      throw ApiException.forbidden(CustomerAccess.DENIED);
    }
    return accounts
        .findById(actor.accountId())
        .orElseThrow(() -> ApiException.notFound(ProfileRules.ACCOUNT));
  }

  private static String key(UUID medicineId, LocalDate day, LocalTime time) {
    return medicineId + "|" + day + "|" + time;
  }

  private static BigDecimal shown(BigDecimal number) {
    return new BigDecimal(CareBoard.plain(number));
  }

  private static <T> T check(Supplier<T> call) {
    try {
      return call.get();
    } catch (Invalid invalid) {
      throw ApiException.badRequest(invalid.getMessage());
    }
  }

  private static final class Count {
    private int medicines;
    private int taken;
    private int total;
  }

  public record MemberView(
      UUID id,
      String displayName,
      String relation,
      Integer ageYears,
      String birthday,
      List<String> conditions,
      List<String> allergies,
      String mobile,
      boolean consent,
      int medicineCount,
      int dosesTakenToday,
      int dosesToday) {}

  public record MemberBody(MemberView member) {}

  public record MemberList(String today, List<MemberView> members) {}

  public record DoseView(UUID id, String status) {}

  public record DoseBody(DoseView dose) {}

  public record MedicineView(
      UUID id,
      UUID memberId,
      String productId,
      String name,
      BigDecimal doseAmount,
      String doseUnit,
      String food,
      String weekdays,
      String startsOn,
      String endsOn,
      BigDecimal stockUnits,
      BigDecimal unitsPerDose,
      boolean reminders,
      String note,
      List<String> times,
      int supplyDays) {}

  public record MedicineBody(MedicineView medicine) {}

  public record RefillBody(boolean created) {}

  public record LineView(
      UUID id, String productId, String name, String doseLabel, boolean scheduled, boolean rx) {}

  public record PrescriptionView(UUID id, String source, String issuedOn, List<LineView> lines) {}

  public record PrescriptionBody(PrescriptionView prescription) {}

  public record PrescriptionItem(UUID id, String source, String issuedOn, boolean open) {}

  public record PrescriptionList(List<PrescriptionItem> prescriptions) {}

  public record ScheduledBody(int scheduled) {}
}
