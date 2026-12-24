package in.medmate.pharmacy.application.identity;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.domain.identity.Pharmacy;
import in.medmate.pharmacy.domain.identity.PharmacyChecks;
import in.medmate.pharmacy.domain.identity.PharmacyHour;
import in.medmate.pharmacy.shared.security.AccountKind;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class AccountViews {

  private static final ObjectMapper JSON = new ObjectMapper();

  public record Rejection(String stage, String comment) {}

  public record AccountView(
      UUID id,
      String accountType,
      String phone,
      String displayName,
      UUID pharmacyId,
      String pharmacyRole,
      String verificationStatus,
      Rejection rejection,
      List<String> subtypes,
      List<String> permissions,
      boolean pinSetupRequired,
      boolean disabled,
      String pharmacyType,
      @JsonInclude(JsonInclude.Include.NON_NULL) List<String> rights,
      // Only for MedMate staff and admins: alerts reach this person.
      @JsonInclude(JsonInclude.Include.NON_NULL) Boolean emailConfirmed) {}

  public record StaffView(
      UUID id,
      String phone,
      String displayName,
      String accountType,
      UUID pharmacyId,
      List<String> subtypes,
      List<String> permissions,
      boolean disabled,
      boolean pinSet) {}

  public record HourView(String day, boolean closed, String opensAt, String closesAt) {}

  public record ExtraView(String label, String value) {}

  public record DocumentLink(String slot, String contentType, String url) {}

  public AccountView account(
      Account account,
      Pharmacy pharmacy,
      AccountKind kind,
      List<String> subtypes,
      List<String> permissions,
      boolean pinSet,
      List<String> rights) {
    String status = pharmacy == null ? null : pharmacy.getVerificationStatus();
    return new AccountView(
        account.getId(),
        wire(kind),
        account.getPhone(),
        account.getDisplayName(),
        pharmacy == null ? null : pharmacy.getId(),
        role(kind),
        status,
        rejection(status, pharmacy),
        subtypes,
        permissions,
        pinSetupRequired(kind, status, pinSet),
        account.isDisabled(),
        pharmacy == null ? null : pharmacy.getPharmacyType(),
        rights,
        rights == null ? null : account.getEmail() != null);
  }

  public StaffView staff(
      Account account,
      UUID pharmacyId,
      List<String> subtypes,
      List<String> permissions,
      boolean pinSet) {
    return new StaffView(
        account.getId(),
        account.getPhone(),
        account.getDisplayName(),
        account.getAccountType(),
        pharmacyId,
        subtypes,
        permissions,
        account.isDisabled(),
        pinSet);
  }

  public static Rejection rejection(String status, Pharmacy pharmacy) {
    if (!"rejected".equals(status) || pharmacy == null) {
      return null;
    }
    String comment = pharmacy.getRejectionComment();
    if (comment == null || comment.isBlank()) {
      return null;
    }
    return new Rejection(pharmacy.getRejectionStage(), comment);
  }

  public static boolean pinSetupRequired(AccountKind kind, String status, boolean pinSet) {
    return kind == AccountKind.PHARMACY_OWNER && "approved".equals(status) && !pinSet;
  }

  public static String wire(AccountKind kind) {
    return switch (kind) {
      case ADMIN -> "admin";
      case PLATFORM_STAFF -> "staff";
      case PHARMACY_OWNER, PHARMACY_STAFF -> "pharmacy";
      case CUSTOMER -> "customer";
      case RIDER -> "rider";
    };
  }

  public static String role(AccountKind kind) {
    return switch (kind) {
      case PHARMACY_OWNER -> "owner";
      case PHARMACY_STAFF -> "staff";
      default -> null;
    };
  }

  public List<String> strings(String raw) {
    if (raw == null || raw.isBlank()) {
      return List.of();
    }
    try {
      List<String> parsed = JSON.readValue(raw, new TypeReference<List<String>>() {});
      if (parsed == null) {
        return List.of();
      }
      List<String> values = new ArrayList<>();
      for (String value : parsed) {
        if (value != null) {
          values.add(value);
        }
      }
      return List.copyOf(values);
    } catch (JsonProcessingException exception) {
      throw new IllegalStateException(exception);
    }
  }

  public List<ExtraView> extras(String raw) {
    PharmacyChecks.Parsed<List<PharmacyChecks.Extra>> parsed = PharmacyChecks.readExtras(raw);
    if (parsed.error() != null) {
      throw new IllegalStateException(parsed.error());
    }
    return parsed.value().stream()
        .map(extra -> new ExtraView(extra.label(), extra.value()))
        .toList();
  }

  public List<HourView> hours(List<PharmacyHour> rows) {
    List<HourView> ordered = new ArrayList<>();
    for (String day : PharmacyChecks.DAYS) {
      for (PharmacyHour row : rows) {
        if (day.equals(row.getDay())) {
          ordered.add(new HourView(day, row.isClosed(), row.getOpensAt(), row.getClosesAt()));
        }
      }
    }
    return List.copyOf(ordered);
  }

  public String joinedAddress(Pharmacy pharmacy) {
    return pharmacy.getAddress()
        + ", "
        + pharmacy.getCity()
        + ", "
        + pharmacy.getState()
        + " "
        + pharmacy.getPincode();
  }

  public Instant createdAt(Pharmacy pharmacy) {
    return pharmacy.getCreatedAt();
  }
}
