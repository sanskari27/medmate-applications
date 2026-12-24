package in.medmate.pharmacy.domain.messages;

import static org.assertj.core.api.Assertions.assertThat;

import in.medmate.pharmacy.domain.messages.ChannelRules.Figures;
import in.medmate.pharmacy.domain.messages.ChannelRules.Tally;
import in.medmate.pharmacy.domain.messages.ChannelRules.Window;
import in.medmate.pharmacy.domain.messages.SentMessage.To;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;

class MessageRulesTest {

  private static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");
  private static final Instant NOON = Instant.parse("2026-12-24T06:30:00Z");

  @Test
  void aReceiverIsMasked() {
    new MessageRules();
    assertThat(MessageRules.masked("asha@shop.in"))
        .startsWith("a")
        .endsWith("@shop.in")
        .doesNotContain("asha");
    assertThat(MessageRules.maskedPhone("+919800011122")).endsWith("1122").doesNotContain("98000");
    assertThat(MessageRules.maskedPhone(null)).isEqualTo("No number");
  }

  @Test
  void staffSearchByNumberOrAddress() {
    assertThat(MessageRules.person("98000 11122")).isEqualTo("+919800011122");
    assertThat(MessageRules.person("Asha@Shop.in")).isEqualTo("asha@shop.in");
    assertThat(MessageRules.person("12")).isNull();
    assertThat(MessageRules.person("asha@")).isNull();
  }

  @Test
  void anEmailKeepsItsTextOnlyWhileItWaits() {
    To to = new To("+919800011122", null, "asha@shop.in", "pharmacy", "1");
    SentMessage row = SentMessage.email("t", to, "Hello\r\nBcc: x@y.co", "Text", NOON);
    assertThat(row.getSubject()).isEqualTo("Hello Bcc: x@y.co");
    assertThat(row.getBody()).isEqualTo("Text");
    row.tried("Down.", NOON.plus(Duration.ofHours(23)));
    assertThat(row.getState()).isEqualTo("waiting");
    assertThat(row.getError()).isEqualTo("Down.");
    assertThat(row.getBody()).isEqualTo("Text");
    row.tried("Down.", NOON.plus(Duration.ofHours(24)));
    assertThat(row.getState()).isEqualTo("failed");
    assertThat(row.getError()).isEqualTo("Down.");
    assertThat(row.getSubject()).isNull();
    assertThat(row.getBody()).isNull();
    assertThat(row.getNextTryAt()).isNull();

    SentMessage nowhere =
        SentMessage.email("t", new To("+919800011122", null, " ", "p", "1"), "S", "B", NOON);
    assertThat(nowhere.getState()).isEqualTo("failed");
    assertThat(nowhere.getBody()).isNull();
  }

  @Test
  void theGapsGrowAndTheLastTryIsAfter24Hours() { // 20 COM-1
    assertThat(MessageRules.nextTry(NOON, 1, NOON)).isEqualTo(NOON.plus(Duration.ofMinutes(2)));
    assertThat(MessageRules.nextTry(NOON, 3, NOON)).isEqualTo(NOON.plus(Duration.ofMinutes(8)));
    assertThat(MessageRules.nextTry(NOON, 90, NOON)).isEqualTo(NOON.plus(Duration.ofHours(3)));
    Instant last = NOON.plus(Duration.ofHours(24));
    assertThat(MessageRules.nextTry(NOON, 12, last.minusSeconds(60))).isEqualTo(last);
    assertThat(MessageRules.nextTry(NOON, 13, last)).isAfter(last);
  }

  @Test
  void theNumbersOfTheWatchAreThoseOfTheDocument() { // 20 AC-2
    new ChannelRules();
    assertThat(ChannelRules.failing(new Tally(3, 10))).contains("3 of 10");
    assertThat(ChannelRules.failing(new Tally(2, 10))).as("20% is not more than 20%").isNull();
    assertThat(ChannelRules.failing(new Tally(9, 9))).as("fewer than 10").isNull();
    assertThat(ChannelRules.unused(0, 0)).as("nobody asked").isNull();
    assertThat(ChannelRules.unused(4, 1)).isNull();
    assertThat(ChannelRules.unused(4, 0)).contains("30 minutes", "4");
  }

  @Test
  void aShareNeverRoundsToNoneOrAll() { // 20 COM-3
    assertThat(ChannelRules.percent(new Tally(0, 0))).isNull();
    assertThat(ChannelRules.percent(new Tally(0, 5))).isZero();
    assertThat(ChannelRules.percent(new Tally(1, 3))).isEqualTo(33);
    assertThat(ChannelRules.percent(new Tally(1, 1000))).isEqualTo(1);
    assertThat(ChannelRules.percent(new Tally(999, 1000))).isEqualTo(99);
    assertThat(ChannelRules.percent(new Tally(5, 5))).isEqualTo(100);
  }

  /** The figures of a channel that is set up and has no open outage. */
  private static String state(
      Tally last15, Tally last24, long stuck, Instant faultAt, Instant success, long faults) {
    return ChannelRules.state(
        new Figures(true, false, last15, last24, stuck, faultAt, success, faults, 0));
  }

