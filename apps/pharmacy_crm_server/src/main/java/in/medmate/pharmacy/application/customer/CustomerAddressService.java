package in.medmate.pharmacy.application.customer;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.domain.customer.AddressRules;
import in.medmate.pharmacy.domain.customer.AddressRules.Draft;
import in.medmate.pharmacy.domain.customer.AddressRules.Mark;
import in.medmate.pharmacy.domain.customer.CustomerAccess;
import in.medmate.pharmacy.domain.customer.DeliveryAddress;
import in.medmate.pharmacy.persistence.customer.DeliveryAddressRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CustomerAddressService {

  private final DeliveryAddressRepository addresses;
  private final AppClock clock;

  public CustomerAddressService(DeliveryAddressRepository addresses, AppClock clock) {
    this.addresses = addresses;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public AddressList list() {
    List<AddressView> views = new ArrayList<>();
    for (DeliveryAddress row : addresses.findByAccountIdOrderByUpdatedAtDescIdDesc(customer())) {
      views.add(view(row));
    }
    return new AddressList(views);
  }

  @Transactional
  public AddressBody create(JsonNode body) {
    UUID accountId = customer();
    if (addresses.countByAccountId(accountId) >= AddressRules.MAX) {
      throw ApiException.conflict(AddressRules.CAP);
    }
    Draft draft =
        CustomerBodies.check(
            () -> AddressRules.prepare(CustomerBodies.fields(body, AddressRules.DETAILS)));
    DeliveryAddress row = DeliveryAddress.create(accountId, draft, clock.instant());
    keepOne(accountId, row.getId(), draft.selected());
    return new AddressBody(view(addresses.save(row)));
  }

  @Transactional
  public AddressBody update(UUID id, JsonNode body) {
    UUID accountId = customer();
    DeliveryAddress row = require(accountId, id);
    Map<String, Object> fields =
        body == null || body.isNull()
            ? Map.of()
            : CustomerBodies.fields(body, AddressRules.DETAILS);
    Draft draft = CustomerBodies.check(() -> AddressRules.merge(row.draft(), fields));
    keepOne(accountId, id, draft.selected());
    row.apply(draft, clock.instant());
    return new AddressBody(view(addresses.save(row)));
  }

  @Transactional
  public void delete(UUID id) {
    UUID accountId = customer();
    DeliveryAddress row = require(accountId, id);
    addresses.delete(row);
  }

  public record AddressView(
      UUID id,
      String label,
      String line1,
      String line2,
      String landmark,
      String city,
      String pincode,
      double latitude,
      double longitude,
      String receiverName,
      String receiverPhone,
      boolean callOnArrival,
      boolean leaveWithSecurity,
      boolean dontRingBell,
      boolean liftNotWorking,
      String riderNote,
      boolean selected,
      Instant createdAt,
      Instant updatedAt) {}

  public record AddressList(List<AddressView> addresses) {}

  public record AddressBody(AddressView address) {}

  private void keepOne(UUID accountId, UUID chosen, boolean select) {
    List<Mark> marks = new ArrayList<>();
    List<DeliveryAddress> rows = addresses.findByAccountIdOrderByUpdatedAtDescIdDesc(accountId);
    for (DeliveryAddress row : rows) {
      marks.add(new Mark(row.getId(), row.isSelected()));
    }
    Instant now = clock.instant();
    boolean cleared = false;
    for (UUID id : AddressRules.unselectOthers(chosen, select, marks)) {
      for (DeliveryAddress row : rows) {
        if (row.getId().equals(id)) {
          row.selected(false, now);
          cleared = true;
        }
      }
    }
    if (cleared) {
      // Hibernate inserts before updates; the unique selected index needs the old row cleared
      // first.
      addresses.flush();
    }
  }

  private DeliveryAddress require(UUID accountId, UUID id) {
    return addresses
        .findByIdAndAccountId(id, accountId)
        .orElseThrow(() -> ApiException.notFound(AddressRules.NOT_FOUND));
  }

  private static AddressView view(DeliveryAddress row) {
    return new AddressView(
        row.getId(),
        row.getLabel(),
        row.getLine1(),
        row.getLine2(),
        row.getLandmark(),
        row.getCity(),
        row.getPincode(),
        row.getLatitude(),
        row.getLongitude(),
        row.getReceiverName(),
        row.getReceiverPhone(),
        row.isCallOnArrival(),
        row.isLeaveWithSecurity(),
        row.isDontRingBell(),
        row.isLiftNotWorking(),
        row.getRiderNote(),
        row.isSelected(),
        row.getCreatedAt(),
        row.getUpdatedAt());
  }

  private UUID customer() {
    Principal actor = CurrentPrincipal.require();
    if (!CustomerAccess.customer(actor)) {
      throw ApiException.forbidden(CustomerAccess.DENIED);
    }
    return actor.accountId();
  }
}
