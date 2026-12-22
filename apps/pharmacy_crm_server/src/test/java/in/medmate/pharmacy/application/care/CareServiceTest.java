package in.medmate.pharmacy.application.care;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.DrugPublic;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.FmcgPublic;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.PublicProducts;
import in.medmate.pharmacy.application.catalog.CatalogProductService;
import in.medmate.pharmacy.application.crm.PatientService;
import in.medmate.pharmacy.application.customer.CustomerProfileService;
import in.medmate.pharmacy.application.notifications.ports.Notices;
import in.medmate.pharmacy.domain.care.CareBoard;
import in.medmate.pharmacy.domain.care.CareReminder;
import in.medmate.pharmacy.domain.care.CareRequests;
import in.medmate.pharmacy.domain.care.CustomerDose;
import in.medmate.pharmacy.domain.care.CustomerMedicine;
import in.medmate.pharmacy.domain.care.CustomerMedicineTime;
import in.medmate.pharmacy.domain.care.CustomerPrescription;
import in.medmate.pharmacy.domain.care.CustomerPrescriptionLine;
import in.medmate.pharmacy.domain.care.FamilyMember;
import in.medmate.pharmacy.domain.customer.CustomerAccess;
import in.medmate.pharmacy.domain.customer.ProfileRules;
import in.medmate.pharmacy.domain.identity.Account;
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
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

class CareServiceTest {

  private static final Instant NOW = Instant.parse("2026-12-08T04:30:00Z");
  private static final LocalDate TODAY = LocalDate.of(2026, 12, 8);
  private static final ObjectMapper JSON = new ObjectMapper();

  private final AccountRepository accounts = mock(AccountRepository.class);
  private final CustomerProfileService profiles = mock(CustomerProfileService.class);
  private final PatientService patients = mock(PatientService.class);
  private final CatalogProductService catalog = mock(CatalogProductService.class);
  private final FamilyMemberRepository members = mock(FamilyMemberRepository.class);
  private final CustomerPrescriptionRepository prescriptions =
      mock(CustomerPrescriptionRepository.class);
  private final CustomerPrescriptionLineRepository lines =
      mock(CustomerPrescriptionLineRepository.class);
  private final CustomerMedicineRepository medicines = mock(CustomerMedicineRepository.class);
  private final CustomerMedicineTimeRepository times = mock(CustomerMedicineTimeRepository.class);
  private final CustomerDoseRepository doses = mock(CustomerDoseRepository.class);
  private final CareReminderRepository reminders = mock(CareReminderRepository.class);
  private final Notices notices = mock(Notices.class);
  private final AppClock clock = new AppClock(Clock.fixed(NOW, ZoneId.of("Asia/Kolkata")));
  private final CareService service =
      new CareService(
          accounts,
          profiles,
          patients,
          catalog,
          members,
          prescriptions,
          lines,
          medicines,
          times,
          doses,
          reminders,
          notices,
          clock);

  private final UUID accountId = UUID.randomUUID();
  private final Account account =
      new Account(accountId, "+919800011122", "customer", "Asha Rao", NOW);
  private final List<FamilyMember> memberRows = new ArrayList<>();
  private final List<CustomerMedicine> medicineRows = new ArrayList<>();
  private final Map<UUID, List<CustomerMedicineTime>> timeRows = new HashMap<>();
  private final List<CustomerDose> doseRows = new ArrayList<>();
  private final List<CareReminder> reminderRows = new ArrayList<>();
  private final List<CustomerPrescription> prescriptionRows = new ArrayList<>();
  private final List<CustomerPrescriptionLine> lineRows = new ArrayList<>();

