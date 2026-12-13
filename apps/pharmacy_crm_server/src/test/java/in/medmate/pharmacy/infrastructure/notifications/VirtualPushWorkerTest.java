package in.medmate.pharmacy.infrastructure.notifications;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;

class VirtualPushWorkerTest {

  @Test
  void runsTheJobOnAnotherThread() throws Exception {
    CountDownLatch done = new CountDownLatch(1);
    AtomicBoolean otherThread = new AtomicBoolean();
    Thread caller = Thread.currentThread();
    new VirtualPushWorker()
        .execute(
            () -> {
              otherThread.set(Thread.currentThread() != caller);
              done.countDown();
            });
    assertThat(done.await(2, TimeUnit.SECONDS)).isTrue();
    assertThat(otherThread.get()).isTrue();
  }
}
