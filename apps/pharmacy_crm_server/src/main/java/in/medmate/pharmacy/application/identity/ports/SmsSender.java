package in.medmate.pharmacy.application.identity.ports;

public interface SmsSender {

  void send(String phone, String purpose, String code);
}
