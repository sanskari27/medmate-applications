package in.medmate.pharmacy.domain.catalog;

public enum PackagingType {
  STRIP("Strip"),
  BOTTLE("Bottle"),
  VIAL("Vial"),
  TUBE("Tube"),
  PACKET("Packet"),
  AMPOULE("Ampoule"),
  BOX("Box"),
  PREFILLED_SYRINGE("Prefilled syringe"),
  SACHET("Sachet"),
  PREFILLED_PEN("Prefilled pen"),
  JAR("Jar"),
  CARTRIDGE("Cartridge"),
  CANISTER("Canister"),
  OTHER("Other"),
  UNKNOWN("Unknown");

  private final String wire;

  PackagingType(String wire) {
    this.wire = wire;
  }

  public String wire() {
    return wire;
  }

  public static PackagingType parse(String raw) {
    if (raw == null || raw.isBlank()) {
      return null;
    }
    String text = raw.trim();
    for (PackagingType value : values()) {
      if (value.wire.equals(text)) {
        return value;
      }
    }
    return null;
  }
}
