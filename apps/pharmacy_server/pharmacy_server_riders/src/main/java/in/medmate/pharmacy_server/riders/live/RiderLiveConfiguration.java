package in.medmate.pharmacy_server.riders.live;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Executor;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@Profile({"local", "prod", "identity-it"})
@EnableScheduling
public class RiderLiveConfiguration {

    @Bean
    RiderLocationIndex riderLocationIndex() {
        return new MemoryRiderLocationIndex();
    }

    @Bean
    LocationBus locationBus() {
        return new InProcessLocationBus();
    }

    @Bean(name = "riderLiveState")
    RiderLive riderLiveState(RiderLocationIndex locations) {
        return new RiderLive(locations);
    }

    /** Google and FCM run here, never on a request thread. A full queue leaves the offer for the scheduler. */
    @Bean(name = "dispatchExecutor")
    Executor dispatchExecutor() {
        return new ThreadPoolExecutor(
                2,
                4,
                30,
                TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(64),
                task -> {
                    Thread thread = new Thread(task, "rider-dispatch");
                    thread.setDaemon(true);
                    return thread;
                },
                new ThreadPoolExecutor.AbortPolicy());
    }
}
