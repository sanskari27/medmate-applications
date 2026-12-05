package in.medmate.pharmacy_server.notifications;

public class StalePushToken extends RuntimeException {

    public StalePushToken() {
        super("Push token is no longer registered");
    }
}
