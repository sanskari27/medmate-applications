package in.medmate.pharmacy.domain.catalog;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

@Converter
public class FmcgQuantityUnitConverter implements AttributeConverter<QuantityUnit, String> {

  @Override
  public String convertToDatabaseColumn(QuantityUnit value) {
    return value == null ? null : value.wire();
  }

  @Override
  public QuantityUnit convertToEntityAttribute(String raw) {
    return QuantityUnit.parse(raw);
  }
}
