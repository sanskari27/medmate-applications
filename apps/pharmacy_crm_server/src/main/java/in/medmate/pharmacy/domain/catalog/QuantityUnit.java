package in.medmate.pharmacy.domain.catalog;

import java.util.Locale;

public enum QuantityUnit {
  COUNT("count", true),
  ML("ml", true),
  GM("gm", true),
  MDI("MDI", true),
  LTR("Ltr", true),
  MG("mg", true),
  KG("kg", false),
  LB("lb", false),
  PAIR("Pair", false),
  CM("cm", false),
  UNITS("units", false),
  DROP("Drop", false),
  IU("IU", false),
  FCC("FCC", false);

  private final String wire;
  private final boolean drug;

  QuantityUnit(String wire, boolean drug) {
    this.wire = wire;
    this.drug = drug;
  }

  public String wire() {
    return wire;
  }

  public boolean drug() {
    return drug;
  }

  public static QuantityUnit parse(String raw) {
    if (raw == null || raw.isBlank()) {
      return null;
    }
    String text = raw.trim();
    String folded = text.toLowerCase(Locale.ROOT);
    if ("er".equals(folded) || "tablet".equals(folded) || "tablets".equals(folded)) {
      return COUNT;
    }
    if ("pair".equals(folded) || "pairs".equals(folded)) {
      return PAIR;
    }
    if ("ltr".equals(folded)) {
      return LTR;
    }
    if ("mdi".equals(folded)) {
      return MDI;
    }
    for (QuantityUnit value : values()) {
      if (value.wire.equals(text) || value.wire.equalsIgnoreCase(text)) {
        return value;
      }
    }
    return null;
  }
}
