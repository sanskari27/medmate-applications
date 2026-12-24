package in.medmate.pharmacy.domain.identity;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Turns the browser line of a request into words such as "Chrome on Windows". Only these words are
 * stored, because the full line can point to one single device.
 */
public final class DeviceNames {

  /** In this order, because Edge and Opera also call themselves Chrome, and Chrome Safari. */
  private static final Map<String, String> BROWSERS = ordered();

  /** In this order, because an iPhone also says "Mac OS X", and Android says "Linux". */
  private static final Map<String, String> SYSTEMS = systems();

  DeviceNames() {}

  /** Null when it names nothing that we know. */
  public static String of(String userAgent) {
    if (userAgent == null) {
      return null;
    }
    if (userAgent.startsWith("okhttp")) {
      return "App on Android";
    }
    if (userAgent.contains("CFNetwork")) {
      return "App on iPhone";
    }
    String browser = first(BROWSERS, userAgent);
    String system = first(SYSTEMS, userAgent);
    if (browser == null || system == null) {
      return browser == null ? system : browser;
    }
    return browser + " on " + system;
  }

  private static String first(Map<String, String> names, String userAgent) {
    return names.entrySet().stream()
        .filter(entry -> userAgent.contains(entry.getKey()))
        .map(Map.Entry::getValue)
        .findFirst()
        .orElse(null);
  }

  private static Map<String, String> ordered() {
    Map<String, String> names = new LinkedHashMap<>();
    names.put("Edg", "Edge");
    names.put("OPR/", "Opera");
    names.put("Firefox/", "Firefox");
    names.put("FxiOS/", "Firefox");
    names.put("CriOS/", "Chrome");
    names.put("Chrome/", "Chrome");
    names.put("Safari/", "Safari");
    return names;
  }

  private static Map<String, String> systems() {
    Map<String, String> names = new LinkedHashMap<>();
    names.put("iPhone", "iPhone");
    names.put("iPad", "iPad");
    names.put("Android", "Android");
    names.put("Windows", "Windows");
    names.put("Mac OS X", "Mac");
    names.put("CrOS", "ChromeOS");
    names.put("Linux", "Linux");
    return names;
  }
}
