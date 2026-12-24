package in.medmate.pharmacy.infrastructure.identity;

import in.medmate.pharmacy.application.identity.ports.SmsSender;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

@Component
public class RecordingSmsSender implements SmsSender {

  private final ConcurrentHashMap<String, String> codes = new ConcurrentHashMap<>();

  @Override
  public boolean configured() {
    return false;
  }

  @Override
  public void send(String phone, String purpose, String code) {
    codes.put(key(phone, purpose), code);
  }

  public String lastCode(String phone, String purpose) {
    return codes.get(key(phone, purpose));
  }

  private static String key(String phone, String purpose) {
    return phone + ":" + purpose;
  }
}
