import { describe, expect, it } from "vitest";
import { idleState } from "./asyncState";

describe("idleState", () => {
  it("starts idle with no error", () => {
    expect(idleState()).toEqual({ data: null, status: "idle", error: null });
    expect(idleState("ready")).toEqual({ data: "ready", status: "idle", error: null });
  });
});
