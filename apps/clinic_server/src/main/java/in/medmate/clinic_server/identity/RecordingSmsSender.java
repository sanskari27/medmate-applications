package in.medmate.clinic_server.identity;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

@Component
@Profile({"local", "prod", "it"})
public class RecordingSmsSender implements SmsSender {

    private static final Logger log = LoggerFactory.getLogger(RecordingSmsSender.class);

    private final boolean local;
    private final CopyOnWriteArrayList<Message> messages = new CopyOnWriteArrayList<>();

    public RecordingSmsSender(Environment environment) {
        this.local = Arrays.asList(environment.getActiveProfiles()).contains("local");
    }

    @Override
    public void send(String phone, String code, OtpPurpose purpose) {
        messages.add(new Message(phone, code));
        if (local) {
            log.info("OTP for {} purpose {} is {}", phone, purpose.wire(), code);
            return;
        }
        log.info("OTP recorded for {} purpose {}", phone, purpose.wire());
    }

    public String latestCode(String phone) {
        for (int index = messages.size() - 1; index >= 0; index--) {
            Message message = messages.get(index);
            if (message.phone().equals(phone)) {
                return message.code();
            }
        }
        return null;
    }

    public List<Message> messages() {
        return List.copyOf(messages);
    }

    public record Message(String phone, String code) {}
}
