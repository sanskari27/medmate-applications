package in.medmate.pharmacy.feature.identity;

import in.medmate.pharmacy.application.identity.OutletService.FilePart;
import in.medmate.pharmacy.shared.exception.ApiException;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.springframework.web.multipart.MultipartFile;

public final class Uploads {

  public Uploads() {}

  public static FilePart read(MultipartFile file) {
    if (file == null || file.isEmpty()) {
      return null;
    }
    try {
      return new FilePart(file.getContentType(), file.getBytes());
    } catch (IOException exception) {
      throw ApiException.badRequest("Upload could not be read.");
    }
  }

  public static List<String> values(List<String> raw) {
    if (raw == null) {
      return List.of();
    }
    List<String> values = new ArrayList<>();
    for (String item : raw) {
      if (item == null || item.isBlank()) {
        continue;
      }
      for (String part : item.split(",")) {
        if (!part.isBlank()) {
          values.add(part.trim());
        }
      }
    }
    return values;
  }
}
