import { describe, expect, it } from "vitest";
import { loginAccountType } from "./loginAccountType";

describe("loginAccountType", () => {
  it("asks for an admin on the admin host", () => {
    expect(loginAccountType("admin.medmate.in")).toBe("admin");
  });

  it("asks for staff on the team host", () => {
    expect(loginAccountType("team.medmate.in")).toBe("staff");
  });

  it("keeps both kinds on a local host", () => {
    expect(loginAccountType("localhost")).toBe("platform");
    expect(loginAccountType("127.0.0.1")).toBe("platform");
  });
});
