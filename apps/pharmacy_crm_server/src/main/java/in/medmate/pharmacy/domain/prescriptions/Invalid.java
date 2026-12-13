package in.medmate.pharmacy.domain.prescriptions;

public class Invalid extends RuntimeException {

  public Invalid(String message) {
    super(message);
  }
}
