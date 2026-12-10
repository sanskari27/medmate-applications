package in.medmate.clinic_server;

public final class Message {
    private Message() {}

    public static String text(String name) {
        return "Hello from " + name;
    }
}
