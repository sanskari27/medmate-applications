package in.medmate.pharmacy.application.riders;

import java.util.List;
import java.util.Map;

public record RiderForm(
    Map<String, String> text,
    Map<String, Named> documents,
    List<Named> photos,
    List<String> latitudes,
    List<String> longitudes) {

  public record Named(String fileName, byte[] body) {}
}
