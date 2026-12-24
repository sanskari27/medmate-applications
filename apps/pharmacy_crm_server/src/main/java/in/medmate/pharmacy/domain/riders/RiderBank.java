package in.medmate.pharmacy.domain.riders;

/** Where a rider gets the money. Only the fields of the chosen kind are set. */
public record RiderBank(
    String kind, String holder, String accountNumber, String ifsc, String upiId) {

  public static final String BANK = "bank";
  public static final String UPI = "upi";

  /** The account number or the UPI id. */
  public String number() {
    return BANK.equals(kind) ? accountNumber : upiId;
  }

  /** Null while the rider has not chosen a way to be paid. */
  public static RiderBank of(
      String kind, String holder, String accountNumber, String ifsc, String upiId) {
    if (BANK.equals(kind)) {
      return new RiderBank(BANK, holder, accountNumber, ifsc, null);
    }
    return UPI.equals(kind) ? new RiderBank(UPI, null, null, null, upiId) : null;
  }
}
