package in.medmate.pharmacy.shared.security;

import in.medmate.pharmacy.shared.exception.ApiException;

public final class CurrentPrincipal {

  private static final ThreadLocal<Principal> HOLDER = new ThreadLocal<>();

  private CurrentPrincipal() {}

  public static void set(Principal principal) {
    HOLDER.set(principal);
  }

  public static Principal current() {
    return HOLDER.get();
  }

  public static Principal require() {
    Principal current = current();
    if (current == null) {
      throw ApiException.unauthorized("Sign in to continue.");
    }
    return current;
  }

  public static void clear() {
    HOLDER.remove();
  }
}
