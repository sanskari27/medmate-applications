import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { OpeningHoursFields } from "./OpeningHoursFields";
import { WEEKDAYS, type OpeningHour } from "./hours";

const monday: OpeningHour = { day: "monday", closed: false, opensAt: "09:00", closesAt: "18:00" };
const tuesday: OpeningHour = { day: "tuesday", closed: true, opensAt: "", closesAt: "" };

afterEach(cleanup);

describe("OpeningHoursFields", () => {
  it("edits the times, closes an open day, and opens a closed one", () => {
    const onChange = vi.fn();
    render(<OpeningHoursFields hours={[monday, tuesday]} className="hours" onChange={onChange} />);
    fireEvent.change(screen.getByLabelText("Monday opens"), { target: { value: "10:15:00" } });
    expect(onChange).toHaveBeenLastCalledWith([{ ...monday, opensAt: "10:15" }, tuesday]);
    fireEvent.change(screen.getByLabelText("Monday closes"), { target: { value: "19:00" } });
    expect(onChange).toHaveBeenLastCalledWith([{ ...monday, closesAt: "19:00" }, tuesday]);

    fireEvent.click(screen.getByRole("switch", { name: "Monday open", checked: true }));
    expect(onChange).toHaveBeenLastCalledWith([
      { day: "monday", closed: true, opensAt: "", closesAt: "" },
      tuesday,
    ]);
    expect(screen.queryByLabelText("Tuesday opens")).toBeNull();
    fireEvent.click(screen.getByRole("switch", { name: "Tuesday open", checked: false }));
    expect(onChange).toHaveBeenLastCalledWith([monday, { ...tuesday, closed: false }]);
  });

  it("copies Monday to every day once Monday has both times", () => {
    const onChange = vi.fn();
    const view = render(<OpeningHoursFields hours={[monday, tuesday]} onChange={onChange} />);
    const copy = screen.getByRole("button", {
      name: "Copy Monday to all days",
    }) as HTMLButtonElement;
    fireEvent.click(copy);
    expect(onChange).toHaveBeenCalledWith(WEEKDAYS.map(([day]) => ({ ...monday, day })));
    for (const hours of [[], [{ ...monday, closesAt: "" }], [{ ...tuesday, day: "monday" }]]) {
      view.rerender(<OpeningHoursFields hours={hours} onChange={onChange} />);
      expect(copy.disabled).toBe(true);
    }
  });
});
