package in.medmate.pharmacy_server.riders.live;

import java.util.UUID;

/** One customer socket watching one order. The ping path only reads these. */
public interface TrackSubscription {

    UUID orderId();

    void onFix(RiderFix fix);
}
