import { render } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { Age } from "./Age";

describe("Age", () => {
  it("shows how long an item waits, with the India time as a tooltip", () => {
    const since = new Date(Date.now() - 125 * 60_000).toISOString();
    const view = render(<Age since={since} />);
    expect(view.container.textContent).toBe("2 h 5 min");
    expect(view.container.querySelector("time")!.title).toMatch(/20\d\d/);
    expect(render(<Age since={null} />).container.textContent).toBe("—");
  });
});
