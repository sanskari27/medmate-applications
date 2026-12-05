package in.medmate.pharmacy_server.notifications;

public interface FcmClient {

    void send(String token, String title, String body, String type, String subjectId);
}