  @BeforeEach
  void setUp() {
    when(accounts.findById(accountId)).thenReturn(Optional.of(account));
    when(members.findByAccountId(any())).thenAnswer(invocation -> List.copyOf(memberRows));
    when(members.findByAccountIdAndRelation(any(), any()))
        .thenAnswer(
            invocation ->
                memberRows.stream()
                    .filter(row -> row.getRelation().equals(invocation.getArgument(1)))
                    .findFirst());
    when(members.findByIdAndAccountId(any(), any()))
        .thenAnswer(
            invocation ->
                memberRows.stream()
                    .filter(row -> row.getId().equals(invocation.getArgument(0)))
                    .findFirst());
    when(members.save(any())).thenAnswer(this::keepMember);
    when(members.saveAndFlush(any())).thenAnswer(this::keepMember);
    when(medicines.findByAccountIdAndCompletedAtIsNull(any()))
        .thenAnswer(
            invocation ->
                medicineRows.stream().filter(row -> row.getCompletedAt() == null).toList());
    when(medicines.findByIdAndAccountId(any(), any()))
        .thenAnswer(invocation -> medicine(invocation.getArgument(0)));
    when(medicines.lock(any(), any()))
        .thenAnswer(invocation -> medicine(invocation.getArgument(0)));
    when(medicines.save(any())).thenAnswer(this::keepMedicine);
    when(medicines.saveAndFlush(any())).thenAnswer(this::keepMedicine);
    when(medicines.complete(any(), any(), any(), any())).thenReturn(1);
    when(times.findByMedicineIdIn(any()))
        .thenAnswer(
            invocation -> {
              Collection<UUID> ids = invocation.getArgument(0);
              List<CustomerMedicineTime> found = new ArrayList<>();
              for (UUID id : ids) {
                found.addAll(timeRows.getOrDefault(id, List.of()));
              }
              return found;
            });
    when(times.save(any()))
        .thenAnswer(
            invocation -> {
              CustomerMedicineTime row = invocation.getArgument(0);
              timeRows.computeIfAbsent(row.getMedicineId(), id -> new ArrayList<>()).add(row);
              return row;
            });
    doAnswer(
            invocation -> {
              timeRows.remove(invocation.getArgument(0));
              return null;
            })
        .when(times)
        .deleteForMedicine(any());
    when(doses.save(any()))
        .thenAnswer(
            invocation -> {
              doseRows.add(invocation.getArgument(0));
              return invocation.getArgument(0);
            });
    when(doses.insertPending(any(), any(), any(), any(), any(), any())).thenAnswer(this::keepDose);
    when(doses.findByMedicineIdAndScheduledOnAndScheduledAt(any(), any(), any()))
        .thenAnswer(
            invocation ->
                doseRows.stream()
                    .filter(
                        row ->
                            row.getMedicineId().equals(invocation.getArgument(0))
                                && row.getScheduledOn().equals(invocation.getArgument(1))
                                && row.getScheduledAt().equals(invocation.getArgument(2)))
                    .findFirst());
    when(doses.findByAccountIdAndScheduledOnBetween(any(), any(), any()))
        .thenAnswer(invocation -> List.copyOf(doseRows));
    when(doses.findByAccountIdAndScheduledOn(any(), any()))
        .thenAnswer(
            invocation ->
                doseRows.stream()
                    .filter(row -> invocation.getArgument(1).equals(row.getScheduledOn()))
                    .toList());
    when(doses.findByIdAndAccountId(any(), any()))
        .thenAnswer(
            invocation ->
                doseRows.stream()
                    .filter(row -> row.getId().equals(invocation.getArgument(0)))
                    .findFirst());
    when(doses.changeStatus(any(), any(), any(), any(), any(), any())).thenReturn(1);
    when(reminders.save(any()))
        .thenAnswer(
            invocation -> {
              reminderRows.add(invocation.getArgument(0));
              return invocation.getArgument(0);
            });
    when(reminders.insertIgnore(any(), any(), any(), any())).thenAnswer(this::keepReminder);
    when(reminders.findByDoseId(any()))
        .thenAnswer(
            invocation ->
                reminderRows.stream()
                    .filter(row -> row.getDoseId().equals(invocation.getArgument(0)))
                    .findFirst());
    when(reminders.existsByDoseId(any()))
        .thenAnswer(
            invocation ->
                reminderRows.stream()
                    .anyMatch(row -> row.getDoseId().equals(invocation.getArgument(0))));
    when(prescriptions.save(any())).thenAnswer(this::keepPrescription);
    when(prescriptions.findByAccountIdOrderByIssuedOnDescCreatedAtDescIdDesc(any()))
        .thenAnswer(invocation -> List.copyOf(prescriptionRows));
    when(prescriptions.findByIdAndAccountId(any(), any()))
        .thenAnswer(
            invocation ->
                prescriptionRows.stream()
                    .filter(row -> row.getId().equals(invocation.getArgument(0)))
                    .findFirst());
    when(lines.save(any()))
        .thenAnswer(
            invocation -> {
              lineRows.add(invocation.getArgument(0));
              return invocation.getArgument(0);
            });
    when(lines.findById(any()))
        .thenAnswer(
            invocation ->
                lineRows.stream()
                    .filter(row -> row.getId().equals(invocation.getArgument(0)))
                    .findFirst());
    when(lines.findByPrescriptionIdIn(any()))
        .thenAnswer(
            invocation -> {
              Collection<UUID> ids = invocation.getArgument(0);
              return lineRows.stream()
                  .filter(row -> ids.contains(row.getPrescriptionId()))
                  .toList();
            });
    when(lines.findByPrescriptionIdOrderByNameAscIdAsc(any()))
        .thenAnswer(
            invocation ->
                lineRows.stream()
                    .filter(row -> row.getPrescriptionId().equals(invocation.getArgument(0)))
                    .toList());
    when(lines.claim(any(), any())).thenReturn(1);
    customer();
    new CareViews();
  }

