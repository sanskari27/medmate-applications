package in.medmate.pharmacy.domain.customer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AddressRulesTest {

  @Test
  void pincodeStaysInsideBengaluru() {
    new AddressRules();
    assertThat(AddressRules.delivers(null)).isFalse();
    assertThat(AddressRules.delivers("560001")).isTrue();
    assertThat(AddressRules.delivers("400001")).isFalse();
    assertThat(AddressRules.pincode("560 001")).isEqualTo("560001");
    invalid(() -> AddressRules.pincode("400001"), AddressRules.PINCODE);
    invalid(() -> AddressRules.pincode(560001), AddressRules.PINCODE);
    invalid(() -> AddressRules.pincode("56001"), AddressRules.PINCODE);
    invalid(() -> AddressRules.pincode(null), AddressRules.PINCODE);
  }

  @Test
  void onlyOneAddressStaysSelected() {
    UUID home = UUID.fromString("11111111-1111-4111-8111-111111111111");
    UUID work = UUID.fromString("22222222-2222-4222-8222-222222222222");
    UUID other = UUID.fromString("33333333-3333-4333-8333-333333333333");
    List<AddressRules.Mark> marks =
        List.of(
            new AddressRules.Mark(home, true),
            new AddressRules.Mark(work, false),
            new AddressRules.Mark(other, true));

    assertThat(AddressRules.unselectOthers(work, false, marks)).isEmpty();
    assertThat(AddressRules.unselectOthers(work, true, List.of())).isEmpty();
    assertThat(AddressRules.unselectOthers(home, true, marks)).containsExactly(other);
    assertThat(AddressRules.unselectOthers(work, true, marks)).containsExactly(home, other);
  }

  @Test
  void prepareAcceptsABengaluruAddress() {
    AddressRules.Draft draft = AddressRules.prepare(address());
    assertThat(draft.label()).isEqualTo("home");
    assertThat(draft.pincode()).isEqualTo("560001");
    assertThat(draft.receiverPhone()).isEqualTo("+919800011122");
    assertThat(draft.selected()).isTrue();
    assertThat(draft.landmark()).isNull();
    assertThat(draft.riderNote()).isNull();
    assertThat(draft.callOnArrival()).isFalse();

    Map<String, Object> full = address();
    full.put("landmark", " Near the park ");
    full.put("riderNote", "Leave at the door");
    full.put("callOnArrival", true);
    full.put("leaveWithSecurity", false);
    full.put("latitude", 90.0);
    full.put("longitude", -180.0);
    AddressRules.Draft extra = AddressRules.prepare(full);
    assertThat(extra.landmark()).isEqualTo("Near the park");
    assertThat(extra.riderNote()).isEqualTo("Leave at the door");
    assertThat(extra.callOnArrival()).isTrue();
    assertThat(extra.latitude()).isEqualTo(90.0);
  }

  @Test
  void prepareRejectsABadField() {
    invalid(without("label"), AddressRules.LABEL);
    Map<String, Object> label = address();
    label.put("label", "shop");
    invalid(() -> AddressRules.prepare(label), AddressRules.LABEL);
    invalid(without("line1"), AddressRules.LINE1_REQUIRED);
    Map<String, Object> blank = address();
    blank.put("line1", " ");
    invalid(() -> AddressRules.prepare(blank), AddressRules.LINE1_REQUIRED);
    Map<String, Object> longLine = address();
    longLine.put("line1", "a".repeat(121));
    invalid(() -> AddressRules.prepare(longLine), AddressRules.LINE1_LONG);
    invalid(without("line2"), AddressRules.LINE2_REQUIRED);
    Map<String, Object> longArea = address();
    longArea.put("line2", "a".repeat(161));
    invalid(() -> AddressRules.prepare(longArea), AddressRules.LINE2_LONG);
    invalid(without("city"), AddressRules.CITY_REQUIRED);
    Map<String, Object> longCity = address();
    longCity.put("city", "a".repeat(81));
    invalid(() -> AddressRules.prepare(longCity), AddressRules.CITY_LONG);
    Map<String, Object> landmark = address();
    landmark.put("landmark", 1);
    invalid(() -> AddressRules.prepare(landmark), AddressRules.LANDMARK_LONG);
    Map<String, Object> longLandmark = address();
    longLandmark.put("landmark", "a".repeat(121));
    invalid(() -> AddressRules.prepare(longLandmark), AddressRules.LANDMARK_LONG);
    Map<String, Object> blankLandmark = address();
    blankLandmark.put("landmark", " ");
    assertThat(AddressRules.prepare(blankLandmark).landmark()).isNull();
    invalid(without("receiverName"), AddressRules.NAME_REQUIRED);
    Map<String, Object> longName = address();
    longName.put("receiverName", "a".repeat(81));
    invalid(() -> AddressRules.prepare(longName), AddressRules.NAME_LONG);
    invalid(without("receiverPhone"), AddressRules.PHONE);
    Map<String, Object> phone = address();
    phone.put("receiverPhone", "123");
    invalid(() -> AddressRules.prepare(phone), AddressRules.PHONE);
    Map<String, Object> note = address();
    note.put("riderNote", "a".repeat(141));
    invalid(() -> AddressRules.prepare(note), AddressRules.NOTE);
    Map<String, Object> flag = address();
    flag.put("dontRingBell", "yes");
    invalid(() -> AddressRules.prepare(flag), AddressRules.FLAG);
    Map<String, Object> missingPin = address();
    missingPin.put("latitude", null);
    missingPin.put("longitude", null);
    invalid(() -> AddressRules.prepare(missingPin), AddressRules.PIN_REQUIRED);
    Map<String, Object> onePin = address();
    onePin.put("longitude", null);
    invalid(() -> AddressRules.prepare(onePin), AddressRules.BOTH);
    Map<String, Object> lat = address();
    lat.put("latitude", "north");
    invalid(() -> AddressRules.prepare(lat), AddressRules.LATITUDE);
    lat.put("latitude", Double.NaN);
    invalid(() -> AddressRules.prepare(lat), AddressRules.LATITUDE);
    lat.put("latitude", -91);
    invalid(() -> AddressRules.prepare(lat), AddressRules.LATITUDE);
    lat.put("latitude", 91);
    invalid(() -> AddressRules.prepare(lat), AddressRules.LATITUDE);
    Map<String, Object> lng = address();
    lng.put("longitude", 181);
    invalid(() -> AddressRules.prepare(lng), AddressRules.LONGITUDE);
  }

  @Test
  void mergeKeepsOmittedFields() {
    AddressRules.Draft current = AddressRules.prepare(address());
    AddressRules.Draft merged = AddressRules.merge(current, Map.of("riderNote", "Gate"));
    assertThat(merged.riderNote()).isEqualTo("Gate");
    assertThat(merged.pincode()).isEqualTo("560001");
    assertThat(merged.selected()).isTrue();
    assertThat(AddressRules.merge(current, null).line1()).isEqualTo("12 Sample Street");
    Map<String, Object> cleared = new LinkedHashMap<>();
    cleared.put("latitude", null);
    invalid(() -> AddressRules.merge(current, cleared), AddressRules.BOTH);
  }

  private static org.assertj.core.api.ThrowableAssert.ThrowingCallable without(String key) {
    Map<String, Object> body = address();
    body.remove(key);
    return () -> AddressRules.prepare(body);
  }

  private static Map<String, Object> address() {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("label", "Home");
    body.put("line1", "12 Sample Street");
    body.put("line2", "Sample Layout");
    body.put("city", "Bengaluru");
    body.put("pincode", "560 001");
    body.put("latitude", 12.9716);
    body.put("longitude", 77.5946);
    body.put("receiverName", "Asha Rao");
    body.put("receiverPhone", "9800011122");
    body.put("selected", true);
    return body;
  }

  private static void invalid(
      org.assertj.core.api.ThrowableAssert.ThrowingCallable call, String message) {
    assertThatThrownBy(call).isInstanceOf(Invalid.class).hasMessage(message);
  }
}
