package in.medmate.pharmacy.feature.employees;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.application.employees.EmployeeService.FilePart;
import in.medmate.pharmacy.shared.exception.ApiException;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.web.multipart.MultipartFile;

public final class EmployeeForms {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final TypeReference<Map<String, Object>> MAP = new TypeReference<>() {};

  EmployeeForms() {}

  public static boolean rejected(JsonNode body) {
    return body != null && !body.isObject();
  }

  public static Map<String, Object> json(JsonNode body) {
    if (body == null || !body.isObject()) {
      return Map.of();
    }
    Map<String, Object> fields = JSON.convertValue(body, MAP);
    fields.remove("removePhoto");
    return fields;
  }

  public static boolean removePhoto(JsonNode body) {
    return body != null
        && body.isObject()
        && body.path("removePhoto").isBoolean()
        && body.path("removePhoto").booleanValue();
  }

  public static boolean removePhoto(String raw) {
    return Boolean.parseBoolean(raw);
  }

  public static Map<String, Object> fields(
      String name,
      String phone,
      String position,
      String department,
      String email,
      String address,
      String dob,
      String joinedOn,
      String employment,
      String salary,
      String status,
      String pan,
      String aadhaar,
      String bankName,
      String accountName,
      String accountNumber,
      String ifsc,
      String upi,
      String emergencyName,
      String emergencyPhone,
      String note,
      String bloodGroup) {
    Map<String, Object> fields = new LinkedHashMap<>();
    put(fields, "name", name);
    put(fields, "phone", phone);
    put(fields, "position", position);
    put(fields, "department", department);
    put(fields, "email", email);
    put(fields, "address", address);
    put(fields, "dob", dob);
    put(fields, "joinedOn", joinedOn);
    put(fields, "employment", employment);
    put(fields, "status", status);
    put(fields, "pan", pan);
    put(fields, "aadhaar", aadhaar);
    put(fields, "bankName", bankName);
    put(fields, "accountName", accountName);
    put(fields, "accountNumber", accountNumber);
    put(fields, "ifsc", ifsc);
    put(fields, "upi", upi);
    put(fields, "emergencyName", emergencyName);
    put(fields, "emergencyPhone", emergencyPhone);
    put(fields, "note", note);
    put(fields, "bloodGroup", bloodGroup);
    if (salary != null) {
      fields.put("salary", number(salary));
    }
    return fields;
  }

  public static FilePart file(MultipartFile file, String fallback) {
    if (file == null || file.isEmpty()) {
      return null;
    }
    try {
      return new FilePart(name(file.getOriginalFilename(), fallback), file.getBytes());
    } catch (IOException exception) {
      throw ApiException.badRequest("Upload could not be read.");
    }
  }

  public static List<FilePart> files(List<MultipartFile> files) {
    if (files == null) {
      return List.of();
    }
    List<FilePart> parts = new ArrayList<>();
    for (MultipartFile file : files) {
      FilePart part = file(file, "document");
      if (part != null) {
        parts.add(part);
      }
    }
    return parts;
  }

  private static void put(Map<String, Object> fields, String key, String value) {
    if (value != null) {
      fields.put(key, value);
    }
  }

  private static Object number(String raw) {
    try {
      return Integer.valueOf(raw.trim());
    } catch (NumberFormatException exception) {
      return raw;
    }
  }

  private static String name(String raw, String fallback) {
    if (raw == null || raw.isBlank()) {
      return fallback;
    }
    return raw.trim();
  }
}
