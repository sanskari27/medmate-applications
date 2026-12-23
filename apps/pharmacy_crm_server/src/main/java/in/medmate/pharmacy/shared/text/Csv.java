package in.medmate.pharmacy.shared.text;

public final class Csv {

  Csv() {}

  /**
   * A spreadsheet runs a cell that starts with one of these signs as a formula, so such text gets a
   * leading apostrophe. Plain signed numbers stay numbers.
   */
  public static String text(String value) {
    String text = value == null ? "" : value;
    if (!text.isEmpty()
        && "=+-@\t\r".indexOf(text.charAt(0)) >= 0
        && !text.matches("[+-]?[0-9]+(\\.[0-9]+)?")) {
      return "'" + text;
    }
    return text;
  }

  /** The text, in quotes only when it needs them. */
  public static String cell(String value) {
    String text = text(value);
    if (text.contains(",") || text.contains("\"") || text.contains("\n") || text.contains("\r")) {
      return "\"" + text.replace("\"", "\"\"") + "\"";
    }
    return text;
  }
}
