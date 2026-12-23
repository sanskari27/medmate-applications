package in.medmate.pharmacy.application.hospital;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.application.hospital.HospitalSales.Movement;
import in.medmate.pharmacy.domain.hospital.Hospital;
import in.medmate.pharmacy.domain.hospital.HospitalRepayment;
import in.medmate.pharmacy.domain.hospital.HospitalRepaymentCounter;
import in.medmate.pharmacy.domain.hospital.HospitalRules;
import in.medmate.pharmacy.domain.hospital.HospitalRules.Draft;
import in.medmate.pharmacy.domain.hospital.HospitalRules.Repayment;
import in.medmate.pharmacy.domain.identity.AccessPolicy;
import in.medmate.pharmacy.domain.identity.Pharmacy;
import in.medmate.pharmacy.persistence.hospital.HospitalRepaymentCounterRepository;
import in.medmate.pharmacy.persistence.hospital.HospitalRepaymentRepository;
import in.medmate.pharmacy.persistence.hospital.HospitalRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class HospitalService {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final TypeReference<Map<String, Object>> MAP = new TypeReference<>() {};

  private final HospitalRepository hospitals;
  private final HospitalRepaymentRepository repayments;
  private final HospitalRepaymentCounterRepository counters;
  private final PharmacyRepository pharmacies;
  private final HospitalSales sales;
  private final AppClock clock;

  public HospitalService(
      HospitalRepository hospitals,
      HospitalRepaymentRepository repayments,
      HospitalRepaymentCounterRepository counters,
      PharmacyRepository pharmacies,
      HospitalSales sales,
      AppClock clock) {
    this.hospitals = hospitals;
    this.repayments = repayments;
    this.counters = counters;
    this.pharmacies = pharmacies;
    this.sales = sales;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public HospitalList list(String query) {
    UUID pharmacyId = open(HospitalRules.READ, HospitalRules.CANNOT_READ).pharmacyId();
    pharmacy(pharmacyId, false);
    String needle = query == null ? "" : query.trim().toLowerCase();
    List<HospitalRow> rows = new ArrayList<>();
    for (Hospital hospital : hospitals.findByPharmacyIdOrderByNameAsc(pharmacyId)) {
      if (!needle.isEmpty() && !matches(hospital, needle)) {
        continue;
      }
      rows.add(row(hospital));
    }
    return new HospitalList(rows);
  }

  @Transactional(readOnly = true)
  public String export(String query) {
    List<HospitalRules.HospitalCsvRow> rows = new ArrayList<>();
    for (HospitalRow row : list(query).hospitals()) {
      rows.add(
          new HospitalRules.HospitalCsvRow(
              row.name(), row.phone(), row.contactName(), row.outstanding(), row.advance()));
    }
    return HospitalRules.csv(rows);
  }

  @Transactional
  public HospitalBody create(JsonNode body) {
    UUID pharmacyId = open(HospitalRules.CREATE, HospitalRules.CANNOT_CREATE).pharmacyId();
    pharmacy(pharmacyId, true);
    Draft draft = check(() -> HospitalRules.draft(object(body)));
    Hospital hospital = Hospital.open(pharmacyId, draft, clock.instant());
    try {
      hospitals.saveAndFlush(hospital);
    } catch (DataIntegrityViolationException exception) {
      throw ApiException.badRequest(HospitalRules.PHONE_USED);
    }
    return new HospitalBody(row(hospital));
  }

  @Transactional(readOnly = true)
  public HospitalDetailBody get(UUID id) {
    UUID pharmacyId = open(HospitalRules.READ, HospitalRules.CANNOT_READ).pharmacyId();
    pharmacy(pharmacyId, false);
    Hospital hospital = require(pharmacyId, id);
    List<Txn> transactions = new ArrayList<>();
    for (Movement movement : sales.movements(pharmacyId, id)) {
      transactions.add(
          new Txn(
              movement.kind(),
              movement.number(),
              movement.billNumber(),
              HospitalRules.money(movement.amount()),
              null,
              null,
              movement.at()));
    }
    for (HospitalRepayment repayment :
        repayments.findByPharmacyIdAndHospitalIdOrderByRecordedAtDesc(pharmacyId, id)) {
      transactions.add(
          new Txn(
              "repayment",
              repayment.getCode(),
              null,
              HospitalRules.money(repayment.getAmount()),
              repayment.getMode(),
              repayment.getNote(),
              repayment.getRecordedAt()));
    }
    transactions.sort(
        Comparator.comparing(Txn::at)
            .reversed()
            .thenComparing(Txn::number, Comparator.reverseOrder()));
    return new HospitalDetailBody(row(hospital), transactions);
  }

  @Transactional
  public HospitalBody patch(UUID id, JsonNode body) {
    UUID pharmacyId = open(HospitalRules.UPDATE, HospitalRules.CANNOT_UPDATE).pharmacyId();
    pharmacy(pharmacyId, true);
    Hospital hospital = require(pharmacyId, id);
    Draft draft = check(() -> HospitalRules.draft(object(body)));
    hospital.rename(draft);
    try {
      hospitals.saveAndFlush(hospital);
    } catch (DataIntegrityViolationException exception) {
      throw ApiException.badRequest(HospitalRules.PHONE_USED);
    }
    return new HospitalBody(row(hospital));
  }

  @Transactional
  public RepaymentBody repay(UUID id, String idempotencyKey, JsonNode body) {
    Principal actor = open(HospitalRules.UPDATE, HospitalRules.CANNOT_UPDATE);
    UUID pharmacyId = actor.pharmacyId();
    pharmacy(pharmacyId, true);
    String key = check(() -> HospitalRules.idempotency(idempotencyKey));
    Optional<HospitalRepayment> existing =
        repayments.findByPharmacyIdAndHospitalIdAndIdempotencyKey(pharmacyId, id, key);
    Hospital hospital = require(pharmacyId, id);
    if (existing.isPresent()) {
      return repaymentBody(existing.get(), hospital);
    }
    Repayment draft = check(() -> HospitalRules.repayment(repaymentFields(body)));
    HospitalRepaymentCounter counter =
        counters.lock(pharmacyId).orElseGet(() -> HospitalRepaymentCounter.open(pharmacyId));
    int seq = counter.issue();
    counters.saveAndFlush(counter);
    HospitalRepayment row =
        HospitalRepayment.create(
            pharmacyId,
            id,
            HospitalRules.repaymentCode(seq),
            draft,
            key,
            actor.accountId(),
            clock.instant());
    try {
      repayments.saveAndFlush(row);
    } catch (DataIntegrityViolationException exception) {
      Optional<HospitalRepayment> raced =
          repayments.findByPharmacyIdAndHospitalIdAndIdempotencyKey(pharmacyId, id, key);
      if (raced.isEmpty()) {
        throw exception;
      }
      return repaymentBody(raced.get(), hospital);
    }
    hospital.addRepaid(draft.amount());
    hospitals.save(hospital);
    return repaymentBody(row, hospital);
  }

  public Buyer buyer(UUID pharmacyId, UUID id) {
    Hospital hospital = require(pharmacyId, id);
    return new Buyer(
        hospital.getId(), hospital.getName(), hospital.getPhone(), hospital.getGstin());
  }

  public void recordSale(UUID pharmacyId, UUID hospitalId, BigDecimal payable) {
    Hospital hospital = require(pharmacyId, hospitalId);
    hospital.addGiven(payable);
    hospitals.save(hospital);
  }

  public void recordReturn(UUID pharmacyId, UUID hospitalId, BigDecimal amount) {
    Hospital hospital = require(pharmacyId, hospitalId);
    hospital.addReturned(amount);
    hospitals.save(hospital);
  }

  public record Buyer(UUID id, String name, String phone, String gstin) {}

  public record HospitalRow(
      UUID id,
      String name,
      String phone,
      String contactName,
      String outstanding,
      String advance,
      String gstin) {}

  public record HospitalList(List<HospitalRow> hospitals) {}

  public record HospitalBody(HospitalRow hospital) {}

  public record Txn(
      String kind,
      String number,
      String billNumber,
      String amount,
      String mode,
      String note,
      Instant at) {}

  public record HospitalDetailBody(HospitalRow hospital, List<Txn> transactions) {}

  public record RepaymentView(
      String code,
      String amount,
      String mode,
      String note,
      Instant recordedAt,
      String outstanding,
      String advance) {}

  public record RepaymentBody(RepaymentView repayment) {}

  private static HospitalRow row(Hospital hospital) {
    return new HospitalRow(
        hospital.getId(),
        hospital.getName(),
        hospital.getPhone(),
        hospital.getContactName(),
        HospitalRules.money(hospital.outstanding()),
        HospitalRules.money(hospital.advance()),
        hospital.getGstin());
  }

  private static RepaymentBody repaymentBody(HospitalRepayment repayment, Hospital hospital) {
    return new RepaymentBody(
        new RepaymentView(
            repayment.getCode(),
            HospitalRules.money(repayment.getAmount()),
            repayment.getMode(),
            repayment.getNote(),
            repayment.getRecordedAt(),
            HospitalRules.money(hospital.outstanding()),
            HospitalRules.money(hospital.advance())));
  }

  private static boolean matches(Hospital hospital, String needle) {
    return hospital.getName().toLowerCase().contains(needle)
        || hospital.getPhone().contains(needle)
        || hospital.getContactName().toLowerCase().contains(needle);
  }

  private Hospital require(UUID pharmacyId, UUID id) {
    if (id == null) {
      throw ApiException.notFound(HospitalRules.NOT_FOUND);
    }
    return hospitals
        .findByPharmacyIdAndId(pharmacyId, id)
        .orElseThrow(() -> ApiException.notFound(HospitalRules.NOT_FOUND));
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
      throw ApiException.notFound(HospitalRules.PHARMACY_MISSING);
    }
  }

  private Map<String, Object> repaymentFields(JsonNode body) {
    Map<String, Object> fields = object(body);
    JsonNode amount = body.get("amount");
    if (amount != null && amount.isNumber()) {
      fields.put("amount", amount.decimalValue().toPlainString());
    }
    return fields;
  }

  private static Map<String, Object> object(JsonNode body) {
    if (body == null || !body.isObject()) {
      throw ApiException.badRequest(HospitalRules.PROFILE);
    }
    return JSON.convertValue(body, MAP);
  }

  private static <T> T check(Supplier<T> call) {
    try {
      return call.get();
    } catch (HospitalRules.Invalid invalid) {
      throw ApiException.badRequest(invalid.getMessage());
    }
  }
}
