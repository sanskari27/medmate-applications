package in.medmate.pharmacy.domain.identity;

/**
 * The emails to the owner of a pharmacy. The reviewer sees the same text before the decision, so
 * every word of a decision email is made here.
 */
public final class PharmacyMails {

  /** Type is the code in the send log. */
  public record Text(String type, String subject, String body) {}

  PharmacyMails() {}

  public static Text received() {
    return new Text(
        "application_received", "Application received", "We received your pharmacy application.\n");
  }

  public static Text changesReceived() {
    return new Text(
        "changes_received",
        "Changes received",
        "We are checking your changes. Your pharmacy keeps working.\n");
  }

  /**
   * @param change the pharmacy trades already, and this is about new details of it
   * @param stage {@code compliance} or {@code admin}
   * @return null when the owner hears nothing at this stage
   */
  public static Text decision(
      String pharmacyName, boolean change, String stage, String decision, String comment) {
    String name =
        pharmacyName == null || pharmacyName.isBlank() ? "Your pharmacy" : pharmacyName.trim();
    if ("reject".equals(decision)) {
      return change
          ? new Text(
              "changes_rejected",
              "Changes rejected",
              "The changes of %s were not approved. The pharmacy is offline now.\nReason: %s\nSign in, correct the details and send them again.\n"
                  .formatted(name, comment.trim()))
          : new Text(
              "application_rejected",
              "Application rejected",
              "%s was not approved.\nReason: %s\nYou can sign in and submit a new application.\n"
                  .formatted(name, comment.trim()));
    }
    boolean last = "admin".equals(stage);
    if (change) {
      return last
          ? new Text(
              "changes_approved",
              "Changes approved",
              "The changes of %s are approved. You do not need to do anything.\n".formatted(name))
          : null;
    }
    return last
        ? new Text(
            "application_approved",
            "Application approved",
            "%s is approved. Sign in with a code, then set a PIN.\n".formatted(name))
        : new Text(
            "application_moved_on",
            "Application moved on",
            "%s passed the first check. MedMate makes the final check now. You do not need to do anything.\n"
                .formatted(name));
  }

  /**
   * @param state of the new bank details: {@code waiting}, {@code confirmed} or {@code refused}
   * @param earlier whether the pharmacy had other details before
   */
  public static Text bank(String state, boolean earlier) {
    return switch (state) {
      case "waiting" ->
          new Text(
              "pharmacy_bank_change",
              "New bank details for your payouts",
              "MedMate recorded new bank details for your payouts. We will call your registered"
                  + " number before we pay to them. If you did not ask for this, contact MedMate"
                  + " support now.\n");
      case "confirmed" ->
          new Text(
              "pharmacy_bank_change",
              "Your bank details are confirmed",
              "MedMate confirmed your new bank details. Your next payouts go to this account.\n");
      default ->
          new Text(
              "pharmacy_bank_change",
              "Your new bank details were not accepted",
              earlier
                  ? "MedMate did not accept the new bank details. Your earlier details stay in use."
                      + " Contact MedMate support if you have questions.\n"
                  : "MedMate did not accept the bank details. We cannot pay you before we have the"
                      + " right ones. Contact MedMate support.\n");
    };
  }
}
