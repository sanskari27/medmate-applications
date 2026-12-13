package in.medmate.pharmacy.domain.notifications;

public class Invalid extends RuntimeException {

  public Invalid(String message) {
    super(message);
  }
}
