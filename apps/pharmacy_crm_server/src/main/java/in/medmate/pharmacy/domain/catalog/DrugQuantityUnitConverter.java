package in.medmate.pharmacy.domain.catalog;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

@Converter
public class DrugQuantityUnitConverter implements AttributeConverter<QuantityUnit, String> {

  @Override
  public String convertToDatabaseColumn(QuantityUnit value) {
    return value == null ? null : value.wire();
  }

  @Override
  public QuantityUnit convertToEntityAttribute(String raw) {
    if (raw == null || raw.isBlank() || "er".equalsIgnoreCase(raw.trim())) {
      return QuantityUnit.COUNT;
    }
    QuantityUnit unit = QuantityUnit.parse(raw);
    return unit != null && unit.drug() ? unit : null;
  }
}