  @AfterEach
  void tearDown() {
    CurrentPrincipal.clear();
  }

  @Test
  void onlyACustomerWithAnAccountCanOpenTheCabinet() {
    CurrentPrincipal.clear();
    assertThatThrownBy(() -> service.listMembers()).isInstanceOf(ApiException.class);
    CurrentPrincipal.set(
        new Principal(
            accountId, AccountKind.PHARMACY_OWNER, null, false, false, null, List.of(), List.of()));
    assertThatThrownBy(() -> service.listMembers())
        .isInstanceOf(ApiException.class)
        .hasMessage(CustomerAccess.DENIED);
    CurrentPrincipal.set(
        new Principal(
            accountId, AccountKind.CUSTOMER, null, true, false, null, List.of(), List.of()));
    assertThatThrownBy(() -> service.listMembers()).hasMessage(CustomerAccess.DENIED);
    customer();
    when(accounts.findById(accountId)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.listMembers()).hasMessage(ProfileRules.ACCOUNT);
  }

  @Test
  void familyKeepsOneSelfAndCountsToday() throws Exception {
    assertThat(service.board(null, null).medicines()).isEmpty();
    var listed = service.listMembers();
    assertThat(listed.today()).isEqualTo("2026-12-08");
    assertThat(listed.members()).hasSize(1);
    assertThat(listed.members().get(0).relation()).isEqualTo("self");
    assertThat(listed.members().get(0).displayName()).isEqualTo("Asha Rao");
    assertThat(service.listMembers().members()).hasSize(1);
    var created =
        service.createMember(
            JSON.readTree(
                """
                {"displayName":"Parent","relation":"mother","birthday":"1964-01-02","conditions":["diabetes"],"allergies":[],"mobile":"9000000001","consent":true}
                """));
    assertThat(created.member().ageYears()).isEqualTo(62);
    assertThat(created.member().medicineCount()).isZero();
    assertThat(service.member(created.member().id()).member().birthday()).isEqualTo("1964-01-02");
    var updated =
        service.updateMember(
            created.member().id(), JSON.readTree("{\"conditions\":[\"thyroid\"]}"));
    assertThat(updated.member().conditions()).containsExactly("thyroid");
    UUID self = listed.members().get(0).id();
    var tablet = service.createMedicine(JSON.readTree(medicine(self, true)));
    service.createMedicine(JSON.readTree(medicine(created.member().id(), false)));
    doseRows.add(
        CustomerDose.existing(
            accountId,
            tablet.medicine().id(),
            self,
            TODAY,
            LocalTime.of(8, 0),
            "taken",
            BigDecimal.ONE));
    doseRows.add(
        CustomerDose.pending(accountId, UUID.randomUUID(), self, TODAY, LocalTime.of(9, 0)));
    assertThat(service.listMembers().members().get(0).medicineCount()).isEqualTo(1);
    assertThat(service.listMembers().members().get(0).dosesTakenToday()).isEqualTo(1);
    assertThat(service.board(self.toString(), null).medicines()).hasSize(1);
    assertThat(service.listMembers().members())
        .extracting(row -> row.relation())
        .containsExactly("self", "mother");
    assertThatThrownBy(() -> service.member(UUID.randomUUID()))
        .hasMessage("Family member was not found");
    assertThatThrownBy(() -> service.createMember(JSON.readTree("{}")))
        .hasMessage(CareRequests.RELATION);
  }

