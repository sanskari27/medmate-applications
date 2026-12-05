package in.medmate.pharmacy_server.orders.stream;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class FixQueueTest {

    @Test
    void twoQueuedFixesKeepTheLatest() {
        FixQueue queue = new FixQueue();
        queue.offer("{\"latitude\":1}");
        queue.offer("{\"latitude\":2}");
        assertThat(queue.poll()).isEqualTo("{\"latitude\":2}");
        assertThat(queue.poll()).isNull();
    }
}
