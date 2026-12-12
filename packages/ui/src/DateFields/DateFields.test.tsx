import { fireEvent, render, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import { DateFields } from "./DateFields";

describe("DateFields", () => {
  it("renders from and to dates", () => {
    const onFrom = vi.fn();
    const onTo = vi.fn();
    render(<DateFields from="2026-01-01" to="2026-01-31" onFrom={onFrom} onTo={onTo} />);
    fireEvent.change(screen.getByLabelText("From"), { target: { value: "2026-02-01" } });
    fireEvent.change(screen.getByLabelText("To"), { target: { value: "2026-02-02" } });
    expect(onFrom).toHaveBeenCalledWith("2026-02-01");
    expect(onTo).toHaveBeenCalledWith("2026-02-02");
  });
});
