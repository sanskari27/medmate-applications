package in.medmate.pharmacy.domain.identity;

public final class PageRules {

  public static final int DEFAULT_PAGE = 1;
  public static final int DEFAULT_SIZE = 25;
  public static final int MAX_SIZE = 100;

  public record Page(int page, int size) {}

  PageRules() {}

  public static Page parse(String pageRaw, String sizeRaw) {
    int page = part(pageRaw, DEFAULT_PAGE);
    int size = part(sizeRaw, DEFAULT_SIZE);
    if (page < 1 || size < 1 || size > MAX_SIZE || (long) (page - 1) * size > Integer.MAX_VALUE) {
      return null;
    }
    return new Page(page, size);
  }

  private static int part(String raw, int fallback) {
    if (raw == null || raw.isBlank()) {
      return fallback;
    }
    try {
      return Integer.parseInt(raw.trim());
    } catch (NumberFormatException exception) {
      return -1;
    }
  }
}
