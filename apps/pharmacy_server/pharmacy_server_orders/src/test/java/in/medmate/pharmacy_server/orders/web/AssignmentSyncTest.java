package in.medmate.pharmacy_server.orders.web;

import static org.assertj.core.api.Assertions.assertThat;

import in.medmate.pharmacy_server.orders.OrderAssignmentChanged;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

class AssignmentSyncTest {

    @Test
    void aRolledBackAssignmentIsNotApplied() throws Exception {
        TransactionalEventListener listener = AssignmentSync.class
                .getMethod("on", OrderAssignmentChanged.class)
                .getAnnotation(TransactionalEventListener.class);
        assertThat(listener.phase()).isEqualTo(TransactionPhase.AFTER_COMMIT);
        assertThat(listener.fallbackExecution()).isFalse();
    }
}