  @Test
  void aChannelThatFailsNeverReadsAsWorking() { // 20 COM-3
    Tally none = new Tally(0, 0);
    Instant early = NOON.minus(Duration.ofHours(3));
    assertThat(
            ChannelRules.state(
                new Figures(false, true, none, new Tally(5, 5), 1, NOON, null, 5, 0)))
        .isEqualTo("not_set_up");
    assertThat(
            ChannelRules.state(new Figures(true, true, none, new Tally(0, 9), 0, null, NOON, 0, 0)))
        .as("codes leave, but nobody can use them")
        .isEqualTo("fails");

    assertThat(state(none, none, 0, null, null, 0)).isEqualTo("no_messages");
    assertThat(state(none, new Tally(0, 9), 0, null, NOON, 0)).isEqualTo("works");
    assertThat(state(none, none, 0, null, early, 0)).as("a quiet day").isEqualTo("works");
    assertThat(state(new Tally(1, 5), new Tally(1, 100), 0, null, NOON, 0)).isEqualTo("works");

    assertThat(state(new Tally(5, 5), new Tally(5, 5), 0, null, null, 5))
        .as("5 of 5 codes failed")
        .isEqualTo("fails");
    assertThat(state(new Tally(5, 5), new Tally(5, 200), 0, null, early, 5))
        .as("5 of 5 just now, after a good morning")
        .isEqualTo("fails");
    assertThat(state(none, new Tally(4, 200), 0, null, early, 4))
        .as("the last 4 failed, and then nobody asked")
        .isEqualTo("fails");
    assertThat(state(none, new Tally(1, 1), 0, null, null, 1)).as("1 of 1").isEqualTo("fails");
    assertThat(state(none, none, 0, null, early, 1)).as("failed long ago").isEqualTo("fails");
    assertThat(state(new Tally(1, 1), new Tally(1, 100), 0, null, early, 1))
        .as("one lost phone is no outage")
        .isEqualTo("some_fail");
    assertThat(state(none, new Tally(30, 100), 0, null, NOON, 0)).isEqualTo("some_fail");
    assertThat(state(none, new Tally(1, 100), 0, null, early, 1)).isEqualTo("works");

    assertThat(state(none, new Tally(0, 50), 1, NOON, early, 0))
        .as("the mail server is down, and nothing has failed for good yet")
        .isEqualTo("fails");
    assertThat(state(none, none, 2, NOON, null, 0)).as("it never worked").isEqualTo("fails");
    assertThat(state(none, new Tally(0, 3), 1, early, NOON, 0))
        .as("one did not leave, and others did after it")
        .isEqualTo("some_fail");
  }

  @Test
  void whatIsWrongWithOneReceiverIsNoFaultOfTheChannel() { // 20 COM-3, review R1
    Tally none = new Tally(0, 0);
    assertThat(state(none, new Tally(0, 40), 1, null, NOON, 0))
        .as("one address is refused after 40 emails")
        .isEqualTo("works");
    assertThat(state(new Tally(3, 3), new Tally(3, 203), 0, null, NOON, 0))
        .as("the last 3 phones do not have the app any more")
        .isEqualTo("some_fail");
    assertThat(state(none, new Tally(3, 203), 0, null, NOON, 0)).isEqualTo("works");
    assertThat(state(new Tally(5, 5), new Tally(5, 5), 0, null, null, 0))
        .as("all are refused, so it does not read as working")
        .isEqualTo("some_fail");
    assertThat(state(none, none, 1, null, null, 0)).isEqualTo("some_fail");
  }

  /** Such as a daily limit, a domain that is not verified, or a block for spam. */
  @Test
  void aMailServerThatRefusesThreeReceiversFails() { // 20 COM-3, fix round 3 F1
    Tally morning = new Tally(0, 40);
    for (Instant success : new Instant[] {NOON, null}) {
      assertThat(refused(morning, success, 2)).as("two wrong addresses").isEqualTo("works");
      assertThat(refused(morning, success, 3)).isEqualTo("fails");
      assertThat(refused(new Tally(3, 43), success, 3)).as("after 24 hours").isEqualTo("fails");
    }
  }

  private static String refused(Tally last24, Instant success, long receivers) {
    return ChannelRules.state(
        new Figures(true, false, new Tally(0, 0), last24, 0, null, success, 0, receivers));
  }

  @Test
  void anOutageEndsOnlyOnProof() { // 20 COM-2
    Tally good = new Tally(0, 3);
    assertThat(ChannelRules.worksAgain(true, good, 3)).isTrue();
    assertThat(ChannelRules.worksAgain(true, good, 2)).as("two sign-ins").isFalse();
    assertThat(ChannelRules.worksAgain(false, good, 3)).as("at night").isFalse();
    assertThat(ChannelRules.worksAgain(true, new Tally(5, 10), 3)).as("half fail").isFalse();
    assertThat(ChannelRules.worksAgain(true, new Tally(0, 0), 0)).as("silence").isFalse();
    assertThat(ChannelRules.open(NOON, INDIA)).isTrue();
    assertThat(ChannelRules.open(Instant.parse("2026-12-24T02:29:00Z"), INDIA)).isFalse();
    assertThat(ChannelRules.open(Instant.parse("2026-12-24T16:31:00Z"), INDIA)).isFalse();
  }

  @Test
  void onlyServiceHoursCount() {
    Duration half = Duration.ofMinutes(30);
    Window noon = ChannelRules.inService(NOON, half, INDIA);
    assertThat(ChannelRules.full(noon, half)).isTrue();
    // 08:10 and 22:10 in India: the part outside is cut off.
    Window morning = ChannelRules.inService(Instant.parse("2026-12-24T02:40:00Z"), half, INDIA);
    assertThat(morning.from()).isEqualTo("2026-12-24T02:30:00Z");
    assertThat(ChannelRules.full(morning, half)).isFalse();
    Window evening = ChannelRules.inService(Instant.parse("2026-12-24T16:40:00Z"), half, INDIA);
    assertThat(evening.to()).isEqualTo("2026-12-24T16:30:00Z");
    assertThat(ChannelRules.full(evening, half)).isFalse();
  }
}
