package in.medmate.pharmacy.domain.identity;

import java.util.Locale;

public final class ReviewRules {

  ReviewRules() {}

  public static String submit(String current) {
    if ("incomplete".equals(current) || "rejected".equals(current)) {
      return "pending_compliance";
    }
    return null;
  }

  public static String decision(String raw) {
    if (raw == null || raw.isBlank()) {
      return null;
    }
    String value = raw.trim().toLowerCase(Locale.ROOT);
    if ("approve".equals(value) || "reject".equals(value)) {
      return value;
    }
    return null;
  }

  public static String commentProblem(String decision, String comment) {
    if (decision == null) {
      return "Decision is required";
    }
    String trimmed = comment == null ? "" : comment.trim();
    if (trimmed.length() > 2000) {
      return "Comment is too long";
    }
    if ("reject".equals(decision) && trimmed.isEmpty()) {
      return "A comment is required";
    }
    return null;
  }

  public static String compliance(String current, String decision) {
    if (!"pending_compliance".equals(current)) {
      return null;
    }
    return "approve".equals(decision) ? "pending_admin" : "rejected";
  }

  public static String admin(String current, String decision) {
    if (!"pending_admin".equals(current)) {
      return null;
    }
    return "approve".equals(decision) ? "approved" : "rejected";
  }

  /** The name in the audit log. A change is a new review of a pharmacy that already trades. */
  public static String action(boolean change, boolean compliance, String decision) {
    boolean approve = "approve".equals(decision);
    if (change) {
      return approve ? "pharmacy.change_approve" : "pharmacy.change_reject";
    }
    if (!approve) {
      return "pharmacy.reject";
    }
    return compliance ? "pharmacy.compliance_approve" : "pharmacy.approve";
  }

  public static String blockState(boolean ownerDisabled, boolean openRequest) {
    if (ownerDisabled) {
      return "blocked";
    }
    if (openRequest) {
      return "requested";
    }
    return "clear";
  }

  public static String blockReason(String raw) {
    if (raw == null) {
      return null;
    }
    String trimmed = raw.trim();
    if (trimmed.isEmpty() || trimmed.length() > 2000) {
      return null;
    }
    return trimmed;
  }
}
