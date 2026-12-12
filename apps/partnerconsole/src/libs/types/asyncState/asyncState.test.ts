import { describe, expect, it } from "vitest";
import { asyncView, beginList, fail, idle, rejectedText, succeed, succeedTask } from "./asyncState";

describe("asyncState", () => {
  it("tracks loading without clearing rows that are already on screen", () => {
    const fresh = idle<string>();
    beginList(fresh);
    expect(asyncView(fresh).isLoading).toBe(true);
    succeed(fresh, "rows");
    beginList(fresh);
    expect(fresh.data).toBe("rows");
    expect(fresh.status).toBe("succeeded");
    succeedTask(idle(1));
    const failed = idle("kept");
    fail(failed, rejectedText("", "Could not load"));
    expect(failed.error).toBe("Could not load");
    expect(rejectedText("Closed", "Could not load")).toBe("Closed");
    expect(rejectedText(12, "Could not load")).toBe("Could not load");
    expect(asyncView(failed).isError).toBe(true);
    expect(asyncView(idle()).isLoading).toBe(false);
  });
});
