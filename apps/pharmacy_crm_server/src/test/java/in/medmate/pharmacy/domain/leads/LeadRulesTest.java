package in.medmate.pharmacy.domain.leads;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.Principal;
import java.lang.reflect.Constructor;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class LeadRulesTest {

  @Test
  void fiveFormsParseAndEmptyTextBecomesNull() {
    LeadRules.Draft contact = LeadRules.parse(contact());
    assertThat(contact.site()).isEqualTo("nammamedmate");
    assertThat(contact.type()).isEqualTo("contact");
    assertThat(contact.name()).isEqualTo("Example Person");
    assertThat(contact.phone()).isNull();
    assertThat(contact.email()).isEqualTo("person@example.com");
    assertThat(contact.pharmacyName()).isNull();
    assertThat(contact.cityPincode()).isNull();
    assertThat(contact.area()).isNull();
    assertThat(contact.city()).isNull();
    assertThat(contact.preferredTime()).isNull();
    assertThat(contact.monthlySales()).isNull();
    assertThat(contact.subject()).isEqualTo("Order issue");
    assertThat(contact.message()).isEqualTo("Need help");
    assertThat(contact.source()).isEqualTo("home");
    assertThat(contact.notes()).hasSize(2000);
    assertThat(contact.plan()).isNull();
    assertThat(contact.consent()).isFalse();

    LeadRules.Draft demo = LeadRules.parse(demo("call me"));
    assertThat(demo.type()).isEqualTo("demo");
    assertThat(demo.phone()).isEqualTo("call me");
    assertThat(demo.email()).isNull();
    assertThat(demo.consent()).isNull();

    LeadRules.Draft early = LeadRules.parse(earlyAccess());
    assertThat(early.type()).isEqualTo("early-access");
    assertThat(early.monthlySales()).isEqualTo("Under 5L");

    LeadRules.Draft pharmacyContact = LeadRules.parse(pharmacyContact(true));
    assertThat(pharmacyContact.site()).isEqualTo("medmatepharmacy");
    assertThat(pharmacyContact.phone()).isEqualTo("6000000000");
    assertThat(pharmacyContact.consent()).isTrue();

    LeadRules.Draft partner = LeadRules.parse(partner());
    assertThat(partner.type()).isEqualTo("pharmacy-partner");
    assertThat(partner.plan()).isEqualTo("Growth");
    assertThat(partner.area()).isEqualTo("Indiranagar");
    assertThat(partner.city()).isEqualTo("Bengaluru");
  }

  @Test
  void honeypotDropsAnyNonEmptyValue() {
    Map<String, Object> filled = contact();
    filled.put("companyWebsite", "https://spam.example");
    assertThat(LeadRules.parse(filled)).isNull();

    Map<String, Object> longValue = contact();
    longValue.put("companyWebsite", "x".repeat(201));
    assertThat(LeadRules.parse(longValue)).isNull();

    Map<String, Object> number = contact();
    number.put("companyWebsite", 1);
    assertThat(LeadRules.parse(number)).isNull();

    Map<String, Object> flag = contact();
    flag.put("companyWebsite", false);
    assertThat(LeadRules.parse(flag)).isNull();

    Map<String, Object> blank = contact();
    blank.put("companyWebsite", "   ");
    assertThat(LeadRules.parse(blank)).isNotNull();

    Map<String, Object> absent = contact();
    absent.put("companyWebsite", null);
    assertThat(LeadRules.parse(absent)).isNotNull();
  }

  @Test
  void invalidBodiesFailClosed() {
    assertInvalid(null);
    assertInvalid(Map.of());
    Map<String, Object> missingSite = contact();
    missingSite.remove("site");
    assertInvalid(missingSite);
    Map<String, Object> badSite = contact();
    badSite.put("site", "other");
    assertInvalid(badSite);
    Map<String, Object> siteNumber = contact();
    siteNumber.put("site", 1);
    assertInvalid(siteNumber);
    Map<String, Object> blankName = contact();
    blankName.put("name", "   ");
    assertInvalid(blankName);
    Map<String, Object> longName = contact();
    longName.put("name", "n".repeat(201));
    assertInvalid(longName);
    Map<String, Object> badEmail = contact();
    badEmail.put("email", "not-an-email");
    assertInvalid(badEmail);
    Map<String, Object> missingEmail = contact();
    missingEmail.remove("email");
    assertInvalid(missingEmail);
    Map<String, Object> longMessage = contact();
    longMessage.put("message", "m".repeat(2001));
    assertInvalid(longMessage);
    Map<String, Object> phoneNumber = contact();
    phoneNumber.put("phone", 6000000000L);
    assertInvalid(phoneNumber);
    Map<String, Object> badConsent = contact();
    badConsent.put("consent", "yes");
    assertInvalid(badConsent);
    assertInvalid(demo(null));
    Map<String, Object> badDemoEmail = demo("call me");
    badDemoEmail.put("email", "a@b");
    assertInvalid(badDemoEmail);
    Map<String, Object> missingSales = earlyAccess();
    missingSales.remove("monthlySales");
    assertInvalid(missingSales);
    assertInvalid(pharmacyContact(false));
    Map<String, Object> missingConsent = pharmacyContact(true);
    missingConsent.remove("consent");
    assertInvalid(missingConsent);
    Map<String, Object> badPhone = pharmacyContact(true);
    badPhone.put("phone", "5000000000");
    assertInvalid(badPhone);
    Map<String, Object> nammaPartner = partner();
    nammaPartner.put("site", "nammamedmate");
    assertInvalid(nammaPartner);
    Map<String, Object> pharmacyDemo = demo("6000000000");
    pharmacyDemo.put("site", "medmatepharmacy");
    pharmacyDemo.put("consent", true);
    assertInvalid(pharmacyDemo);
    Map<String, Object> pharmacyEarly = earlyAccess();
    pharmacyEarly.put("site", "medmatepharmacy");
    pharmacyEarly.put("consent", true);
    pharmacyEarly.put("phone", "6000000000");
    assertInvalid(pharmacyEarly);
  }

  @Test
  void statusMovesBothWaysAndFiltersRejectUnknownValues() {
    assertThat(LeadRules.nextStatus(Map.of("status", " contacted "))).isEqualTo("contacted");
    assertThat(LeadRules.nextStatus(Map.of("status", "new"))).isEqualTo("new");
    assertThatThrownBy(() -> LeadRules.nextStatus(null))
        .isInstanceOf(LeadRules.Invalid.class)
        .hasMessage(LeadRules.STATUS);
    assertThatThrownBy(() -> LeadRules.nextStatus(Map.of()))
        .isInstanceOf(LeadRules.Invalid.class)
        .hasMessage(LeadRules.STATUS);
    assertThatThrownBy(() -> LeadRules.nextStatus(Map.of("status", 1)))
        .isInstanceOf(LeadRules.Invalid.class)
        .hasMessage(LeadRules.STATUS);
    assertThatThrownBy(() -> LeadRules.nextStatus(Map.of("status", "closed")))
        .isInstanceOf(LeadRules.Invalid.class)
        .hasMessage(LeadRules.STATUS);

    assertThat(LeadRules.filterStatus(null)).isNull();
    assertThat(LeadRules.filterStatus("  ")).isNull();
    assertThat(LeadRules.filterStatus(" new ")).isEqualTo("new");
    assertThatThrownBy(() -> LeadRules.filterStatus("NEW"))
        .isInstanceOf(LeadRules.Invalid.class)
        .hasMessage(LeadRules.STATUS);
    assertThat(LeadRules.filterSite(" medmatepharmacy ")).isEqualTo("medmatepharmacy");
    assertThatThrownBy(() -> LeadRules.filterSite("other"))
        .isInstanceOf(LeadRules.Invalid.class)
        .hasMessage(LeadRules.SITE);
    assertThat(LeadRules.filterForm(" ")).isNull();
    assertThat(LeadRules.filterForm("demo")).isEqualTo("demo");
    assertThatThrownBy(() -> LeadRules.filterForm("nope"))
        .isInstanceOf(LeadRules.Invalid.class)
        .hasMessage(LeadRules.FORM);
  }

  @Test
  void pageRejectsAnOffsetThatDoesNotFitInASignedInt() {
    LeadRules.Page defaults = LeadRules.page(null, "  ");
    assertThat(defaults.page()).isEqualTo(1);
    assertThat(defaults.size()).isEqualTo(25);
    assertThat(defaults.offset()).isZero();

    LeadRules.Page trimmed = LeadRules.page("  3 ", " 4 ");
    assertThat(trimmed.page()).isEqualTo(3);
    assertThat(trimmed.size()).isEqualTo(4);
    assertThat(trimmed.offset()).isEqualTo(8);
    assertThat(LeadRules.page("1", "100").size()).isEqualTo(100);
    assertThat(LeadRules.page("2", "1").offset()).isEqualTo(1);

    assertPageInvalid("0", "25");
    assertPageInvalid("1", "0");
    assertPageInvalid("1", "101");
    assertPageInvalid("abc", "1");
    assertPageInvalid("2147483647", "2");
    assertPageInvalid("999999999999", "1");
  }

  @Test
  void staffIsAdminOrSupportAndDisabledIsNotASecondDenial() {
    UUID id = UUID.randomUUID();
    assertThat(LeadRules.staff(null)).isFalse();
    assertThat(LeadRules.staff(principal(id, AccountKind.ADMIN, false, List.of()))).isTrue();
    assertThat(LeadRules.staff(principal(id, AccountKind.ADMIN, true, List.of()))).isTrue();
    assertThat(
            LeadRules.staff(principal(id, AccountKind.PLATFORM_STAFF, false, List.of("support"))))
        .isTrue();
    assertThat(
            LeadRules.staff(
                principal(id, AccountKind.PLATFORM_STAFF, false, List.of("finance", "support"))))
        .isTrue();
    assertThat(LeadRules.staff(principal(id, AccountKind.PLATFORM_STAFF, false, List.of("sales"))))
        .isFalse();
    assertThat(LeadRules.staff(principal(id, AccountKind.PLATFORM_STAFF, false, List.of())))
        .isFalse();
    assertThat(LeadRules.staff(principal(id, AccountKind.PHARMACY_OWNER, false, List.of())))
        .isFalse();
    assertThat(LeadRules.staff(principal(id, AccountKind.PHARMACY_STAFF, false, List.of())))
        .isFalse();
    assertThat(LeadRules.staff(principal(id, AccountKind.CUSTOMER, false, List.of()))).isFalse();
    assertThat(LeadRules.staff(principal(id, AccountKind.RIDER, false, List.of()))).isFalse();
  }

  @Test
  void utilityConstructor() throws Exception {
    Constructor<?> constructor = LeadRules.class.getDeclaredConstructor();
    constructor.setAccessible(true);
    constructor.newInstance();
  }

  private static void assertInvalid(Map<String, Object> body) {
    assertThatThrownBy(() -> LeadRules.parse(body))
        .isInstanceOf(LeadRules.Invalid.class)
        .hasMessage(LeadRules.LEAD);
  }

  private static void assertPageInvalid(String page, String size) {
    assertThatThrownBy(() -> LeadRules.page(page, size))
        .isInstanceOf(LeadRules.Invalid.class)
        .hasMessage(LeadRules.PAGE);
  }

  private static Map<String, Object> contact() {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("site", " nammamedmate ");
    body.put("type", "contact");
    body.put("name", " Example Person ");
    body.put("phone", "  ");
    body.put("email", " person@example.com ");
    body.put("subject", "Order issue");
    body.put("message", "Need help");
    body.put("source", "home");
    body.put("notes", "n".repeat(2000));
    body.put("consent", false);
    body.put("companyWebsite", "");
    return body;
  }

  private static Map<String, Object> demo(String phone) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("site", "nammamedmate");
    body.put("type", "demo");
    body.put("name", "Example Person");
    body.put("phone", phone);
    body.put("pharmacyName", "Example Pharmacy");
    body.put("cityPincode", "560001");
    body.put("preferredTime", "Morning");
    return body;
  }

  private static Map<String, Object> earlyAccess() {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("site", "nammamedmate");
    body.put("type", "early-access");
    body.put("name", "Example Person");
    body.put("phone", "call me");
    body.put("pharmacyName", "Example Pharmacy");
    body.put("cityPincode", "560001");
    body.put("monthlySales", "Under 5L");
    return body;
  }

  private static Map<String, Object> pharmacyContact(boolean consent) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("site", "medmatepharmacy");
    body.put("type", "contact");
    body.put("name", "Example Person");
    body.put("phone", "6000000000");
    body.put("subject", "Order issue");
    body.put("message", "Need help");
    body.put("consent", consent);
    return body;
  }

  private static Map<String, Object> partner() {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("site", "medmatepharmacy");
    body.put("type", "pharmacy-partner");
    body.put("name", "Example Partner");
    body.put("phone", "6000000000");
    body.put("pharmacyName", "Example Pharmacy");
    body.put("area", "Indiranagar");
    body.put("city", "Bengaluru");
    body.put("plan", "Growth");
    body.put("preferredTime", "Morning");
    body.put("consent", true);
    return body;
  }

  private static Principal principal(
      UUID id, AccountKind kind, boolean disabled, List<String> subtypes) {
    return new Principal(id, kind, null, disabled, false, null, List.of(), subtypes);
  }
}
