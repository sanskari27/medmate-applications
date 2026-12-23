package in.medmate.pharmacy.domain.orders;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.domain.orders.OrderRules.Invalid;
import in.medmate.pharmacy.shared.text.Csv;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import java.util.UUID;

public final class PayoutRules {

  public static final int MAX_IDS = 500;
  public static final String STATUS = "Status is not valid";
  public static final String DATE = "Date is not valid";
  public static final String PAGE = "Page is not valid";
  public static final String IDS = "Choose 1 to 500 payouts";
  public static final String REFERENCE = "A payment reference of up to 100 characters is required";
  public static final String MISSING = "A payout was not found";
  public static final String ALREADY = "A payout is already paid. Refresh the list.";
  public static final String SETTLED =
      "MedMate has already paid you for this order. Contact support to return it.";
  public static final String NOT_DELIVERED =
      "This order is not delivered yet. Contact support to cancel it.";

  PayoutRules() {}

  public record Payment(List<UUID> ids, String reference) {}

  public static String status(String raw) {
    String value = raw == null ? "" : raw.trim();
    if (value.isEmpty() || PharmacyPayout.DUE.equals(value) || PharmacyPayout.PAID.equals(value)) {
      return value;
    }
    throw new Invalid(STATUS);
  }

  public static LocalDate day(String raw, LocalDate fallback) {
    if (raw == null || raw.isBlank()) {
      return fallback;
    }
    try {
      return LocalDate.parse(raw.trim());
    } catch (DateTimeParseException exception) {
      throw new Invalid(DATE);
    }
  }

  public static int number(String raw, int fallback, int max) {
    if (raw == null || raw.isBlank()) {
      return fallback;
    }
    if (!raw.trim().matches("[1-9][0-9]{0,5}") || Integer.parseInt(raw.trim()) > max) {
      throw new Invalid(PAGE);
    }
    return Integer.parseInt(raw.trim());
  }

  public static Payment payment(JsonNode body) {
    TreeSet<UUID> ids = new TreeSet<>();
    if (body != null) {
      for (JsonNode id : body.path("ids")) {
        try {
          ids.add(UUID.fromString(id.asText()));
        } catch (IllegalArgumentException exception) {
          throw new Invalid(IDS);
        }
      }
    }
    if (ids.isEmpty() || ids.size() > MAX_IDS) {
      throw new Invalid(IDS);
    }
    String reference = body.path("reference").asText("").trim();
    if (reference.isEmpty() || reference.length() > 100) {
      throw new Invalid(REFERENCE);
    }
    return new Payment(new ArrayList<>(ids), reference);
  }

  public static String csv(List<List<String>> rows) {
    StringBuilder out =
        new StringBuilder(
            "payout,order,pharmacy_id,pharmacy,delivered,goods,returned,commission,net,status,"
                + "paid,reference\n");
    for (List<String> row : rows) {
      out.append(String.join(",", row.stream().map(Csv::cell).toList())).append('\n');
    }
    return out.toString();
  }
}
