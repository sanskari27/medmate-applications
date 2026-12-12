import { describe, expect, it } from "vitest";
import { API_PRODUCTION_ORIGIN } from "./api.constants";

describe("api constants", () => {
  it("points production at the pharmacy server", () => {
    expect(API_PRODUCTION_ORIGIN).toBe("https://pharmacy-server.medmate.in");
  });
});
