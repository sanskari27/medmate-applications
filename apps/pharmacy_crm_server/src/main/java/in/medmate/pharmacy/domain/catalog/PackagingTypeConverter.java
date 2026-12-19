package in.medmate.pharmacy.domain.catalog;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

@Converter
public class PackagingTypeConverter implements AttributeConverter<PackagingType, String> {

  @Override
  public String convertToDatabaseColumn(PackagingType value) {
    return value == null ? null : value.wire();
  }

  @Override
  public PackagingType convertToEntityAttribute(String raw) {
    return PackagingType.parse(raw);
  }
}
