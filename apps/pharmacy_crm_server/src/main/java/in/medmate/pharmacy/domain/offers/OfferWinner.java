package in.medmate.pharmacy.domain.offers;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

public final class OfferWinner {

  private static final BigDecimal HUNDRED = new BigDecimal("100");

  // The coupon is a label. Sale-time matching does not read it.
  public record Candidate(String id, String type, BigDecimal value, String scope, String target) {}

  public record Saving(String id, BigDecimal amount, BigDecimal unitPrice) {}

  OfferWinner() {}

  public static Saving choose(BigDecimal mrp, String productId, List<Candidate> offers) {
    if (mrp == null || mrp.signum() < 0 || offers == null || offers.isEmpty()) {
      return null;
    }
    Candidate best = null;
    BigDecimal saving = null;
    for (Candidate offer : offers) {
      if (!matches(offer, productId)) {
        continue;
      }
      BigDecimal amount = saving(offer, mrp);
      if (amount.signum() <= 0) {
        continue;
      }
      if (saving == null) {
        best = offer;
        saving = amount;
        continue;
      }
      int compare = amount.compareTo(saving);
      if (compare > 0 || (compare == 0 && preferred(offer, best))) {
        best = offer;
        saving = amount;
      }
    }
    if (best == null) {
      return null;
    }
    return new Saving(best.id(), saving, mrp.subtract(saving).setScale(2, RoundingMode.HALF_UP));
  }

  private static BigDecimal saving(Candidate offer, BigDecimal mrp) {
    BigDecimal raw =
        "pct".equals(offer.type())
            ? mrp.multiply(offer.value()).divide(HUNDRED, 2, RoundingMode.HALF_UP)
            : offer.value().min(mrp);
    return raw.min(mrp).setScale(2, RoundingMode.HALF_UP);
  }

  private static boolean matches(Candidate offer, String productId) {
    if ("product".equals(offer.scope())) {
      return offer.target() != null && offer.target().equals(productId);
    }
    return "all".equals(offer.scope());
  }

  private static boolean preferred(Candidate offer, Candidate current) {
    boolean product = "product".equals(offer.scope());
    boolean currentProduct = "product".equals(current.scope());
    if (product != currentProduct) {
      return product;
    }
    return offerNumber(offer.id()) > offerNumber(current.id());
  }

  private static int offerNumber(String id) {
    int dash = id == null ? -1 : id.lastIndexOf('-');
    if (dash < 0 || dash == id.length() - 1) {
      return 0;
    }
    try {
      return Integer.parseInt(id.substring(dash + 1));
    } catch (NumberFormatException exception) {
      return 0;
    }
  }
}
