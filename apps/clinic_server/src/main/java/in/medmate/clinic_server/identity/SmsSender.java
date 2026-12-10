package in.medmate.clinic_server.identity;

public interface SmsSender {

    void send(String phone, String code, OtpPurpose purpose);
}
