package in.medmate.pharmacy_server.notifications;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.messaging.AndroidConfig;
import com.google.firebase.messaging.ApnsConfig;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.Message;
import com.google.firebase.messaging.MessagingErrorCode;
import com.google.firebase.messaging.Notification;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;

public final class FirebaseFcmClient implements FcmClient {

    private static final String APP = "medmate-fcm";

    private final FirebaseMessaging messaging;

    public FirebaseFcmClient(String credentialsJson) {
        try {
            FirebaseOptions options = FirebaseOptions.builder()
                    .setCredentials(GoogleCredentials.fromStream(
                            new ByteArrayInputStream(credentialsJson.getBytes(StandardCharsets.UTF_8))))
                    .build();
            FirebaseApp app;
            synchronized (FirebaseFcmClient.class) {
                app = existing();
                if (app == null) {
                    app = FirebaseApp.initializeApp(options, APP);
                }
            }
            this.messaging = FirebaseMessaging.getInstance(app);
        } catch (IOException exception) {
            throw new IllegalStateException("FCM credentials could not be read", exception);
        }
    }

    @Override
    public void send(String token, String title, String body, String type, String subjectId) {
        send(token, title, body, type, subjectId, Map.of(), false);
    }

    @Override
    public void send(
            String token,
            String title,
            String body,
            String type,
            String subjectId,
            Map<String, String> data,
            boolean highPriority) {
        Message.Builder builder = Message.builder()
                .setToken(token)
                .setNotification(
                        Notification.builder().setTitle(title).setBody(body).build())
                .putData("type", type)
                .putData("id", subjectId);
        if (data != null) {
            data.forEach(builder::putData);
        }
        if (highPriority) {
            builder.setAndroidConfig(AndroidConfig.builder()
                    .setPriority(AndroidConfig.Priority.HIGH)
                    .build());
            builder.setApnsConfig(
                    ApnsConfig.builder().putHeader("apns-priority", "10").build());
        }
        try {
            messaging.send(builder.build());
        } catch (FirebaseMessagingException exception) {
            MessagingErrorCode code = exception.getMessagingErrorCode();
            if (code == MessagingErrorCode.UNREGISTERED || code == MessagingErrorCode.INVALID_ARGUMENT) {
                throw new StalePushToken();
            }
            throw new IllegalStateException("FCM send failed", exception);
        }
    }

    private static FirebaseApp existing() {
        try {
            return FirebaseApp.getInstance(APP);
        } catch (IllegalStateException missing) {
            return null;
        }
    }
}
