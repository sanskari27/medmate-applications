package in.medmate.pharmacy.domain.customer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.Principal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ProfileRulesTest {

  private static final LocalDate TODAY = LocalDate.of(2026, 12, 13);

  @Test
  void profileStoresTheMobileFields() {
    new ProfileRules();
    ProfileRules.Profile profile = ProfileRules.profile(profile(), TODAY);
    assertThat(profile.displayName()).isEqualTo("Asha Rao");
    assertThat(profile.email()).isEqualTo("asha.rao@example.com");
    assertThat(profile.birthday()).isEqualTo(TODAY);
    assertThat(profile.gender()).isEqualTo("female");
    assertThat(profile.bloodGroup()).isEqualTo("B+");
    assertThat(profile.allergies()).containsExactly("penicillin");
    assertThat(profile.emergencyPhone()).isEqualTo("+919800011122");
    assertThat(ProfileRules.join(profile.allergies())).isEqualTo("penicillin");
    assertThat(ProfileRules.split("penicillin,sulfa")).containsExactly("penicillin", "sulfa");
    assertThat(ProfileRules.split(null)).isEmpty();
    assertThat(ProfileRules.split(" ")).isEmpty();
    assertThat(ProfileRules.national("+919800011122")).isEqualTo("9800011122");
    assertThat(ProfileRules.national(null)).isNull();
    assertThat(ProfileRules.national("9800011122")).isNull();
    assertThat(ProfileRules.national("+91123")).isNull();

    Map<String, Object> minimal = new LinkedHashMap<>();
    minimal.put("displayName", "Asha");
    ProfileRules.Profile empty = ProfileRules.profile(minimal, TODAY);
    assertThat(empty.email()).isNull();
    assertThat(empty.birthday()).isNull();
    assertThat(empty.gender()).isNull();
    assertThat(empty.bloodGroup()).isNull();
    assertThat(empty.allergies()).isEmpty();
    assertThat(empty.allergyNote()).isNull();
    assertThat(empty.emergencyName()).isNull();
    Map<String, Object> blanks = profile();
    blanks.put("email", " ");
    blanks.put("birthday", " ");
    blanks.put("gender", " ");
    blanks.put("bloodGroup", " ");
    blanks.put("allergyNote", " ");
    blanks.put("emergencyName", " ");
    blanks.put("emergencyPhone", " ");
    blanks.put("allergies", List.of("penicillin", "penicillin"));
    assertThat(ProfileRules.profile(blanks, TODAY).allergies()).containsExactly("penicillin");
    assertThat(ProfileRules.profile(blanks, TODAY).email()).isNull();
  }

  @Test
  void profileRejectsABadField() {
    invalid(without("displayName"), ProfileRules.NAME_REQUIRED);
    Map<String, Object> blank = profile();
    blank.put("displayName", " ");
    invalid(() -> ProfileRules.profile(blank, TODAY), ProfileRules.NAME_REQUIRED);
    blank.put("displayName", "a".repeat(81));
    invalid(() -> ProfileRules.profile(blank, TODAY), ProfileRules.NAME_LONG);
    Map<String, Object> email = profile();
    email.put("email", 1);
    invalid(() -> ProfileRules.profile(email, TODAY), ProfileRules.EMAIL);
    email.put("email", "not-an-email");
    invalid(() -> ProfileRules.profile(email, TODAY), ProfileRules.EMAIL);
    email.put("email", "a".repeat(161));
    invalid(() -> ProfileRules.profile(email, TODAY), ProfileRules.EMAIL);
    Map<String, Object> birthday = profile();
    birthday.put("birthday", 1);
    invalid(() -> ProfileRules.profile(birthday, TODAY), ProfileRules.BIRTHDAY);
    birthday.put("birthday", "nope");
    invalid(() -> ProfileRules.profile(birthday, TODAY), ProfileRules.BIRTHDAY);
    birthday.put("birthday", "1899-12-31");
    invalid(() -> ProfileRules.profile(birthday, TODAY), ProfileRules.BIRTHDAY);
    birthday.put("birthday", "2026-12-14");
    invalid(() -> ProfileRules.profile(birthday, TODAY), ProfileRules.BIRTHDAY);
    Map<String, Object> gender = profile();
    gender.put("gender", 1);
    invalid(() -> ProfileRules.profile(gender, TODAY), ProfileRules.GENDER);
    gender.put("gender", "otherly");
    invalid(() -> ProfileRules.profile(gender, TODAY), ProfileRules.GENDER);
    Map<String, Object> blood = profile();
    blood.put("bloodGroup", 1);
    invalid(() -> ProfileRules.profile(blood, TODAY), ProfileRules.BLOOD);
    blood.put("bloodGroup", "C+");
    invalid(() -> ProfileRules.profile(blood, TODAY), ProfileRules.BLOOD);
    Map<String, Object> allergies = profile();
    allergies.put("allergies", "penicillin");
    invalid(() -> ProfileRules.profile(allergies, TODAY), ProfileRules.ALLERGY);
    allergies.put("allergies", List.of(1));
    invalid(() -> ProfileRules.profile(allergies, TODAY), ProfileRules.ALLERGY);
    allergies.put("allergies", List.of("latex"));
    invalid(() -> ProfileRules.profile(allergies, TODAY), ProfileRules.ALLERGY);
    allergies.put("allergies", List.of("none", "sulfa"));
    invalid(() -> ProfileRules.profile(allergies, TODAY), ProfileRules.ALLERGY_NONE);
    allergies.put("allergies", List.of("none"));
    assertThat(ProfileRules.profile(allergies, TODAY).allergies()).containsExactly("none");
    Map<String, Object> note = profile();
    note.put("allergyNote", 1);
    invalid(() -> ProfileRules.profile(note, TODAY), ProfileRules.ALLERGY_NOTE);
    note.put("allergyNote", "a".repeat(121));
    invalid(() -> ProfileRules.profile(note, TODAY), ProfileRules.ALLERGY_NOTE);
    Map<String, Object> emergency = profile();
    emergency.put("emergencyName", "a".repeat(81));
    invalid(() -> ProfileRules.profile(emergency, TODAY), ProfileRules.EMERGENCY_LONG);
    emergency.put("emergencyName", null);
    invalid(() -> ProfileRules.profile(emergency, TODAY), ProfileRules.EMERGENCY_NAME);
    emergency.put("emergencyName", "Ravi");
    emergency.put("emergencyPhone", null);
    invalid(() -> ProfileRules.profile(emergency, TODAY), ProfileRules.EMERGENCY_PHONE);
    emergency.put("emergencyPhone", 1);
    invalid(() -> ProfileRules.profile(emergency, TODAY), ProfileRules.EMERGENCY_PHONE);
    emergency.put("emergencyPhone", "123");
    invalid(() -> ProfileRules.profile(emergency, TODAY), ProfileRules.EMERGENCY_PHONE);
  }

  @Test
  void privacyRequiresEveryFlag() {
    ProfileRules.Privacy saved = ProfileRules.privacy(privacy(true));
    assertThat(saved.location()).isTrue();
    assertThat(saved.payments()).isFalse();
    invalidPrivacy(Map.of("permissions", "no"));
    Map<Object, Object> keyed = new LinkedHashMap<>();
    keyed.put(1, true);
    invalidPrivacy(Map.of("permissions", keyed, "consents", flags(false)));
    Map<String, Object> missing = privacy(false);
    ((Map<String, Object>) missing.get("permissions")).remove("camera");
    invalidPrivacy(missing);
    Map<String, Object> nulled = privacy(false);
    ((Map<String, Object>) nulled.get("permissions")).put("camera", null);
    invalidPrivacy(nulled);
    Map<String, Object> text = privacy(false);
    ((Map<String, Object>) text.get("permissions")).put("camera", "yes");
    invalidPrivacy(text);
  }

  @Test
  void partnerIsAForm() {
    ProfileRules.Partner partner = ProfileRules.partner(partner());
    assertThat(partner.phone()).isEqualTo("+919800011122");
    invalidPartner(Map.of("pharmacyName", 1, "area", "Sample", "phone", "9800011122"));
    Map<String, Object> blank = partner();
    blank.put("pharmacyName", " ");
    invalidPartner(blank);
    blank.put("pharmacyName", "a".repeat(121));
    invalidPartner(blank);
    blank.put("pharmacyName", "Example");
    blank.put("area", " ");
    invalidPartner(blank);
    blank.put("area", "a".repeat(121));
    invalidPartner(blank);
    blank.put("area", "Sample");
    blank.put("phone", 1);
    invalidPartner(blank);
    blank.put("phone", "123");
    invalidPartner(blank);
  }

  @Test
  void sectionsAndCustomersAreDifferentKinds() {
    new CustomerAccess();
    UUID id = UUID.randomUUID();
    assertThat(CustomerAccess.customer(null)).isFalse();
    assertThat(CustomerAccess.customer(principal(id, AccountKind.CUSTOMER, true, List.of())))
        .isFalse();
    assertThat(CustomerAccess.customer(principal(id, AccountKind.ADMIN, false, List.of())))
        .isFalse();
    assertThat(CustomerAccess.customer(principal(id, AccountKind.CUSTOMER, false, List.of())))
        .isTrue();
    assertThat(CustomerAccess.sections(null)).isFalse();
    assertThat(CustomerAccess.sections(principal(id, AccountKind.ADMIN, true, List.of())))
        .isFalse();
    assertThat(CustomerAccess.sections(principal(id, AccountKind.ADMIN, false, List.of())))
        .isTrue();
    assertThat(
            CustomerAccess.sections(
                principal(id, AccountKind.PLATFORM_STAFF, true, List.of("sales"))))
        .isFalse();
    assertThat(
            CustomerAccess.sections(
                principal(id, AccountKind.PLATFORM_STAFF, false, List.of("sales"))))
        .isTrue();
    assertThat(
            CustomerAccess.sections(
                principal(id, AccountKind.PLATFORM_STAFF, false, List.of("support"))))
        .isFalse();
    assertThat(CustomerAccess.sections(principal(id, AccountKind.PHARMACY_OWNER, false, List.of())))
        .isFalse();
  }

  private static void invalidPrivacy(Map<String, Object> body) {
    assertThatThrownBy(() -> ProfileRules.privacy(body))
        .isInstanceOf(Invalid.class)
        .hasMessage(ProfileRules.PRIVACY);
  }

  private static void invalidPartner(Map<String, Object> body) {
    assertThatThrownBy(() -> ProfileRules.partner(body)).isInstanceOf(Invalid.class);
  }

  private static Map<String, Object> profile() {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("displayName", " Asha Rao ");
    body.put("email", "Asha.Rao@Example.com");
    body.put("birthday", "2026-12-13");
    body.put("gender", "Female");
    body.put("bloodGroup", "b+");
    body.put("allergies", List.of("penicillin"));
    body.put("allergyNote", "dust");
    body.put("emergencyName", "Ravi Rao");
    body.put("emergencyPhone", "9800011122");
    return body;
  }

  private static org.assertj.core.api.ThrowableAssert.ThrowingCallable without(String key) {
    Map<String, Object> body = profile();
    body.remove(key);
    return () -> ProfileRules.profile(body, TODAY);
  }

  private static Map<String, Object> privacy(boolean location) {
    Map<String, Object> body = new LinkedHashMap<>();
    Map<String, Object> permissions = flags(false);
    permissions.put("location", location);
    body.put("permissions", permissions);
    Map<String, Object> consents = flags(false);
    consents.put("health", false);
    consents.put("usage", false);
    consents.put("offers", false);
    consents.put("payments", false);
    body.put("consents", consents);
    return body;
  }

  private static Map<String, Object> flags(boolean value) {
    Map<String, Object> flags = new LinkedHashMap<>();
    flags.put("location", value);
    flags.put("notifications", value);
    flags.put("camera", value);
    return flags;
  }

  private static Map<String, Object> partner() {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("pharmacyName", "Example Pharmacy");
    body.put("area", "Sample Layout");
    body.put("phone", "9800011122");
    return body;
  }

  private static Principal principal(
      UUID id, AccountKind kind, boolean disabled, List<String> subtypes) {
    return new Principal(id, kind, null, disabled, false, null, List.of(), subtypes);
  }

  private static void invalid(
      org.assertj.core.api.ThrowableAssert.ThrowingCallable call, String message) {
    assertThatThrownBy(call).isInstanceOf(Invalid.class).hasMessage(message);
  }
}