  @Test
  void aRacingSelfInsertReadsTheRowThatWon() {
    FamilyMember winner = FamilyMember.self(accountId, "Asha Rao", NOW);
    memberRows.add(winner);
    when(members.findByAccountIdAndRelation(any(), any()))
        .thenReturn(Optional.empty())
        .thenReturn(Optional.of(winner));
    when(members.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("self"));
    assertThat(service.listMembers().members().get(0).displayName()).isEqualTo("Asha Rao");
    when(members.findByAccountIdAndRelation(any(), any())).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.listMembers())
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void aRacingDoseInsertReadsTheRowThatWon() throws Exception {
    UUID self = service.listMembers().members().get(0).id();
    var tablet = service.createMedicine(JSON.readTree(medicine(self, true)));
    CustomerDose winner =
        CustomerDose.pending(accountId, tablet.medicine().id(), self, TODAY, LocalTime.of(8, 0));
    reminderRows.add(CareReminder.queue(accountId, winner.getId(), NOW));
    doAnswer(invocation -> List.of())
        .doAnswer(invocation -> List.copyOf(doseRows))
        .when(doses)
        .findByAccountIdAndScheduledOnBetween(any(), any(), any());
    doAnswer(
            invocation -> {
              doseRows.add(winner);
              return 0;
            })
        .when(doses)
        .insertPending(any(), any(), any(), any(), any(), any());
    doAnswer(invocation -> Optional.of(winner))
        .when(doses)
        .findByMedicineIdAndScheduledOnAndScheduledAt(any(), any(), any());
    doAnswer(invocation -> true).when(reminders).existsByDoseId(any());
    var board = service.board(null, null);
    assertThat(board.groups().get(0).doses().get(0).id()).isEqualTo(winner.getId());
    assertThat(doseRows).containsExactly(winner);
    assertThat(reminderRows).hasSize(1);
  }

  @Test
  void aRacingReminderInsertKeepsTheRowThatWon() throws Exception {
    UUID self = service.listMembers().members().get(0).id();
    service.createMedicine(JSON.readTree(medicine(self, true)));
    doAnswer(invocation -> false).when(reminders).existsByDoseId(any());
    doAnswer(invocation -> 0).when(reminders).insertIgnore(any(), any(), any(), any());
    assertThat(service.board(null, null).medicines()).hasSize(1);
    assertThat(doseRows).hasSize(1);
    assertThat(reminderRows).isEmpty();
  }

  @Test
  void anAcceptedReminderIsMarkedSent() throws Exception {
    when(notices.send(any())).thenReturn(true);
    UUID self = service.listMembers().members().get(0).id();
    service.createMedicine(JSON.readTree(medicine(self, true)));
    service.board(null, null);
    assertThat(reminderRows).hasSize(1);
    assertThat(reminderRows.get(0).getSentAt()).isEqualTo(NOW);
  }

  @Test
  void openingTheBoardInsertsDosesAndAReminder() throws Exception {
    UUID self = service.listMembers().members().get(0).id();
    service.createMedicine(JSON.readTree(medicine(self, true)));
    service.createMedicine(JSON.readTree(medicine(self, false)));
    doseRows.add(
        CustomerDose.pending(accountId, UUID.randomUUID(), self, TODAY, LocalTime.of(8, 0)));
    var board = service.board(null, null);
    assertThat(board.week()).hasSize(7);
    assertThat(board.medicines()).hasSize(2);
    assertThat(doseRows).hasSize(3);
    assertThat(reminderRows).hasSize(1);
    assertThat(reminderRows.get(0).getSentAt()).isNull();
    assertThat(reminderRows.get(0).getRunAt())
        .isEqualTo(CareBoard.runAt(TODAY, LocalTime.of(8, 0)));
    assertThat(reminderRows.get(0).getDoseId()).isNotNull();
    service.board("  ", "2026-12-08");
    assertThat(reminderRows).hasSize(1);
    reminderRows.clear();
    service.board(self.toString(), null);
    assertThat(reminderRows).hasSize(1);
    assertThatThrownBy(() -> service.board("nope", null)).hasMessage(CareRequests.BOARD_WHO);
    assertThatThrownBy(() -> service.board(UUID.randomUUID().toString(), null))
        .hasMessage("Family member was not found");
    assertThatThrownBy(() -> service.board(null, "2026-12-01"))
        .hasMessage("Choose a day from this week");
  }

