package in.medmate.pharmacy.feature.system.dto;

import in.medmate.pharmacy.application.system.records.SystemOutput;

public record SystemResponse(String name) {

  public static SystemResponse from(SystemOutput output) {
    return new SystemResponse(output.name());
  }
}
