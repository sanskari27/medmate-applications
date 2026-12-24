package in.medmate.pharmacy.domain.identity;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/** The emails about access to the admin portal. None of them holds a code or a link. */
public final class StaffMails {

  /** Type is the code in the send log. */
  public record Text(String type, String subject, String body) {}

  private static final DateTimeFormatter WHEN =
      DateTimeFormatter.ofPattern("d MMMM yyyy, HH:mm", Locale.ENGLISH);

  StaffMails() {}

  /**
   * @param phone the full number. The email shows only its end, because the address is not
   *     confirmed
   */
  public static Text welcome(boolean admin, String phone) {
    return new Text(
        "staff_welcome",
        "Your MedMate account is ready",
        """
        MedMate has added you to its admin portal%s.

        How to sign in:
        1. Open the MedMate admin portal. A MedMate admin tells you the address.
        2. Type your mobile number that ends in %s.
        3. You get a code by SMS on that number. Type it on the page.
        4. Open "Your account" and confirm this email address. You can work before that, but alerts
           reach you only after it.

        This email holds no code and no link. MedMate never asks you for a code.
        If you do not work with MedMate, delete this message.
        """
            .formatted(admin ? " as an admin" : "", phone.substring(phone.length() - 4)));
  }

  public static Text recoveryUsed(String name, String device, int left) {
    return new Text(
        "recovery_code_used",
        "A recovery code was used to sign in",
        """
        %s signed in with a recovery code in place of the SMS code.
        Device: %s
        Codes left: %d

        If %s did not do this, act now: open Staff in the admin portal, open this person and press
        "Suspend now".
        """
            .formatted(name(name), device == null ? "Unknown" : device, left, name(name)));
  }

  public static Text suspended(String name, String by, String reason, Instant until, ZoneId zone) {
    String ends = WHEN.format(until.atZone(zone));
    return new Text(
        "admin_suspended",
        "An admin was suspended: " + name(name),
        """
        %s suspended %s.
        Reason: %s

        %s is signed out and gets access back on %s, unless a second person confirms the removal
        before that. Another admin does this in the portal: open Staff, open this person and press
        "Confirm the removal". With no other admin, the person who controls the server can do it.
        %s can also end the suspension earlier.
        """
            .formatted(name(by), name(name), reason, name(name), ends, name(by)));
  }

  /** Codes are a way in, so nobody makes them quietly. */
  public static Text recoveryCreated(String name) {
    return new Text(
        "recovery_codes_created",
        "New recovery codes were created",
        """
        %s created new recovery codes. Each one signs in once without an SMS. The codes from before
        do not work any more.

        If %s did not do this, somebody else is signed in to this account. Open Staff in the admin
        portal, open this person and press "Suspend now". If it is your own account, press "End all
        sessions", sign in again and create new codes at once.
        """
            .formatted(name(name), name(name)));
  }

  public static Text lifted(String name, String by, String reason) {
    return new Text(
        "admin_suspension_lifted",
        "A suspension ended early: " + name(name),
        """
        %s suspended %s and has ended the suspension early.
        Reason: %s

        %s can sign in again now. The sessions from before stay ended.
        """
            .formatted(name(by), name(name), reason, name(name)));
  }

  /**
   * @param how what happened to the account, for example "added"
   * @param admin an admin cannot be disabled by one person, but a new role can be taken away
   */
  public static Text access(String name, String by, String how, List<String> roles, boolean admin) {
    return new Text(
        "staff_access",
        "A staff account was %s: %s".formatted(how, name(name)),
        """
        Account: %s
        What happened: the account was %s by %s.
        Roles now: %s

        For 7 days another admin decides the requests of this account, and not %s. If there is no
        other admin, %s can approve them after 24 hours.
        If you did not expect this, call %s. Then open Staff in the admin portal, open this person
        and press %s.
        """
            .formatted(
                name(name),
                how,
                name(by),
                roles.stream()
                    .map(role -> StaffRole.valueOf(role.toUpperCase(Locale.ROOT)).label())
                    .collect(Collectors.joining(", ")),
                name(by),
                name(by),
                name(by),
                admin ? "\"Change roles\" to take the role away" : "\"Disable\""));
  }

  /** It ends the recovery codes too, so nobody does it quietly to a colleague. */
  public static Text sessionsEnded(String name, String by, String reason, int codes) {
    return new Text(
        "admin_sessions_ended",
        "All sessions of an admin were ended: " + name(name),
        """
        %s ended all sessions of %s and deleted the recovery codes. %d were left.
        Reason: %s

        %s can sign in again by SMS and must create new recovery codes. The same admin can do this
        twice within 24 hours.
        If you did not expect this, call %s, and look at the audit log in the admin portal now.
        """
            .formatted(name(by), name(name), codes, reason, name(name), name(by)));
  }

  /** For the person who was removed. */
  public static Text removed() {
    return new Text(
        "admin_removed",
        "You are no longer an admin of MedMate",
        """
        Your access to the MedMate admin portal has ended, and all your sessions are signed out.

        If you did not expect this, call another MedMate admin now.
        """);
  }

  /**
   * @param what for example "is an admin now"
   */
  public static Text changed(String name, String what, String how) {
    return new Text(
        "admin_changed",
        "The admins of MedMate changed",
        """
        %s %s.
        %s

        If you did not expect this, look at Staff and at the audit log in the admin portal now.
        """
            .formatted(name(name), what, how));
  }

  private static String name(String name) {
    return name == null ? "An admin without a name" : name;
  }
}
