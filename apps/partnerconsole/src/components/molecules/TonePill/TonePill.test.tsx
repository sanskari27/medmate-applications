import { cleanup, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it } from "vitest";
import { expiryPillTone, hashTone, NameCell, TonePill } from "./TonePill";

afterEach(() => {
  cleanup();
});

describe("TonePill", () => {
  it("renders a dotted status pill", () => {
    render(
      <TonePill tone="green" dot title="Ready" className="ml-1">
        Active
      </TonePill>,
    );
    expect(screen.getByText("Active").className).toContain("bg-wash");
    expect(screen.getByTitle("Ready")).toBeTruthy();
  });

  it("renders a default gray pill without a dot", () => {
    render(<TonePill>Muted</TonePill>);
    expect(screen.getByText("Muted").className).toContain("bg-gray-pill");
  });

  it("maps expiry and hashed category tones", () => {
    expect(expiryPillTone("rose")).toBe("rose");
    expect(expiryPillTone("gold")).toBe("amber");
    expect(expiryPillTone("gray")).toBe("gray");
    expect(hashTone("Rent")).toBe(hashTone("Rent"));
    expect(hashTone("")).toBe("green");
  });

  it("renders a name cell with and without a subtitle", () => {
    const { rerender } = render(<NameCell title="Ada" subtitle="+91 98860 12345" />);
    expect(screen.getByText("Ada")).toBeTruthy();
    expect(screen.getByText("+91 98860 12345")).toBeTruthy();
    rerender(<NameCell title="Walk-in" />);
    expect(screen.getByText("Walk-in")).toBeTruthy();
    expect(screen.queryByText("+91 98860 12345")).toBeNull();
  });
});
