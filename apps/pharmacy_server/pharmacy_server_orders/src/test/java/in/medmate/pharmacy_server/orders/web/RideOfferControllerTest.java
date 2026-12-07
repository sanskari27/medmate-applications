package in.medmate.pharmacy_server.orders.web;

import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import in.medmate.pharmacy_server.identity.access.AccountAuthentication;
import in.medmate.pharmacy_server.identity.access.AccountPrincipal;
import in.medmate.pharmacy_server.identity.access.AccountType;
import in.medmate.pharmacy_server.orders.OrderRules;
import in.medmate.pharmacy_server.orders.maps.RoadMatrix;
import in.medmate.pharmacy_server.orders.store.OrderStore;
import in.medmate.pharmacy_server.orders.store.RiderRideOfferStore;
import in.medmate.pharmacy_server.riders.RiderWorkRates;
import in.medmate.pharmacy_server.riders.live.MemoryRiderLocationIndex;
import in.medmate.pharmacy_server.riders.live.RiderFix;
import in.medmate.pharmacy_server.riders.live.RiderLive;
import in.medmate.pharmacy_server.riders.live.RiderLocationIndex;
import in.medmate.pharmacy_server.riders.live.RiderLocationRules;
import in.medmate.pharmacy_server.riders.store.RiderWorkRatesStore;
import in.medmate.pharmacy_server.shared.error.ApiExceptionHandler;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class RideOfferControllerTest {

    private static final Instant NOW = Instant.parse("2026-03-01T12:00:00Z");
    private static final UUID RIDER = UUID.fromString("00000000-0000-4000-8000-0000000000aa");
    private static final UUID NEAR = UUID.fromString("00000000-0000-4000-8000-000000000001");
    private static final UUID FAR = UUID.fromString("00000000-0000-4000-8000-000000000002");
    private static final double LAT = 12.9716;
    private static final double LNG = 77.5946;
    private static final double NEAR_LAT = 12.9750;
    private static final double FAR_LAT = 13.0500;

    private final RiderRideOfferStore offers = Mockito.mock(RiderRideOfferStore.class);
    private final OrderStore orders = Mockito.mock(OrderStore.class);
    private final RiderOrderService riderOrders = Mockito.mock(RiderOrderService.class);
    private final RiderLocationIndex locations = new MemoryRiderLocationIndex();
    private final RiderLive live = new RiderLive(locations);
    private final RiderWorkRatesStore rates = Mockito.mock(RiderWorkRatesStore.class);
    private final RoadMatrix roads = (origins, destination) -> Optional.of(List.of(new RoadMatrix.Leg(0, 3700, 900)));
    private final MockMvc mvc;

    RideOfferControllerTest() {
        ObjectMapper mapper = new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        RideOfferService service = new RideOfferService(
                offers,
                orders,
                riderOrders,
                locations,
                live,
                new DispatchSettings(new org.springframework.core.env.StandardEnvironment()),
                roads,
                rates,
                Clock.fixed(NOW, ZoneOffset.UTC));
        mvc = MockMvcBuilders.standaloneSetup(new RideOfferController(service))
                .setControllerAdvice(new ApiExceptionHandler())
                .setMessageConverters(new MappingJackson2HttpMessageConverter(mapper))
                .build();
    }

    @BeforeEach
    void onlineNearThePharmacy() {
        live.goOffline(RIDER);
        locations.remove(RIDER);
        live.goOnline(RIDER);
        locations.put(new RiderFix(RIDER, LAT, LNG, null, null, null, NOW));
        when(offers.lockOffered(RIDER)).thenReturn(Optional.empty());
        when(offers.deniedOrders(eq(RIDER), any())).thenReturn(Set.of());
        when(offers.openPins()).thenReturn(List.of());
        when(offers.saveOffered(any(), any(), anyInt(), anyInt(), anyInt(), anyInt(), anyInt(), any(), any()))
                .thenReturn(1);
    }

    @Test
    void aCustomerCannotPoll() throws Exception {
        mvc.perform(post("/api/v1/rider/ride-offer/poll").principal(account(AccountType.CUSTOMER)))
                .andExpect(status().isForbidden());
    }

    @Test
    void anOfflineRiderIsToldToPollAgainWithNoOffer() throws Exception {
        live.goOffline(RIDER);

        mvc.perform(post("/api/v1/rider/ride-offer/poll").principal(rider()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pollAfterSeconds").value(10))
                .andExpect(jsonPath("$.offer").value(nullValue()));
        verify(offers, never())
                .saveOffered(any(), any(), anyInt(), anyInt(), anyInt(), anyInt(), anyInt(), any(), any());
    }

    @Test
    void aNearbyOrderIsAttachedUntilTheRiderAnswers() throws Exception {
        when(offers.openPins())
                .thenReturn(List.of(
                        new RiderRideOfferStore.OpenPin(FAR, 8.0, FAR_LAT, LNG),
                        new RiderRideOfferStore.OpenPin(NEAR, 8.0, NEAR_LAT, LNG)));
        double km = RiderLocationRules.haversineKm(LAT, LNG, NEAR_LAT, LNG);

        mvc.perform(post("/api/v1/rider/ride-offer/poll").principal(rider()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pollAfterSeconds").value(10))
                .andExpect(jsonPath("$.offer.orderId").value(NEAR.toString()))
                .andExpect(jsonPath("$.offer.distanceMeters").value((int) Math.round(km * 1000)))
                .andExpect(jsonPath("$.offer.durationSeconds").value(OrderRules.deliveryMinutes(km) * 60))
                .andExpect(jsonPath("$.offer.expiresAt").value("2026-03-01T12:00:45Z"));

        when(offers.lockOffered(RIDER))
                .thenReturn(Optional.of(new RiderRideOfferStore.RideOffer(
                        RIDER, NEAR, "OFFERED", 400, 900, 3700, 900, 35, NOW.plusSeconds(45))));
        when(orders.find(NEAR)).thenReturn(Optional.of(assigning(NEAR)));

        mvc.perform(post("/api/v1/rider/ride-offer/poll").principal(rider()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.offer.orderId").value(NEAR.toString()))
                .andExpect(jsonPath("$.offer.distanceMeters").value(400))
                .andExpect(jsonPath("$.offer.pharmacyLatitude").value(nullValue()))
                .andExpect(jsonPath("$.offer.dropLatitude").value(nullValue()))
                .andExpect(jsonPath("$.offer.cashOnDelivery").value(false));
        verify(offers)
                .saveOffered(
                        eq(RIDER),
                        eq(NEAR),
                        anyInt(),
                        anyInt(),
                        anyInt(),
                        anyInt(),
                        anyInt(),
                        eq(NOW.plusSeconds(45)),
                        eq(NOW));
    }

    @Test
    void theOfferLocksPayAndDescribesTheFirstPickup() throws Exception {
        when(rates.read()).thenReturn(new RiderWorkRates.Amounts(20, 4, List.of()));
        when(offers.openPins()).thenReturn(List.of(new RiderRideOfferStore.OpenPin(NEAR, 8.0, NEAR_LAT, LNG)));
        when(orders.offerStops(NEAR))
                .thenReturn(List.of(
                        new OrderStore.OfferStop(
                                null, null, FAR_LAT, LNG, "  ", "Bengaluru", null, null, 2, false, "UPI"),
                        new OrderStore.OfferStop(
                                "CityCare Chemists",
                                "Bengaluru",
                                NEAR_LAT,
                                LNG,
                                "HSR Sector 4",
                                "Bengaluru",
                                12.91,
                                77.64,
                                2,
                                true,
                                "COD"),
                        new OrderStore.OfferStop(
                                "CityCare Chemists",
                                "Bengaluru",
                                NEAR_LAT,
                                LNG,
                                "HSR Sector 4",
                                "Bengaluru",
                                12.91,
                                77.64,
                                2,
                                true,
                                "UPI")));

        mvc.perform(post("/api/v1/rider/ride-offer/poll").principal(rider()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.offer.earnRupees").value(35))
                .andExpect(jsonPath("$.offer.tripMeters").value(3700))
                .andExpect(jsonPath("$.offer.tripDurationSeconds").value(900))
                .andExpect(jsonPath("$.offer.pickupCount").value(2))
                .andExpect(jsonPath("$.offer.pharmacyName").value("CityCare Chemists"))
                .andExpect(jsonPath("$.offer.pharmacyArea").value("Bengaluru"))
                .andExpect(jsonPath("$.offer.dropArea").value("HSR Sector 4"))
                .andExpect(jsonPath("$.offer.requiresPrescription").value(true))
                .andExpect(jsonPath("$.offer.pharmacyLatitude").value(NEAR_LAT))
                .andExpect(jsonPath("$.offer.pharmacyLongitude").value(LNG))
                .andExpect(jsonPath("$.offer.dropLatitude").value(12.91))
                .andExpect(jsonPath("$.offer.dropLongitude").value(77.64))
                .andExpect(jsonPath("$.offer.cashOnDelivery").value(true));
        verify(offers).saveOffered(eq(RIDER), eq(NEAR), anyInt(), anyInt(), eq(3700), eq(900), eq(35), any(), eq(NOW));
    }

    @Test
    void anOrderBeyondTheRadiusIsNotOffered() throws Exception {
        when(offers.openPins()).thenReturn(List.of(new RiderRideOfferStore.OpenPin(FAR, 8.0, FAR_LAT, LNG)));

        mvc.perform(post("/api/v1/rider/ride-offer/poll").principal(rider()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.offer").value(nullValue()));
        verify(offers, never())
                .saveOffered(any(), any(), anyInt(), anyInt(), anyInt(), anyInt(), anyInt(), any(), any());
    }

    @Test
    void aDeniedOrderIsNotOfferedAgain() throws Exception {
        when(offers.deniedOrders(eq(RIDER), any())).thenReturn(Set.of(NEAR));
        when(offers.openPins())
                .thenReturn(List.of(
                        new RiderRideOfferStore.OpenPin(NEAR, 8.0, NEAR_LAT, LNG),
                        new RiderRideOfferStore.OpenPin(FAR, 15.0, FAR_LAT, LNG)));

        mvc.perform(post("/api/v1/rider/ride-offer/poll").principal(rider()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.offer.orderId").value(FAR.toString()));
    }

    @Test
    void approveClaimsTheOfferedOrder() throws Exception {
        when(offers.lock(RIDER, NEAR))
                .thenReturn(Optional.of(new RiderRideOfferStore.RideOffer(
                        RIDER, NEAR, "OFFERED", 400, 900, 3700, 900, 35, NOW.plusSeconds(45))));
        when(riderOrders.claim(any(), eq(NEAR))).thenReturn(assigned());

        mvc.perform(post("/api/v1/rider/ride-offer/" + NEAR + "/approve").principal(rider()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(NEAR.toString()))
                .andExpect(jsonPath("$.status").value("RIDER_ASSIGNED"));
        verify(orders).setRiderEarn(NEAR, 35);
    }

    @Test
    void anExpiredOfferCannotBeApproved() throws Exception {
        when(offers.lock(RIDER, NEAR))
                .thenReturn(Optional.of(new RiderRideOfferStore.RideOffer(
                        RIDER, NEAR, "OFFERED", 400, 900, 0, 0, 0, NOW.minusSeconds(1))));

        mvc.perform(post("/api/v1/rider/ride-offer/" + NEAR + "/approve").principal(rider()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Ride offer has expired"));
        verify(riderOrders, never()).claim(any(), any());
    }

    @Test
    void denyDropsTheOrderAndAttachesTheNextOne() throws Exception {
        when(offers.deny(RIDER, NEAR, NOW)).thenReturn(true);
        when(offers.deniedOrders(eq(RIDER), any())).thenReturn(Set.of(NEAR));
        when(offers.openPins()).thenReturn(List.of(new RiderRideOfferStore.OpenPin(FAR, 15.0, FAR_LAT, LNG)));

        mvc.perform(post("/api/v1/rider/ride-offer/" + NEAR + "/deny").principal(rider()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pollAfterSeconds").value(10))
                .andExpect(jsonPath("$.offer.orderId").value(FAR.toString()));
    }

    @Test
    void denyOfAnUnknownOfferIsNotFound() throws Exception {
        when(offers.deny(RIDER, NEAR, NOW)).thenReturn(false);

        mvc.perform(post("/api/v1/rider/ride-offer/" + NEAR + "/deny").principal(rider()))
                .andExpect(status().isNotFound());
    }

    private static OrderStore.OrderRow assigning(UUID id) {
        return new OrderStore.OrderRow(
                id,
                UUID.randomUUID(),
                null,
                "COD",
                "STANDARD",
                null,
                null,
                "ASSIGNING_RIDER",
                null,
                null,
                "INR",
                BigDecimal.ONE,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ONE,
                NOW,
                NOW,
                null,
                null,
                null,
                null,
                "4821",
                null);
    }

    private static OrderViews.Order assigned() {
        return new OrderViews.Order(
                NEAR,
                "RIDER_ASSIGNED",
                null,
                RIDER,
                "COD",
                "STANDARD",
                null,
                null,
                null,
                null,
                List.of(),
                List.of(),
                null,
                null,
                null,
                null,
                null,
                "INR",
                "1.00",
                "0.00",
                "0.00",
                "0.00",
                "0.00",
                "0.00",
                "0.00",
                "0.00",
                "1.00",
                NOW,
                NOW,
                List.of(),
                null,
                List.of(),
                null,
                null,
                null,
                null);
    }

    private static AccountAuthentication rider() {
        return account(AccountType.RIDER);
    }

    private static AccountAuthentication account(AccountType type) {
        AccountPrincipal principal = new AccountPrincipal(
                RIDER,
                "919800000000",
                type,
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
        return new AccountAuthentication(principal);
    }
}