  @Test
  void markingTakenSubtractsOnceAndUndoPutsTheSameAmountBack() {
    CustomerMedicine medicine =
        CustomerMedicine.create(
            accountId,
            UUID.randomUUID(),
            null,
            null,
            "Tablet",
            new BigDecimal("5"),
            "tablet",
            "after",
            "1111111",
            TODAY,
            null,
            new BigDecimal("2"),
            true,
            null,
            NOW);
    medicineRows.add(medicine);
    CustomerDose dose =
        CustomerDose.pending(
            accountId, medicine.getId(), medicine.getMemberId(), TODAY, LocalTime.of(8, 0));
    doseRows.add(dose);
    assertThat(service.mark(dose.getId(), "taken").dose().status()).isEqualTo("taken");
    assertThat(medicine.getStockUnits()).isEqualByComparingTo("0");
    when(doses.changeStatus(any(), any(), any(), any(), any(), any())).thenReturn(0);
    assertThatThrownBy(() -> service.mark(dose.getId(), "taken"))
        .hasMessage("This dose cannot be changed");
    assertThat(medicine.getStockUnits()).isEqualByComparingTo("0");

    CustomerDose taken =
        CustomerDose.existing(
            accountId,
            medicine.getId(),
            medicine.getMemberId(),
            TODAY,
            LocalTime.of(20, 0),
            "taken",
            new BigDecimal("2"));
    doseRows.add(taken);
    when(doses.changeStatus(any(), any(), any(), any(), any(), any())).thenReturn(1);
    medicine.addStock(new BigDecimal("0"), NOW);
    assertThat(service.mark(taken.getId(), "pending").dose().status()).isEqualTo("pending");
    assertThat(medicine.getStockUnits()).isEqualByComparingTo("2");

    CustomerDose pending =
        CustomerDose.pending(
            accountId, medicine.getId(), medicine.getMemberId(), TODAY, LocalTime.of(9, 0));
    doseRows.add(pending);
    BigDecimal before = medicine.getStockUnits();
    assertThat(service.mark(pending.getId(), "skipped").dose().status()).isEqualTo("skipped");
    assertThat(medicine.getStockUnits()).isEqualByComparingTo(before);
    CustomerDose skipped =
        CustomerDose.existing(
            accountId,
            medicine.getId(),
            medicine.getMemberId(),
            TODAY,
            LocalTime.of(10, 0),
            "skipped",
            null);
    doseRows.add(skipped);
    service.mark(skipped.getId(), "pending");
    assertThat(medicine.getStockUnits()).isEqualByComparingTo(before);
    assertThatThrownBy(() -> service.mark(taken.getId(), "skipped"))
        .hasMessage("This dose cannot be changed");
    assertThatThrownBy(() -> service.mark(UUID.randomUUID(), "taken"))
        .hasMessage("Dose was not found");
    when(medicines.lock(medicine.getId(), accountId)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.mark(pending.getId(), "taken"))
        .hasMessage("Medicine was not found");
  }

  @Test
  void aTakenDoseThatRemovesNothingDoesNotSaveStock() {
    CustomerMedicine medicine =
        CustomerMedicine.create(
            accountId,
            UUID.randomUUID(),
            null,
            null,
            "Tablet",
            BigDecimal.ONE,
            "tablet",
            "after",
            "1111111",
            TODAY,
            TODAY,
            BigDecimal.ZERO,
            false,
            "note",
            NOW);
    medicineRows.add(medicine);
    timeRows.put(
        medicine.getId(),
        List.of(CustomerMedicineTime.create(medicine.getId(), LocalTime.of(8, 0))));
    CustomerDose dose =
        CustomerDose.pending(
            accountId, medicine.getId(), medicine.getMemberId(), TODAY, LocalTime.of(8, 0));
    doseRows.add(dose);
    service.mark(dose.getId(), "taken");
    verify(medicines, never()).save(any());
    assertThat(service.medicine(medicine.getId()).medicine().endsOn()).isEqualTo("2026-12-08");
    assertThat(service.medicine(medicine.getId()).medicine().note()).isEqualTo("note");
  }

