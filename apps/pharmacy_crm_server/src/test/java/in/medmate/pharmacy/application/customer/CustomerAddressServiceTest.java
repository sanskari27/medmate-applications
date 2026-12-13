package in.medmate.pharmacy.application.customer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.NullNode;
import in.medmate.pharmacy.domain.customer.AddressRules;
import in.medmate.pharmacy.domain.customer.DeliveryAddress;
import in.medmate.pharmacy.persistence.customer.DeliveryAddressRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CustomerAddressServiceTest {

  private static final Instant NOW = Instant.parse("2026-12-13T04:30:00Z");
  private static final ObjectMapper JSON = new ObjectMapper();
  private static final String BODY =
      """
      {"label":"Home","line1":"12 Sample Street","line2":"Sample Layout","city":"Bengaluru","pincode":"560 001","latitude":12.9716,"longitude":77.5946,"receiverName":"Asha Rao","receiverPhone":"9800011122","selected":true}
      """;

  private final DeliveryAddressRepository addresses = mock(DeliveryAddressRepository.class);
  private final AppClock clock = new AppClock(Clock.fixed(NOW, ZoneId.of("Asia/Kolkata")));
  private final CustomerAddressService service = new CustomerAddressService(addresses, clock);
  private final UUID accountId = UUID.randomUUID();
  private final List<DeliveryAddress> rows = new ArrayList<>();

  @BeforeEach
  void setUp() {
    rows.clear();
    when(addresses.findByAccountIdOrderByUpdatedAtDescIdDesc(accountId))
        .thenAnswer(invocation -> List.copyOf(rows));
    when(addresses.countByAccountId(accountId)).thenAnswer(invocation -> (long) rows.size());
    when(addresses.save(any()))
        .thenAnswer(
            invocation -> {
              DeliveryAddress row = invocation.getArgument(0);
              rows.remove(row);
              rows.add(row);
              return row;
            });
    when(addresses.findByIdAndAccountId(any(), any()))
        .thenAnswer(
            invocation ->
                rows.stream()
                    .filter(row -> row.getId().equals(invocation.getArgument(0)))
                    .filter(row -> accountId.equals(invocation.getArgument(1)))
                    .findFirst());
    CurrentPrincipal.set(
        new Principal(
            accountId, AccountKind.CUSTOMER, null, false, false, null, List.of(), List.of()));
  }

  @AfterEach
  void tearDown() {
    CurrentPrincipal.clear();
  }

  @Test
  void aSelectedAddressClearsThePreviousOne() throws Exception {
    assertThat(service.list().addresses()).isEmpty();
    var first = service.create(JSON.readTree(BODY));
    assertThat(first.address().pincode()).isEqualTo("560001");
    assertThat(first.address().selected()).isTrue();
    assertThat(first.address().receiverPhone()).isEqualTo("+919800011122");
    String secondBody =
        BODY.replace("\"selected\":true", "\"selected\":true").replace("Home", "Work");
    var second = service.create(JSON.readTree(secondBody));
    assertThat(second.address().label()).isEqualTo("work");
    assertThat(second.address().selected()).isTrue();
    assertThat(service.list().addresses())
        .filteredOn(view -> view.id().equals(first.address().id()))
        .allMatch(view -> !view.selected());
    var patched =
        service.update(
            first.address().id(), JSON.readTree("{\"selected\":true,\"riderNote\":\"Gate\"}"));
    assertThat(patched.address().selected()).isTrue();
    assertThat(patched.address().riderNote()).isEqualTo("Gate");
    assertThat(service.list().addresses())
        .filteredOn(view -> view.id().equals(second.address().id()))
        .allMatch(view -> !view.selected());
    var kept = service.update(first.address().id(), null);
    assertThat(kept.address().riderNote()).isEqualTo("Gate");
    service.update(first.address().id(), NullNode.getInstance());
    service.delete(second.address().id());
    assertThat(rows).hasSize(2);
  }

  @Test
  void anUnselectedAddressLeavesTheCurrentSelection() throws Exception {
    service.create(JSON.readTree(BODY));
    String quiet = BODY.replace("\"selected\":true", "\"selected\":false").replace("Home", "Other");
    var created = service.create(JSON.readTree(quiet));
    assertThat(created.address().selected()).isFalse();
    assertThat(rows).filteredOn(DeliveryAddress::isSelected).hasSize(1);
  }

  @Test
  void addressFailures() throws Exception {
    assertThatThrownBy(() -> service.create(JSON.readTree("[]"))).hasMessage(AddressRules.DETAILS);
    for (int index = 0; index < AddressRules.MAX; index++) {
      rows.add(DeliveryAddress.create(accountId, AddressRules.prepare(valid()), NOW));
    }
    assertThatThrownBy(() -> service.create(null))
        .isInstanceOf(ApiException.class)
        .hasMessage(AddressRules.CAP);
    rows.clear();
    assertThatThrownBy(() -> service.update(UUID.randomUUID(), JSON.readTree("{}")))
        .hasMessage(AddressRules.NOT_FOUND);
    assertThatThrownBy(() -> service.delete(UUID.randomUUID())).hasMessage(AddressRules.NOT_FOUND);
    CurrentPrincipal.set(
        new Principal(
            accountId, AccountKind.ADMIN, null, false, false, null, List.of(), List.of()));
    assertThatThrownBy(() -> service.list())
        .hasMessage(in.medmate.pharmacy.domain.customer.CustomerAccess.DENIED);
  }

  private static java.util.Map<String, Object> valid() {
    java.util.Map<String, Object> body = new java.util.LinkedHashMap<>();
    body.put("label", "home");
    body.put("line1", "12 Sample Street");
    body.put("line2", "Sample Layout");
    body.put("city", "Bengaluru");
    body.put("pincode", "560001");
    body.put("latitude", 12.9716);
    body.put("longitude", 77.5946);
    body.put("receiverName", "Asha Rao");
    body.put("receiverPhone", "+919800011122");
    return body;
  }
}
