package in.medmate.pharmacy.domain.identity;

import in.medmate.pharmacy.shared.text.Csv;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

public final class StaffRules {

  public static final Set<String> SUBTYPES =
      Arrays.stream(StaffRole.values())
          .filter(role -> role != StaffRole.ADMIN)
          .map(StaffRole::key)
          .collect(Collectors.toUnmodifiableSet());

  StaffRules() {}

  public static String displayName(String raw) {
    if (raw == null || raw.isBlank() || raw.trim().length() > 80) {
      return null;
    }
    return raw.trim();
  }

  public static String subtypesProblem(List<String> subtypes) {
    if (subtypes == null || subtypes.isEmpty()) {
      return "Choose a staff subtype";
    }
    for (String subtype : subtypes) {
      if (!SUBTYPES.contains(subtype)) {
        return "Staff subtype is not recognised";
      }
    }
    return null;
  }

  public static String permissionsProblem(List<String> permissions) {
    if (permissions == null) {
      return null;
    }
    for (String key : permissions) {
      if (!PermissionCatalog.valid(key)) {
        return "Permission key is invalid";
      }
    }
    return null;
  }

  public static List<String> distinct(List<String> values) {
    if (values == null) {
      return List.of();
    }
    LinkedHashSet<String> unique = new LinkedHashSet<>();
    for (String value : values) {
      if (value != null) {
        unique.add(value);
      }
    }
    return List.copyOf(unique);
  }

  public record StaffCsvRow(
      String displayName, String phone, String access, boolean disabled, boolean pinSet) {}

  public static String csv(List<StaffCsvRow> rows) {
    StringBuilder out = new StringBuilder("name,phone,access,status,pin\n");
    for (StaffCsvRow row : rows) {
      out.append(cell(row.displayName()))
          .append(',')
          .append(cell(row.phone()))
          .append(',')
          .append(cell(row.access()))
          .append(',')
          .append(cell(row.disabled() ? "disabled" : "active"))
          .append(',')
          .append(cell(row.pinSet() ? "set" : "missing"))
          .append('\n');
    }
    return out.toString();
  }

  private static String cell(String value) {
    return "\"" + Csv.text(value).replace("\"", "\"\"") + "\"";
  }
}
