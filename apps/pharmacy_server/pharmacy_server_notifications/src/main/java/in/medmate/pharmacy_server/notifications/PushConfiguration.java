package in.medmate.pharmacy_server.notifications;

import java.util.concurrent.Executor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

@Configuration
@Profile({"local", "prod", "identity-it"})
public class PushConfiguration {

    private static final Logger log = LoggerFactory.getLogger(PushConfiguration.class);

    @Bean
    Executor pushExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setThreadNamePrefix("push-");
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(2);
        executor.setQueueCapacity(200);
        executor.setRejectedExecutionHandler((task, pool) -> log.warn("Push queue is full; the notice was dropped"));
        executor.initialize();
        return executor;
    }

    @Bean
    FcmClient fcmClient(@Value("${medmate.fcm.credentials-json:}") String credentialsJson) {
        return FcmClients.create(credentialsJson);
    }
}
