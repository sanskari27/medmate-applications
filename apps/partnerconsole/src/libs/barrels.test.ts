import { describe, expect, it } from "vitest";
import * as apiConstants from "@/libs/constants/api";
import * as appConstants from "@/libs/constants/app";
import * as authConstants from "@/libs/constants/auth";
import * as apiTypes from "@/libs/types/api.types";
import * as commonTypes from "@/libs/types/common.types";
import * as authTypes from "@/libs/utils/authUtils/auth.types";
import * as posted from "@/libs/utils/billingUtils/posted";
import * as onlineOrderTypes from "@/libs/utils/onlineOrdersUtils/types";

describe("barrel exports", () => {
  it("re-exports the public modules", () => {
    expect(apiConstants.API_PRODUCTION_ORIGIN).toContain("medmate.in");
    expect(appConstants.SESSION_STORAGE_KEY).toBe("medmate.dispensary.session");
    expect(appConstants.BILLING_STORAGE_KEY).toBe("medmate.dispensary.billing");
    expect(authConstants.AUTH_SESSION_STARTED).toBe("auth/sessionStarted");
    expect(apiTypes).toBeTypeOf("object");
    expect(commonTypes).toBeTypeOf("object");
    expect(authTypes).toBeTypeOf("object");
    expect(posted).toBeTypeOf("object");
    expect(onlineOrderTypes).toBeTypeOf("object");
  });
});
