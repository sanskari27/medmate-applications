package in.medmate.pharmacy_server.orders.stream;

import java.util.concurrent.atomic.AtomicReference;

/** One pending tracking payload. A newer fix replaces the older one. */
public final class FixQueue {

    private final AtomicReference<String> pending = new AtomicReference<>();

    public void offer(String json) {
        pending.set(json);
    }

    public String poll() {
        return pending.getAndSet(null);
    }
}
