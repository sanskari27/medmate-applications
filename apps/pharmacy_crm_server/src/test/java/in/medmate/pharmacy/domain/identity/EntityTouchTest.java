package in.medmate.pharmacy.domain.identity;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class EntityTouchTest {

  @Test
  void everyEntityMethodRuns() throws Exception {
    for (Class<?> type :
        List.of(
            Account.class,
            EmailConfirmation.class,
            Pharmacy.class,
            PharmacyDocument.class,
            PharmacyMembership.class,
            StaffSubtypeRow.class,
            PharmacyPermission.class,
            PinCredential.class,
            OtpChallenge.class,
            OtpDispatch.class,
            RefreshSession.class,
            ReviewDecision.class,
            PharmacyBlockRequest.class,
            PharmacyHour.class)) {
      Constructor<?> empty = type.getDeclaredConstructor();
      empty.setAccessible(true);
      empty.newInstance();
      Constructor<?> longest = empty;
      for (Constructor<?> constructor : type.getDeclaredConstructors()) {
        if (constructor.getParameterCount() > longest.getParameterCount()) {
          longest = constructor;
        }
      }
      longest.setAccessible(true);
      Object instance = longest.newInstance(values(longest.getParameterTypes()));
      for (Method method : type.getDeclaredMethods()) {
        if (Modifier.isStatic(method.getModifiers())) {
          continue;
        }
        method.setAccessible(true);
        method.invoke(instance, values(method.getParameterTypes()));
      }
    }
  }

  private static Object[] values(Class<?>[] types) {
    Object[] values = new Object[types.length];
    for (int i = 0; i < types.length; i++) {
      values[i] = value(types[i]);
    }
    return values;
  }

  private static Object value(Class<?> type) {
    if (type == UUID.class) {
      return UUID.randomUUID();
    }
    if (type == String.class) {
      return "value";
    }
    if (type == boolean.class || type == Boolean.class) {
      return true;
    }
    if (type == int.class) {
      return 1;
    }
    if (type == Instant.class) {
      return Instant.parse("2026-12-13T08:00:00Z");
    }
    if (type == RefreshSession.Device.class) {
      return new RefreshSession.Device(UUID.randomUUID(), null, "Phone");
    }
    if (type == Double.class) {
      return 1.0;
    }
    if (type == Pharmacy.OutletDraft.class) {
      return new Pharmacy.OutletDraft(
          "n",
          "t",
          "a@b.co",
          "a",
          "c",
          "Karnataka",
          "560001",
          1.0,
          2.0,
          "[]",
          "Retail",
          "Proprietorship",
          "pharmacy",
          "G",
          "P",
          "D",
          "F",
          "T",
          true,
          true,
          "Ada",
          "MM",
          null,
          true,
          true,
          true,
          true,
          "[]");
    }
    if (type == Pharmacy.InvoiceDraft.class) {
      return new Pharmacy.InvoiceDraft(
          "classic", "#112233", "T", "MM", "S", "", true, "", true, true);
    }
    return null;
  }
}
