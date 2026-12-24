package in.medmate.pharmacy.shared.text;

public final class Gstin {

  Gstin() {}

  /**
   * A GSTIN starts with its state code. A sale between two states carries IGST. When either number
   * is missing, the sale counts as one within the state.
   */
  public static boolean otherState(String seller, String buyer) {
    return seller != null
        && buyer != null
        && !seller.isBlank()
        && !buyer.isBlank()
        && !seller.regionMatches(0, buyer, 0, 2);
  }
}
