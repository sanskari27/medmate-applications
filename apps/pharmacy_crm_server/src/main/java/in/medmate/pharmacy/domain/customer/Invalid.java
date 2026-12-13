package in.medmate.pharmacy.domain.customer;

public class Invalid extends RuntimeException {

  public Invalid(String message) {
    super(message);
  }
}
