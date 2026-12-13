package in.medmate.pharmacy.domain.customer;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class SectionRules {

  public static final String DETAILS = "Section details are required";
  public static final String NAME_REQUIRED = "Name is required";
  public static final String NAME_INVALID = "Name is not valid";
  public static final String NAME_TAKEN = "Name is already listed";
  public static final String POSITION = "Position is not valid";
  public static final String PUBLISHED = "Published is not valid";
  public static final String CATEGORY = "Add a category";
  public static final String CATEGORY_INVALID = "Category is not valid";
  public static final String CATEGORY_TAKEN = "Category is already listed";
  public static final String TOO_MANY = "Too many categories";
  public static final String IMAGE = "Category image is not valid";
  public static final String TOO_MANY_IMAGES = "Too many category images";
  public static final String NOT_FOUND = "Section was not found";

  private static final BigDecimal MAX_POSITION = new BigDecimal("10000");

  SectionRules() {}

  public record ImageDraft(String url) {}

  public record CategoryDraft(String name, String nameKey, List<ImageDraft> images) {}

  public record Draft(
      String title,
      String titleKey,
      int position,
      boolean published,
      List<CategoryDraft> categories) {}

  public static Draft section(Map<String, Object> body) {
    String title = title(body.get("title"));
    return new Draft(
        title,
        title.toLowerCase(Locale.ROOT),
        position(body.get("position")),
        published(body.get("published")),
        categories(body.get("categories")));
  }

  private static String title(Object value) {
    if (!(value instanceof String raw) || raw.isBlank()) {
      throw new Invalid(NAME_REQUIRED);
    }
    String trimmed = raw.trim();
    if (trimmed.length() > 80) {
      throw new Invalid(NAME_INVALID);
    }
    return trimmed;
  }

  private static int position(Object value) {
    if (value == null) {
      return 0;
    }
    if (!(value instanceof Number number)) {
      throw new Invalid(POSITION);
    }
    BigDecimal decimal;
    try {
      decimal = new BigDecimal(number.toString());
    } catch (NumberFormatException ex) {
      throw new Invalid(POSITION);
    }
    if (decimal.stripTrailingZeros().scale() > 0) {
      throw new Invalid(POSITION);
    }
    if (decimal.compareTo(BigDecimal.ZERO) < 0 || decimal.compareTo(MAX_POSITION) > 0) {
      throw new Invalid(POSITION);
    }
    return decimal.intValue();
  }

  private static boolean published(Object value) {
    if (value == null) {
      return false;
    }
    if (value instanceof Boolean bit) {
      return bit;
    }
    throw new Invalid(PUBLISHED);
  }

  private static List<CategoryDraft> categories(Object value) {
    if (value == null) {
      return List.of();
    }
    if (!(value instanceof List<?> raw)) {
      throw new Invalid(CATEGORY);
    }
    if (raw.size() > 12) {
      throw new Invalid(TOO_MANY);
    }
    List<CategoryDraft> categories = new ArrayList<>();
    Set<String> seen = new LinkedHashSet<>();
    for (Object item : raw) {
      if (!(item instanceof Map<?, ?> map)) {
        throw new Invalid(CATEGORY_INVALID);
      }
      String name = categoryName(text(map.get("name")));
      String key = name.toLowerCase(Locale.ROOT);
      if (!seen.add(key)) {
        throw new Invalid(CATEGORY_TAKEN);
      }
      categories.add(new CategoryDraft(name, key, images(map.get("images"))));
    }
    return categories;
  }

  private static String categoryName(String raw) {
    if (raw == null || raw.isBlank()) {
      throw new Invalid(CATEGORY_INVALID);
    }
    String trimmed = raw.trim();
    if (trimmed.length() > 80) {
      throw new Invalid(CATEGORY_INVALID);
    }
    return trimmed;
  }

  private static List<ImageDraft> images(Object value) {
    if (value == null) {
      return List.of();
    }
    if (!(value instanceof List<?> raw)) {
      throw new Invalid(IMAGE);
    }
    if (raw.size() > 6) {
      throw new Invalid(TOO_MANY_IMAGES);
    }
    List<ImageDraft> images = new ArrayList<>();
    for (Object item : raw) {
      String url = text(item);
      if (url == null || url.isBlank() || url.trim().length() > 500) {
        throw new Invalid(IMAGE);
      }
      images.add(new ImageDraft(url.trim()));
    }
    return images;
  }

  private static String text(Object value) {
    if (value instanceof String raw) {
      return raw;
    }
    return null;
  }
}