  @Test
  void medicinesUseTheCatalogAndCanBeCompleted() throws Exception {
    UUID self = service.listMembers().members().get(0).id();
    DrugPublic drug = mock(DrugPublic.class);
    when(drug.productId()).thenReturn("EX");
    when(drug.prescriptionRequired()).thenReturn(true);
    when(catalog.many("EX")).thenReturn(new PublicProducts(List.of(drug), List.of(), List.of()));
    FmcgPublic fmcg = mock(FmcgPublic.class);
    when(catalog.many("FM")).thenReturn(new PublicProducts(List.of(), List.of(fmcg), List.of()));
    when(catalog.many("NO")).thenReturn(new PublicProducts(List.of(), List.of(), List.of("NO")));
    when(catalog.many("DOWN")).thenThrow(ApiException.unavailable("down"));
    var created =
        service.createMedicine(
            JSON.readTree(
                medicine(self, true)
                    .replace("}", ",\"productId\":\"EX\",\"endsOn\":\"2026-12-20\"}")));
    assertThat(created.medicine().productId()).isEqualTo("EX");
    assertThat(created.medicine().endsOn()).isEqualTo("2026-12-20");
    assertThat(created.medicine().supplyDays()).isEqualTo(10);
    service.createMedicine(
        JSON.readTree(medicine(self, true).replace("}", ",\"productId\":\"FM\"}")));
    assertThatThrownBy(
            () ->
                service.createMedicine(
                    JSON.readTree(medicine(self, true).replace("}", ",\"productId\":\"NO\"}"))))
        .hasMessage("Medicine was not found in the catalogue");
    assertThatThrownBy(
            () ->
                service.createMedicine(
                    JSON.readTree(medicine(self, true).replace("}", ",\"productId\":\"DOWN\"}"))))
        .isInstanceOf(ApiException.class);
    service.updateMedicine(created.medicine().id(), JSON.readTree("{\"name\":\"Only name\"}"));
    var patched =
        service.updateMedicine(
            created.medicine().id(), JSON.readTree("{\"name\":\"Renamed\",\"productId\":\"EX\"}"));
    assertThat(patched.medicine().name()).isEqualTo("Renamed");
    var done = service.complete(created.medicine().id());
    assertThat(done.medicine().reminders()).isFalse();
    assertThat(done.medicine().endsOn()).isEqualTo("2026-12-08");
    assertThatThrownBy(() -> service.updateMedicine(created.medicine().id(), JSON.readTree("{}")))
        .hasMessage("This medicine course is already complete");
    assertThatThrownBy(() -> service.complete(created.medicine().id()))
        .hasMessage("This medicine course is already complete");
    CustomerMedicine open =
        medicineRows.stream().filter(row -> row.getCompletedAt() == null).findFirst().orElseThrow();
    when(medicines.complete(any(), any(), any(), any())).thenReturn(0);
    assertThatThrownBy(() -> service.complete(open.getId()))
        .hasMessage("This medicine course is already complete");
    assertThatThrownBy(() -> service.medicine(UUID.randomUUID()))
        .hasMessage("Medicine was not found");
  }

