package in.medmate.pharmacy_server.orders.maps;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Google Routes computeRouteMatrix. A one-second cap, then the caller falls back to haversine. */
public final class HttpRoadMatrix implements RoadMatrix {

    private static final Logger log = LoggerFactory.getLogger(HttpRoadMatrix.class);
    private static final URI ENDPOINT =
            URI.create("https://routes.googleapis.com/distanceMatrix/v2:computeRouteMatrix");

    private final String apiKey;
    private final HttpClient http;
    private final ObjectMapper json;

    public HttpRoadMatrix(String apiKey) {
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.http =
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(1)).build();
        this.json = new ObjectMapper();
    }

    @Override
    public Optional<List<Leg>> driving(List<Pin> origins, Pin destination) {
        if (apiKey.isBlank() || origins == null || origins.isEmpty() || destination == null) {
            return Optional.empty();
        }
        try {
            HttpRequest request = HttpRequest.newBuilder(ENDPOINT)
                    .timeout(Duration.ofSeconds(1))
                    .header("Content-Type", "application/json")
                    .header("X-Goog-Api-Key", apiKey)
                    .header("X-Goog-FieldMask", "originIndex,destinationIndex,distanceMeters,duration,condition")
                    .POST(HttpRequest.BodyPublishers.ofString(body(origins, destination)))
                    .build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                log.warn("Routes matrix status {}", response.statusCode());
                return Optional.empty();
            }
            return Optional.of(legs(json.readTree(response.body())));
        } catch (Exception exception) {
            log.warn("Routes matrix failed", exception);
            return Optional.empty();
        }
    }

    private String body(List<Pin> origins, Pin destination) throws Exception {
        ObjectNode root = json.createObjectNode();
        ArrayNode from = root.putArray("origins");
        for (Pin origin : origins) {
            from.addObject()
                    .putObject("waypoint")
                    .putObject("location")
                    .putObject("latLng")
                    .put("latitude", origin.latitude())
                    .put("longitude", origin.longitude());
        }
        ArrayNode to = root.putArray("destinations");
        to.addObject()
                .putObject("waypoint")
                .putObject("location")
                .putObject("latLng")
                .put("latitude", destination.latitude())
                .put("longitude", destination.longitude());
        root.put("travelMode", "DRIVE");
        return json.writeValueAsString(root);
    }

    private static List<Leg> legs(JsonNode body) {
        List<Leg> legs = new ArrayList<>();
        if (body == null || !body.isArray()) {
            return legs;
        }
        for (JsonNode row : body) {
            if (!"ROUTE_EXISTS".equals(row.path("condition").asText("ROUTE_EXISTS"))) {
                continue;
            }
            int seconds = seconds(row.path("duration").asText(""));
            if (seconds < 0) {
                continue;
            }
            legs.add(new Leg(
                    row.path("originIndex").asInt(), row.path("distanceMeters").asInt(), seconds));
        }
        return legs;
    }

    static int seconds(String duration) {
        if (duration == null || !duration.endsWith("s")) {
            return -1;
        }
        try {
            return (int) Math.round(Double.parseDouble(duration.substring(0, duration.length() - 1)));
        } catch (NumberFormatException exception) {
            return -1;
        }
    }
}
