package in.medmate.pharmacy.domain.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import in.medmate.pharmacy.domain.support.SupportRules.Invalid;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.Principal;
import java.lang.reflect.Constructor;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SupportRulesTest {

  private static final UUID PHARMACY = UUID.randomUUID();

  @Test
  void keysDoNotLetPharmacyStaffOpenOrRead() {
    Principal staff =
        person(
            AccountKind.PHARMACY_STAFF,
            false,
            "approved",
            PHARMACY,
            List.of("support:read", "support:write"),
            List.of());
    assertThat(SupportRules.readFaqs(staff)).isFalse();
    assertThat(SupportRules.faqEditor(staff)).isFalse();
    assertThat(SupportRules.desk(staff)).isFalse();
    assertThat(SupportRules.openCase(staff)).isFalse();
    assertThat(SupportRules.listCases(staff)).isFalse();
    assertThat(SupportRules.readCase(staff, PHARMACY, staff.accountId())).isFalse();
    assertThat(SupportRules.reply(staff, PHARMACY, staff.accountId())).isFalse();
    assertThat(SupportRules.claim(staff)).isFalse();
    assertThat(SupportRules.approvedOwner(staff)).isFalse();
  }

  @Test
  void audienceRejectsNullAndDisabledAndAcceptsTheDesk() {
    Principal admin = person(AccountKind.ADMIN, false, null, null, List.of(), List.of());
    Principal disabled = person(AccountKind.ADMIN, true, null, null, List.of(), List.of());
    Principal support =
        person(AccountKind.PLATFORM_STAFF, false, null, null, List.of(), List.of("support"));
    Principal both =
        person(
            AccountKind.PLATFORM_STAFF,
            false,
            null,
            null,
            List.of(),
            List.of("finance", "support"));
    Principal sales =
        person(AccountKind.PLATFORM_STAFF, false, null, null, List.of(), List.of("sales"));
    Principal bare = person(AccountKind.PLATFORM_STAFF, false, null, null, List.of(), List.of());
    assertThat(SupportRules.readFaqs(null)).isFalse();
    assertThat(SupportRules.listCases(null)).isFalse();
    assertThat(SupportRules.openCase(null)).isFalse();
    assertThat(SupportRules.reply(null, null, null)).isFalse();
    assertThat(SupportRules.claim(null)).isFalse();
    assertThat(SupportRules.readCase(null, null, null)).isFalse();
    assertThat(SupportRules.faqEditor(disabled)).isFalse();
    assertThat(SupportRules.desk(disabled)).isFalse();
    assertThat(SupportRules.listCases(disabled)).isFalse();
    assertThat(SupportRules.faqEditor(admin)).isTrue();
    assertThat(SupportRules.desk(admin)).isTrue();
    assertThat(SupportRules.readFaqs(admin)).isTrue();
    assertThat(SupportRules.listCases(admin)).isTrue();
    assertThat(SupportRules.openCase(admin)).isFalse();
    assertThat(SupportRules.readCase(admin, null, UUID.randomUUID())).isTrue();
    assertThat(SupportRules.reply(admin, null, UUID.randomUUID())).isFalse();
    assertThat(SupportRules.claim(admin)).isFalse();
    assertThat(SupportRules.faqEditor(support)).isTrue();
    assertThat(SupportRules.desk(both)).isTrue();
    assertThat(SupportRules.claim(support)).isTrue();
    assertThat(SupportRules.reply(support, PHARMACY, UUID.randomUUID())).isTrue();
    assertThat(SupportRules.readFaqs(sales)).isFalse();
    assertThat(SupportRules.listCases(sales)).isFalse();
    assertThat(SupportRules.claim(sales)).isFalse();
    assertThat(SupportRules.reply(sales, null, sales.accountId())).isFalse();
    assertThat(SupportRules.readCase(sales, null, sales.accountId())).isFalse();
    assertThat(SupportRules.desk(bare)).isFalse();
    assertThat(SupportRules.claim(bare)).isFalse();
  }

  @Test
  void ownerCustomerAndRiderSeeOnlyTheirCases() {
    Principal owner =
        person(AccountKind.PHARMACY_OWNER, false, "approved", PHARMACY, List.of(), List.of());
    Principal pending =
        person(
            AccountKind.PHARMACY_OWNER,
            false,
            "pending_compliance",
            PHARMACY,
            List.of(),
            List.of());
    Principal noShop =
        person(AccountKind.PHARMACY_OWNER, false, "approved", null, List.of(), List.of());
    Principal disabledOwner =
        person(AccountKind.PHARMACY_OWNER, true, "approved", PHARMACY, List.of(), List.of());
    Principal customer = person(AccountKind.CUSTOMER, false, null, null, List.of(), List.of());
    Principal rider = person(AccountKind.RIDER, false, null, null, List.of(), List.of());
    UUID other = UUID.randomUUID();

    assertThat(SupportRules.approvedOwner(owner)).isTrue();
    assertThat(SupportRules.approvedOwner(pending)).isFalse();
    assertThat(SupportRules.approvedOwner(noShop)).isFalse();
    assertThat(SupportRules.readFaqs(owner)).isTrue();
    assertThat(SupportRules.faqEditor(owner)).isFalse();
    assertThat(SupportRules.openCase(owner)).isTrue();
    assertThat(SupportRules.listCases(owner)).isTrue();
    assertThat(SupportRules.readCase(owner, PHARMACY, other)).isTrue();
    assertThat(SupportRules.readCase(owner, other, owner.accountId())).isFalse();
    assertThat(SupportRules.readCase(owner, null, owner.accountId())).isFalse();
    assertThat(SupportRules.reply(owner, PHARMACY, other)).isTrue();
    assertThat(SupportRules.reply(owner, other, owner.accountId())).isFalse();
    assertThat(SupportRules.claim(owner)).isFalse();
    assertThat(SupportRules.openCase(pending)).isFalse();
    assertThat(SupportRules.listCases(pending)).isFalse();
    assertThat(SupportRules.readFaqs(pending)).isFalse();
    assertThat(SupportRules.openCase(noShop)).isFalse();
    assertThat(SupportRules.listCases(disabledOwner)).isFalse();
    assertThat(SupportRules.openCase(customer)).isTrue();
    assertThat(SupportRules.listCases(customer)).isTrue();
    assertThat(SupportRules.readFaqs(customer)).isFalse();
    assertThat(SupportRules.readCase(customer, null, customer.accountId())).isTrue();
    assertThat(SupportRules.readCase(customer, null, other)).isFalse();
    assertThat(SupportRules.readCase(customer, PHARMACY, customer.accountId())).isFalse();
    assertThat(SupportRules.reply(customer, null, customer.accountId())).isTrue();
    assertThat(SupportRules.claim(customer)).isFalse();
    assertThat(SupportRules.openCase(rider)).isTrue();
    assertThat(SupportRules.listCases(rider)).isTrue();
    assertThat(SupportRules.readCase(rider, null, rider.accountId())).isTrue();
    assertThat(SupportRules.reply(rider, null, rider.accountId())).isTrue();
    assertThat(SupportRules.readFaqs(rider)).isFalse();
  }

  @Test
  void faqTextOrderAndPage() throws Exception {
    SupportRules.FaqText created =
        SupportRules.faq(
            Map.of("question", "  How?  ", "answer", "  Open it.  ", "published", false), false);
    assertThat(created.question()).isEqualTo("How?");
    assertThat(created.answer()).isEqualTo("Open it.");
    assertThat(created.published()).isTrue();
    assertThat(
            SupportRules.faq(Map.of("question", "Q", "answer", "A", "published", false), true)
                .published())
        .isFalse();
    assertThat(
            SupportRules.faq(Map.of("question", "Q", "answer", "A", "published", true), true)
                .published())
        .isTrue();
    assertInvalid(() -> SupportRules.faq(null, false), SupportRules.QUESTION_REQUIRED);
    assertInvalid(
        () -> SupportRules.faq(Map.of("answer", "A"), false), SupportRules.QUESTION_REQUIRED);
    assertInvalid(
        () -> SupportRules.faq(Map.of("question", "  ", "answer", "A"), false),
        SupportRules.QUESTION_REQUIRED);
    assertInvalid(
        () -> SupportRules.faq(Map.of("question", "q".repeat(301), "answer", "A"), false),
        SupportRules.QUESTION_LONG);
    assertThat(
            SupportRules.faq(Map.of("question", "q".repeat(300), "answer", "A"), false).question())
        .hasSize(300);
    assertInvalid(
        () -> SupportRules.faq(Map.of("question", "Q", "answer", 1), false),
        SupportRules.ANSWER_REQUIRED);
    assertInvalid(
        () -> SupportRules.faq(Map.of("question", "Q", "answer", " "), false),
        SupportRules.ANSWER_REQUIRED);
    assertInvalid(
        () -> SupportRules.faq(Map.of("question", "Q", "answer", "a".repeat(4001)), false),
        SupportRules.ANSWER_LONG);
    assertThat(
            SupportRules.faq(Map.of("question", "Q", "answer", "a".repeat(4000)), false).answer())
        .hasSize(4000);
    assertInvalid(
        () -> SupportRules.faq(Map.of("question", "Q", "answer", "A"), true),
        SupportRules.PUBLISHED);
    assertInvalid(
        () -> SupportRules.faq(Map.of("question", "Q", "answer", "A", "published", "yes"), true),
        SupportRules.PUBLISHED);

    UUID first = UUID.randomUUID();
    UUID second = UUID.randomUUID();
    assertThat(
            SupportRules.order(
                Map.of("ids", List.of(second.toString(), "  " + first + "  ")),
                List.of(first, second)))
        .containsExactly(second, first);
    assertThat(SupportRules.order(Map.of("ids", List.of()), List.of())).isEmpty();
    assertInvalid(() -> SupportRules.order(null, List.of()), SupportRules.ORDER);
    assertInvalid(() -> SupportRules.order(Map.of("ids", "nope"), List.of()), SupportRules.ORDER);
    assertInvalid(
        () -> SupportRules.order(Map.of("ids", List.of(1)), List.of()), SupportRules.ORDER);
    assertInvalid(
        () -> SupportRules.order(Map.of("ids", List.of("not-a-uuid")), List.of()),
        SupportRules.ORDER);
    assertInvalid(
        () -> SupportRules.order(Map.of("ids", List.of(first.toString())), List.of(first, second)),
        SupportRules.ORDER);
    assertInvalid(
        () ->
            SupportRules.order(
                Map.of("ids", List.of(first.toString(), UUID.randomUUID().toString())),
                List.of(first, second)),
        SupportRules.ORDER);
    assertInvalid(
        () ->
            SupportRules.order(
                Map.of("ids", List.of(first.toString(), first.toString())), List.of(first, second)),
        SupportRules.ORDER);

    SupportRules.Page defaults = SupportRules.page(null, "  ");
    assertThat(defaults.page()).isEqualTo(1);
    assertThat(defaults.size()).isEqualTo(25);
    assertThat(SupportRules.page("  2 ", " 3 ").page()).isEqualTo(2);
    assertThat(SupportRules.page("1", "100").size()).isEqualTo(100);
    assertInvalid(() -> SupportRules.page("0", "25"), SupportRules.PAGE);
    assertInvalid(() -> SupportRules.page("1", "0"), SupportRules.PAGE);
    assertInvalid(() -> SupportRules.page("1", "101"), SupportRules.PAGE);
    assertInvalid(() -> SupportRules.page("abc", "1"), SupportRules.PAGE);
    assertInvalid(() -> SupportRules.page("2147483647", "2"), SupportRules.PAGE);
    assertInvalid(() -> SupportRules.page("1", "999999999999"), SupportRules.PAGE);

    Constructor<?> constructor = SupportRules.class.getDeclaredConstructor();
    constructor.setAccessible(true);
    constructor.newInstance();
    assertThat(new Invalid(SupportRules.KIND).conflict()).isFalse();
    assertThat(new Invalid(SupportRules.PICKED, true).conflict()).isTrue();
  }

  @Test
  void draftsKeepASafeReferenceAndIgnoreChatExtras() {
    SupportRules.Draft chat =
        SupportRules.open(
            Map.of(
                "kind", " chat ",
                "subject", "  Need a person  ",
                "category", "Nope",
                "details", "d".repeat(5000),
                "orderId", " ORD-1 ",
                "billNumber", " "),
            AccountKind.PHARMACY_OWNER);
    assertThat(chat.kind()).isEqualTo("chat");
    assertThat(chat.subject()).isEqualTo("Need a person");
    assertThat(chat.category()).isEqualTo("Live chat");
    assertThat(chat.details()).isNull();
    assertThat(chat.orderId()).isEqualTo("ORD-1");
    assertThat(chat.billNumber()).isNull();

    SupportRules.Draft ticket =
        SupportRules.open(
            Map.of(
                "kind", "ticket",
                "subject", "s".repeat(140),
                "category", " Billing ",
                "details", "  One line.  ",
                "billNumber", "B-9"),
            AccountKind.PHARMACY_OWNER);
    assertThat(ticket.category()).isEqualTo("Billing");
    assertThat(ticket.details()).isEqualTo("One line.");
    assertThat(ticket.subject()).hasSize(140);
    assertThat(ticket.orderId()).isNull();
    assertThat(ticket.billNumber()).isEqualTo("B-9");
    assertThat(SupportRules.open(ticket("Orders", ""), AccountKind.CUSTOMER).details()).isNull();
    assertThat(SupportRules.open(ticket("Payout", null), AccountKind.RIDER).category())
        .isEqualTo("Payout");
    assertThat(SupportRules.open(ticket("Inventory", null), null).category())
        .isEqualTo("Inventory");

    assertInvalid(() -> SupportRules.open(null, AccountKind.PHARMACY_OWNER), SupportRules.KIND);
    assertInvalid(
        () ->
            SupportRules.open(Map.of("kind", "Ticket", "subject", "S"), AccountKind.PHARMACY_OWNER),
        SupportRules.KIND);
    assertInvalid(
        () -> SupportRules.open(Map.of("kind", "   ", "subject", "S"), AccountKind.PHARMACY_OWNER),
        SupportRules.KIND);
    assertInvalid(
        () -> SupportRules.open(Map.of("kind", 1, "subject", "S"), AccountKind.PHARMACY_OWNER),
        SupportRules.KIND);
    assertInvalid(
        () ->
            SupportRules.open(Map.of("kind", "ticket", "subject", " "), AccountKind.PHARMACY_OWNER),
        SupportRules.SUBJECT_REQUIRED);
    assertInvalid(
        () -> SupportRules.open(Map.of("kind", "ticket", "subject", 1), AccountKind.PHARMACY_OWNER),
        SupportRules.SUBJECT_REQUIRED);
    assertInvalid(
        () ->
            SupportRules.open(
                Map.of("kind", "ticket", "subject", "s".repeat(141), "category", "Billing"),
                AccountKind.PHARMACY_OWNER),
        SupportRules.SUBJECT_LONG);
    assertInvalid(
        () -> SupportRules.open(ticket("Inventory", null), AccountKind.CUSTOMER),
        SupportRules.CATEGORY);
    assertInvalid(
        () -> SupportRules.open(ticket("Billing", null), AccountKind.RIDER), SupportRules.CATEGORY);
    assertInvalid(
        () ->
            SupportRules.open(Map.of("kind", "ticket", "subject", "S"), AccountKind.PHARMACY_OWNER),
        SupportRules.CATEGORY);
    assertInvalid(
        () ->
            SupportRules.open(
                Map.of("kind", "ticket", "subject", "S", "category", "  "),
                AccountKind.PHARMACY_OWNER),
        SupportRules.CATEGORY);
    assertInvalid(
        () ->
            SupportRules.open(
                Map.of("kind", "chat", "subject", "S", "orderId", "has space"),
                AccountKind.PHARMACY_OWNER),
        SupportRules.ORDER_REF);
    assertInvalid(
        () -> SupportRules.open(ref("orderId", 12), AccountKind.PHARMACY_OWNER),
        SupportRules.ORDER_REF);
    assertInvalid(
        () -> SupportRules.open(ref("orderId", "A".repeat(41)), AccountKind.PHARMACY_OWNER),
        SupportRules.ORDER_REF);
    Map<String, Object> nullOrder = ref("orderId", null);
    assertThat(SupportRules.open(nullOrder, AccountKind.PHARMACY_OWNER).orderId()).isNull();
    assertInvalid(
        () -> SupportRules.open(ref("billNumber", "bad_ref"), AccountKind.PHARMACY_OWNER),
        SupportRules.BILL_REF);
    assertInvalid(
        () -> SupportRules.open(ticket("Other", "d".repeat(4001)), AccountKind.PHARMACY_OWNER),
        SupportRules.DETAILS_LONG);
    Map<String, Object> number = ticket("Other", null);
    number.put("details", 4);
    assertInvalid(() -> SupportRules.open(number, AccountKind.CUSTOMER), SupportRules.DETAILS_LONG);
    assertThat(SupportRules.open(ticket("Other", "d".repeat(4000)), AccountKind.CUSTOMER).details())
        .hasSize(4000);
    assertThat(SupportRules.ticket(4)).isEqualTo("TKT-4");
  }

  @Test
  void captionsStatusAndImageBytes() {
    assertThat(SupportRules.caption(Map.of("text", "  Hello  "), false)).isEqualTo("Hello");
    assertThat(SupportRules.caption(Map.of(), true)).isEmpty();
    assertThat(SupportRules.captionText(null, true)).isEmpty();
    assertThat(SupportRules.captionText("   ", true)).isEmpty();
    assertThat(SupportRules.captionText("m".repeat(4000), false)).hasSize(4000);
    Map<String, Object> nullText = new LinkedHashMap<>();
    nullText.put("text", null);
    assertInvalid(() -> SupportRules.caption(null, false), SupportRules.MESSAGE_REQUIRED);
    assertInvalid(() -> SupportRules.caption(Map.of(), false), SupportRules.MESSAGE_REQUIRED);
    assertInvalid(() -> SupportRules.caption(nullText, false), SupportRules.MESSAGE_REQUIRED);
    assertInvalid(
        () -> SupportRules.caption(Map.of("text", 1), false), SupportRules.MESSAGE_REQUIRED);
    assertInvalid(
        () -> SupportRules.caption(Map.of("text", " "), false), SupportRules.MESSAGE_REQUIRED);
    assertInvalid(
        () -> SupportRules.captionText("m".repeat(4001), true), SupportRules.MESSAGE_LONG);
    assertThatCode(() -> SupportRules.claimStatus("waiting")).doesNotThrowAnyException();
    assertThatCode(() -> SupportRules.writable("waiting")).doesNotThrowAnyException();
    assertThatCode(() -> SupportRules.writable("open")).doesNotThrowAnyException();
    assertConflict(() -> SupportRules.claimStatus("open"), SupportRules.PICKED);
    assertConflict(() -> SupportRules.claimStatus("resolved"), SupportRules.PICKED);
    assertConflict(() -> SupportRules.writable("resolved"), SupportRules.RESOLVED);

    assertThat(SupportRules.imageType(jpeg())).isEqualTo("image/jpeg");
    assertThat(SupportRules.imageType(png())).isEqualTo("image/png");
    assertThat(SupportRules.imageType(webp())).isEqualTo("image/webp");
    assertInvalid(() -> SupportRules.imageType(null), SupportRules.PHOTO_TYPE);
    assertInvalid(() -> SupportRules.imageType(new byte[0]), SupportRules.PHOTO_TYPE);
    assertInvalid(
        () -> SupportRules.imageType(new byte[] {'G', 'I', 'F', '8', '9', 'a'}),
        SupportRules.PHOTO_TYPE);
    byte[] huge = new byte[SupportRules.PHOTO_MAX + 1];
    huge[0] = (byte) 0xff;
    assertInvalid(() -> SupportRules.imageType(huge), SupportRules.PHOTO_LARGE);
    rejectMutations(jpeg(), 3, new int[] {0, 1, 2});
    rejectMutations(png(), 8, new int[] {0, 1, 2, 3, 4, 5, 6, 7});
    rejectMutations(webp(), 12, new int[] {0, 1, 2, 3, 8, 9, 10, 11});
  }

  private static void rejectMutations(byte[] ok, int length, int[] indexes) {
    assertInvalid(
        () -> SupportRules.imageType(java.util.Arrays.copyOf(ok, length - 1)),
        SupportRules.PHOTO_TYPE);
    for (int index : indexes) {
      byte[] broken = ok.clone();
      broken[index] = (byte) (broken[index] + 1);
      assertInvalid(() -> SupportRules.imageType(broken), SupportRules.PHOTO_TYPE);
    }
  }

  private static Map<String, Object> ticket(String category, String details) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("kind", "ticket");
    body.put("subject", "S");
    body.put("category", category);
    if (details != null) {
      body.put("details", details);
    }
    return body;
  }

  private static Map<String, Object> ref(String key, Object value) {
    Map<String, Object> body = ticket("Other", null);
    body.put(key, value);
    return body;
  }

  private static byte[] jpeg() {
    return new byte[] {(byte) 0xff, (byte) 0xd8, (byte) 0xff};
  }

  private static byte[] png() {
    return new byte[] {(byte) 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a};
  }

  private static byte[] webp() {
    byte[] body = new byte[12];
    body[0] = 'R';
    body[1] = 'I';
    body[2] = 'F';
    body[3] = 'F';
    body[8] = 'W';
    body[9] = 'E';
    body[10] = 'B';
    body[11] = 'P';
    return body;
  }

  private static Principal person(
      AccountKind kind,
      boolean disabled,
      String status,
      UUID pharmacyId,
      List<String> permissions,
      List<String> subtypes) {
    return new Principal(
        UUID.randomUUID(), kind, pharmacyId, disabled, false, status, permissions, subtypes);
  }

  private static void assertInvalid(Runnable call, String message) {
    assertThatThrownBy(call::run)
        .isInstanceOf(Invalid.class)
        .hasMessage(message)
        .extracting(error -> ((Invalid) error).conflict())
        .isEqualTo(false);
  }

  private static void assertConflict(Runnable call, String message) {
    assertThatThrownBy(call::run)
        .isInstanceOf(Invalid.class)
        .hasMessage(message)
        .extracting(error -> ((Invalid) error).conflict())
        .isEqualTo(true);
  }
}