  @Test
  void refillCreatesACrmRowOnlyWithConsentAndAPatient() {
    CustomerMedicine low =
        CustomerMedicine.create(
            accountId,
            UUID.randomUUID(),
            null,
            null,
            "Tablet",
            BigDecimal.ONE,
            "tablet",
            "after",
            "1111111",
            TODAY,
            null,
            new BigDecimal("4"),
            true,
            null,
            NOW);
    medicineRows.add(low);
    low.markComplete(TODAY, NOW);
    assertThat(service.refill(low.getId()).created()).isFalse();
    CustomerMedicine stocked =
        CustomerMedicine.create(
            accountId,
            UUID.randomUUID(),
            null,
            null,
            "Stocked",
            BigDecimal.ONE,
            "tablet",
            "after",
            "1111111",
            TODAY,
            null,
            new BigDecimal("8"),
            true,
            null,
            NOW);
    medicineRows.add(stocked);
    timeRows.put(
        stocked.getId(), List.of(CustomerMedicineTime.create(stocked.getId(), LocalTime.of(8, 0))));
    assertThat(service.refill(stocked.getId()).created()).isFalse();
    CustomerMedicine soon =
        CustomerMedicine.create(
            accountId,
            UUID.randomUUID(),
            null,
            null,
            "Soon",
            BigDecimal.ONE,
            "tablet",
            "after",
            "1111111",
            TODAY,
            null,
            new BigDecimal("4"),
            true,
            null,
            NOW);
    medicineRows.add(soon);
    when(profiles.sharesHealth(accountId)).thenReturn(false);
    assertThat(service.refill(soon.getId()).created()).isFalse();
    verify(patients, never()).queueRefill(any(), any());
    when(profiles.sharesHealth(accountId)).thenReturn(true);
    when(patients.queueRefill(any(), any())).thenReturn(0);
    account.setPhone("123");
    assertThat(service.refill(soon.getId()).created()).isFalse();
    account.setPhone("+919800011122");
    when(patients.queueRefill("9800011122", NOW)).thenReturn(1);
    assertThat(service.refill(soon.getId()).created()).isTrue();
  }

  @Test
  void prescriptionsAreWrittenListedAndScheduledOnce() throws Exception {
    assertThat(service.listPrescriptions().prescriptions()).isEmpty();
    DrugPublic drug = mock(DrugPublic.class);
    when(drug.productId()).thenReturn("EX");
    when(drug.prescriptionRequired()).thenReturn(true);
    DrugPublic plain = mock(DrugPublic.class);
    when(plain.productId()).thenReturn("OTC");
    when(plain.prescriptionRequired()).thenReturn(false);
    when(catalog.many("EX")).thenReturn(new PublicProducts(List.of(drug), List.of(), List.of()));
    when(catalog.many("OTC")).thenReturn(new PublicProducts(List.of(plain), List.of(), List.of()));
    when(catalog.many("FM"))
        .thenReturn(new PublicProducts(List.of(), List.of(mock(FmcgPublic.class)), List.of()));
    when(catalog.many("EX,OTC,FM"))
        .thenReturn(
            new PublicProducts(List.of(drug, plain), List.of(mock(FmcgPublic.class)), List.of()));
    var created =
        service.createPrescription(
            JSON.readTree(
                """
                {"source":"Clinic","issuedOn":"2026-12-01","lines":[{"name":"Tablet","doseLabel":"1 tablet","productId":"EX"},{"name":"Cream","doseLabel":"1","productId":"OTC"},{"name":"Soap","doseLabel":"1","productId":"FM"},{"name":"Note","doseLabel":"1"}]}
                """));
    assertThat(created.prescription().lines())
        .extracting(line -> line.rx())
        .containsExactly(true, false, false, false);
    assertThat(service.prescription(created.prescription().id()).prescription().source())
        .isEqualTo("Clinic");
    var closed =
        service.createPrescription(
            JSON.readTree(
                """
                {"source":"Older","issuedOn":"2026-11-01","lines":[{"name":"Old","doseLabel":"1"}]}
                """));
    assertThat(service.listPrescriptions().prescriptions().get(0).open()).isTrue();
    UUID self = service.listMembers().members().get(0).id();
    UUID lineId = created.prescription().lines().get(0).id();
    assertThat(service.schedule(created.prescription().id(), schedule(self, lineId)).scheduled())
        .isEqualTo(1);
    when(lines.claim(any(), any())).thenReturn(0);
    assertThatThrownBy(() -> service.schedule(created.prescription().id(), schedule(self, lineId)))
        .hasMessage("This medicine is already on a schedule");
    when(lines.claim(any(), any())).thenReturn(1);
    doThrow(new DataIntegrityViolationException("line")).when(medicines).saveAndFlush(any());
    assertThatThrownBy(() -> service.schedule(created.prescription().id(), schedule(self, lineId)))
        .hasMessage("This medicine is already on a schedule");
    doAnswer(this::keepMedicine).when(medicines).saveAndFlush(any());
    CustomerPrescriptionLine other =
        CustomerPrescriptionLine.create(closed.prescription().id(), null, "Old", "1");
    lineRows.add(other);
    assertThatThrownBy(
            () -> service.schedule(created.prescription().id(), schedule(self, other.getId())))
        .hasMessage("Prescription was not found");
    assertThatThrownBy(
            () -> service.schedule(created.prescription().id(), schedule(self, UUID.randomUUID())))
        .hasMessage("Prescription was not found");
    assertThatThrownBy(() -> service.prescription(UUID.randomUUID()))
        .hasMessage("Prescription was not found");
    assertThatThrownBy(() -> service.schedule(UUID.randomUUID(), schedule(self, lineId)))
        .hasMessage("Prescription was not found");
    assertThat(service.board(null, null).prescriptionId()).isNotNull();
    for (CustomerPrescriptionLine line : lineRows) {
      line.markScheduled();
    }
    assertThat(service.board(null, null).prescriptionId()).isNull();
  }

