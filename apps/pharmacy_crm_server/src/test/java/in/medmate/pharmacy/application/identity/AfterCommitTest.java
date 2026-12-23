package in.medmate.pharmacy.application.identity;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

class AfterCommitTest {

  @Test
  void waitsForTheCommitWhenThereIsATransaction() {
    new AfterCommit();
    AtomicInteger runs = new AtomicInteger();
    AfterCommit.run(runs::incrementAndGet);
    assertThat(runs).hasValue(1);
    TransactionSynchronizationManager.initSynchronization();
    try {
      AfterCommit.run(runs::incrementAndGet);
      assertThat(runs).hasValue(1);
      TransactionSynchronizationManager.getSynchronizations()
          .forEach(TransactionSynchronization::afterCommit);
      assertThat(runs).hasValue(2);
    } finally {
      TransactionSynchronizationManager.clearSynchronization();
    }
  }
}
