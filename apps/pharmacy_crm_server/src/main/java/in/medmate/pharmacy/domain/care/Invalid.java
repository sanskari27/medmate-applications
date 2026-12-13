package in.medmate.pharmacy.domain.care;

public class Invalid extends RuntimeException {

  public Invalid(String message) {
    super(message);
  }
}
