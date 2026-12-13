package in.medmate.pharmacy.application.reports;

import in.medmate.pharmacy.domain.reports.ReportMoney;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public record ReportSheet(
    boolean worksheet,
    String disclaimer,
    String id,
    String name,
    String description,
    LocalDate from,
    LocalDate to,
    String label,
    boolean asOfToday,
    List<Column> columns,
    List<Map<String, Object>> rows,
    Map<String, Object> totals,
    String note) {

  public record Column(String key, String label, boolean money, boolean num) {}

  public String csv() {
    StringBuilder out = new StringBuilder();
    out.append(line(labels()));
    for (Map<String, Object> row : rows) {
      out.append(line(values(row)));
    }
    if (totals != null) {
      out.append(line(values(totals)));
    }
    return out.toString();
  }

  private List<String> labels() {
    List<String> labels = new ArrayList<>();
    for (Column column : columns) {
      labels.add(column.label());
    }
    return labels;
  }

  private List<String> values(Map<String, Object> row) {
    List<String> values = new ArrayList<>();
    for (Column column : columns) {
      Object value = row.get(column.key());
      values.add(value == null ? "" : String.valueOf(value));
    }
    return values;
  }

  private static String line(List<String> cells) {
    StringBuilder out = new StringBuilder();
    for (int index = 0; index < cells.size(); index++) {
      if (index > 0) {
        out.append(',');
      }
      out.append(ReportMoney.csv(cells.get(index)));
    }
    out.append('\n');
    return out.toString();
  }
}
