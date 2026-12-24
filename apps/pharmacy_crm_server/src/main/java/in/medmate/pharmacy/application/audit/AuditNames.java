package in.medmate.pharmacy.application.audit;

import in.medmate.pharmacy.domain.audit.AuditFields;
import in.medmate.pharmacy.domain.audit.StaffAuditRow;
import in.medmate.pharmacy.persistence.catalog.DrugRepository;
import in.medmate.pharmacy.persistence.catalog.FmcgRepository;
import in.medmate.pharmacy.persistence.coupons.CouponRepository;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.persistence.riders.RiderProfileRepository;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.TransactionException;

/**
 * Names for the ids in the log, as the records are called today. The log itself stores ids only, so
 * a person who was erased has no name here either.
 */
@Component
public class AuditNames {

  private static final Logger log = LoggerFactory.getLogger(AuditNames.class);

  private final AccountRepository accounts;
  private final RiderProfileRepository riders;
  private final PharmacyRepository pharmacies;
  private final CouponRepository coupons;
  private final DrugRepository drugs;
  private final FmcgRepository fmcg;

  AuditNames(
      AccountRepository accounts,
      RiderProfileRepository riders,
      PharmacyRepository pharmacies,
      CouponRepository coupons,
      DrugRepository drugs,
      FmcgRepository fmcg) {
    this.accounts = accounts;
    this.riders = riders;
    this.pharmacies = pharmacies;
    this.coupons = coupons;
    this.drugs = drugs;
    this.fmcg = fmcg;
  }

  /** By the id of the account. A rider keeps the name in the rider profile. */
  public Map<UUID, String> accounts(Collection<UUID> ids) {
    Map<UUID, String> names = new HashMap<>();
    accounts.findAllById(ids).forEach(row -> names.put(row.getId(), row.getDisplayName()));
    riders.findAllById(ids).forEach(row -> names.put(row.getAccountId(), row.getName()));
    return names;
  }

  public Map<UUID, String> pharmacies(Collection<UUID> ids) {
    Map<UUID, String> names = new HashMap<>();
    pharmacies.findAllById(ids).forEach(row -> names.put(row.getId(), row.getName()));
    return names;
  }

  /** By the id of the record. Orders, payouts and records about health have no name. */
  Map<String, String> records(List<StaffAuditRow> rows) {
    Map<String, String> names = new HashMap<>();
    Set<UUID> people = uuids(rows, "staff");
    people.addAll(uuids(rows, "rider"));
    accounts(people).forEach((id, name) -> names.put(id.toString(), name));
    pharmacies(names, uuids(rows, "pharmacy"));
    coupons
        .findAllById(uuids(rows, "coupon"))
        .forEach(row -> names.put(row.getId().toString(), row.getCode()));
    products(names, ids(rows, AuditFields.PRODUCT));
    return names;
  }

  /** For the accounts and pharmacies that the stored values of one row name. */
  Map<String, String> values(StaffAuditRow row) {
    Set<UUID> ids = new LinkedHashSet<>();
    collect(row.getBeforeValues(), ids);
    collect(row.getAfterValues(), ids);
    Map<String, String> names = new HashMap<>();
    accounts(ids).forEach((id, name) -> names.put(id.toString(), name));
    pharmacies(names, ids);
    return names;
  }

  private void pharmacies(Map<String, String> names, Set<UUID> ids) {
    pharmacies(ids).forEach((id, name) -> names.put(id.toString(), name));
  }

  /** The catalogue is another database. The log stays readable when that one is down. */
  private void products(Map<String, String> names, Set<String> ids) {
    if (ids.isEmpty()) {
      return;
    }
    try {
      drugs
          .findByProductIdIn(ids)
          .forEach(
              row ->
                  names.put(row.getProductId(), first(row.getDisplayName(), row.getProductName())));
      fmcg.findByProductIdIn(ids)
          .forEach(
              row ->
                  names.put(row.getProductId(), first(row.getDisplayName(), row.getProductName())));
    } catch (DataAccessException | TransactionException exception) {
      log.warn("Product names could not be read", exception);
    }
  }

  private static String first(String shown, String name) {
    return shown == null ? name : shown;
  }

  private static Set<String> ids(List<StaffAuditRow> rows, String type) {
    Set<String> ids = new LinkedHashSet<>();
    for (StaffAuditRow row : rows) {
      if (type.equals(row.getRecordType())) {
        ids.add(row.getRecordId());
      }
    }
    return ids;
  }

  private static Set<UUID> uuids(List<StaffAuditRow> rows, String type) {
    Set<UUID> ids = new LinkedHashSet<>();
    ids(rows, type).stream().map(AuditNames::uuid).filter(Objects::nonNull).forEach(ids::add);
    return ids;
  }

  private static void collect(Object value, Set<UUID> ids) {
    if (value instanceof Map<?, ?> fields) {
      fields.values().forEach(part -> collect(part, ids));
    } else if (value instanceof Collection<?> parts) {
      parts.forEach(part -> collect(part, ids));
    } else if (value instanceof String text && uuid(text) != null) {
      ids.add(uuid(text));
    }
  }

  private static UUID uuid(String text) {
    try {
      return text.length() == 36 ? UUID.fromString(text) : null;
    } catch (IllegalArgumentException exception) {
      return null;
    }
  }
}
