package in.medmate.pharmacy_server.offers.web;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class OfferViews {

    private OfferViews() {}

    public record OfferView(
            String id,
            String title,
            String code,
            String type,
            BigDecimal value,
            String scope,
            String target,
            Instant startsAt,
            Instant endsAt,
            boolean active,
            int itemCount) {}

    public record ListResponse(List<OfferView> offers) {}

    public record OneResponse(OfferView offer) {}
}
