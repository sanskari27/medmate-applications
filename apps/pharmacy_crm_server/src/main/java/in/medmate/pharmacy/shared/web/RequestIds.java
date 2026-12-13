package in.medmate.pharmacy.shared.web;

import java.util.UUID;

public final class RequestIds {

  private RequestIds() {}

  public static String resolve(String header) {
    if (header != null && header.matches("[A-Za-z0-9\\-]{1,64}")) {
      return header;
    }
    return UUID.randomUUID().toString();
  }
}
