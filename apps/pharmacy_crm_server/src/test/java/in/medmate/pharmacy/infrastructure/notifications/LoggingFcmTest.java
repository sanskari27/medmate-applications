package in.medmate.pharmacy.infrastructure.notifications;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import in.medmate.pharmacy.application.notifications.Notice;
import in.medmate.pharmacy.domain.notifications.Audience;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

class LoggingFcmTest {

  @Test
  void missingCredentialsLogOnceAndAPresentValueAcceptsWithoutTheToken() {
    Logger logger = (Logger) LoggerFactory.getLogger(LoggingFcm.class);
    Level previous = logger.getLevel();
    ListAppender<ILoggingEvent> events = new ListAppender<>();
    events.start();
    logger.addAppender(events);
    logger.setLevel(Level.INFO);
    String secret = "device-token-should-stay-out-of-logs";
    Notice notice =
        new Notice(UUID.randomUUID(), Audience.CUSTOMER, "care_reminder", "Time", secret, "dose-1");
    try {
      LoggingFcm missing = new LoggingFcm(null);
      assertThat(missing.configured()).isFalse();
      assertThatCode(() -> missing.send(notice)).doesNotThrowAnyException();
      assertThat(new LoggingFcm("  ").configured()).isFalse();
      LoggingFcm ready = new LoggingFcm("{ }");
      assertThat(ready.configured()).isTrue();
      assertThat(ready.send(notice)).isFalse();
      assertThat(events.list)
          .filteredOn(event -> event.getFormattedMessage().contains("push skipped"))
          .hasSize(2);
      assertThat(events.list)
          .filteredOn(event -> event.getFormattedMessage().contains("push not sent"))
          .singleElement()
          .extracting(ILoggingEvent::getFormattedMessage)
          .isEqualTo("push not sent type=care_reminder id=dose-1");
      assertThat(events.list).noneMatch(event -> event.getFormattedMessage().contains(secret));
      assertThat(events.list).noneMatch(event -> event.getFormattedMessage().contains("{ }"));
    } finally {
      logger.detachAppender(events);
      logger.setLevel(previous);
    }
  }
}