  private Object keepMember(org.mockito.invocation.InvocationOnMock invocation) {
    FamilyMember row = invocation.getArgument(0);
    if (row == null) {
      return null;
    }
    memberRows.removeIf(existing -> existing.getId().equals(row.getId()));
    memberRows.add(row);
    return row;
  }

  private Object keepMedicine(org.mockito.invocation.InvocationOnMock invocation) {
    CustomerMedicine row = invocation.getArgument(0);
    if (row == null) {
      return null;
    }
    medicineRows.removeIf(existing -> existing.getId().equals(row.getId()));
    medicineRows.add(row);
    return row;
  }

  private Object keepPrescription(org.mockito.invocation.InvocationOnMock invocation) {
    prescriptionRows.add(0, invocation.getArgument(0));
    return invocation.getArgument(0);
  }

  private int keepDose(org.mockito.invocation.InvocationOnMock invocation) {
    UUID medicineId = invocation.getArgument(2);
    LocalDate day = invocation.getArgument(4);
    LocalTime time = invocation.getArgument(5);
    if (medicineId == null || day == null || time == null) {
      return 0;
    }
    boolean present =
        doseRows.stream()
            .anyMatch(
                row ->
                    row.getMedicineId().equals(medicineId)
                        && row.getScheduledOn().equals(day)
                        && row.getScheduledAt().equals(time));
    if (present) {
      return 0;
    }
    doseRows.add(
        CustomerDose.pending(
            invocation.getArgument(1), medicineId, invocation.getArgument(3), day, time));
    return 1;
  }

  private int keepReminder(org.mockito.invocation.InvocationOnMock invocation) {
    UUID doseId = invocation.getArgument(2);
    if (doseId == null) {
      return 0;
    }
    boolean present = reminderRows.stream().anyMatch(row -> row.getDoseId().equals(doseId));
    if (present) {
      return 0;
    }
    reminderRows.add(
        CareReminder.queue(invocation.getArgument(1), doseId, invocation.getArgument(3)));
    return 1;
  }

  private Optional<CustomerMedicine> medicine(UUID id) {
    return medicineRows.stream().filter(row -> row.getId().equals(id)).findFirst();
  }

  private void customer() {
    CurrentPrincipal.set(
        new Principal(
            accountId, AccountKind.CUSTOMER, null, false, false, null, List.of(), List.of()));
  }

  private static String medicine(UUID memberId, boolean reminders) {
    return """
        {"memberId":"%s","name":"Tablet","doseAmount":1,"doseUnit":"tablet","food":"after","weekdays":"1111111","startsOn":"2026-12-08","stockUnits":10,"reminders":%s,"times":["08:00"]}
        """
        .formatted(memberId, reminders);
  }

  private static com.fasterxml.jackson.databind.JsonNode schedule(UUID memberId, UUID lineId)
      throws Exception {
    return JSON.readTree(
        """
        {"memberId":"%s","lines":[{"lineId":"%s","doseAmount":1,"doseUnit":"tablet","food":"after","weekdays":"1111111","days":5,"stockUnits":5,"times":["08:00"]}]}
        """
            .formatted(memberId, lineId));
  }
}
