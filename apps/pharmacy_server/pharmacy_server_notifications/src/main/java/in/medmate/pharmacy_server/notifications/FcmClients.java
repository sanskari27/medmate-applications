package in.medmate.pharmacy_server.notifications;

public final class FcmClients {

    private FcmClients() {}

    public static FcmClient create(String credentialsJson) {
        if (credentialsJson == null || credentialsJson.isBlank()) {
            return new LoggingFcmClient();
        }
        return new FirebaseFcmClient(credentialsJson);
    }
}
