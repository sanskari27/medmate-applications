package in.medmate.pharmacy_server.riders;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import in.medmate.pharmacy_server.identity.access.AccountAuthentication;
import in.medmate.pharmacy_server.identity.access.AccountPrincipal;
import in.medmate.pharmacy_server.identity.access.AccountType;
import in.medmate.pharmacy_server.riders.live.InProcessLocationBus;
import in.medmate.pharmacy_server.riders.live.LocationBus;
import in.medmate.pharmacy_server.riders.live.MemoryRiderLocationIndex;
import in.medmate.pharmacy_server.riders.live.RiderLive;
import in.medmate.pharmacy_server.riders.live.RiderLocationIndex;
import in.medmate.pharmacy_server.riders.web.RiderLocationController;
import in.medmate.pharmacy_server.riders.web.RiderLocationService;
import in.medmate.pharmacy_server.shared.error.ApiExceptionHandler;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@WebMvcTest(controllers = RiderLocationController.class)
@AutoConfigureMockMvc(addFilters = false)
@ActiveProfiles("identity-it")
@Import({ApiExceptionHandler.class, RiderLocationService.class, RiderLocationControllerTest.LiveBeans.class})
class RiderLocationControllerTest {

    private static final UUID RIDER = UUID.fromString("00000000-0000-4000-8000-0000000000aa");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private RiderLive live;

    @Autowired
    private RiderLocationIndex locations;

    @org.junit.jupiter.api.BeforeEach
    void reset() {
        live.goOffline(RIDER);
        locations.remove(RIDER);
    }

    @Test
    void anOfflineRiderIsToldToGoOnlineAgain() throws Exception {
        mvc.perform(post("/api/v1/rider/location")
                        .with(rider())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"latitude\":12.9,\"longitude\":77.6}"))
                .andExpect(status().isConflict());
    }

    @Test
    void aSecondPingInsideTwoSecondsIsRejected() throws Exception {
        live.goOnline(RIDER);
        mvc.perform(post("/api/v1/rider/location")
                        .with(rider())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"latitude\":12.9,\"longitude\":77.6}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nextPingSeconds").value(10));
        mvc.perform(post("/api/v1/rider/location")
                        .with(rider())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"latitude\":12.91,\"longitude\":77.61}"))
                .andExpect(status().isTooManyRequests());
    }

    private static RequestPostProcessor rider() {
        AccountPrincipal principal = new AccountPrincipal(
                RIDER,
                "919800000000",
                AccountType.RIDER,
                "Rae",
                false,
                null,
                null,
                null,
                null,
                null,
                Set.of(),
                Set.of(),
                false,
                null);
        Authentication authentication = new AccountAuthentication(principal);
        return request -> {
            request.setUserPrincipal(authentication);
            return request;
        };
    }

    @org.springframework.boot.test.context.TestConfiguration
    static class LiveBeans {
        @Bean
        RiderLocationIndex riderLocationIndex() {
            return new MemoryRiderLocationIndex();
        }

        @Bean
        LocationBus locationBus() {
            return new InProcessLocationBus();
        }

        @Bean
        RiderLive riderLive(RiderLocationIndex index) {
            return new RiderLive(index);
        }

        @Bean
        Clock clock() {
            return Clock.fixed(Instant.parse("2026-06-01T00:00:00Z"), ZoneOffset.UTC);
        }
    }
}
