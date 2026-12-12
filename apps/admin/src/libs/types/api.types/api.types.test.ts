import { describe, expect, it } from "vitest";
import type { Session } from "./api.types";
import * as apiTypes from "./index";

describe("api types", () => {
  it("accepts a session object", () => {
    const session: Session = {
      accessToken: "access",
      refreshToken: "refresh",
      expiresIn: 900,
      account: {
        id: "account-id",
        accountType: "admin",
        phone: "+919876543210",
        displayName: "Ada",
        pharmacyId: null,
        pharmacyRole: null,
        verificationStatus: null,
        rejection: null,
        subtypes: [],
        permissions: [],
        pinSetupRequired: false,
      },
    };
    expect(session.account.accountType).toBe("admin");
    expect(apiTypes).toBeTypeOf("object");
  });
});
