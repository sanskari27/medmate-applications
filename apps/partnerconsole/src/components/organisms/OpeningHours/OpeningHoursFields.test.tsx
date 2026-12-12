import { fireEvent, render, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import { OpeningHoursFields } from "./OpeningHoursFields";
import type { OpeningHour } from "./hours";

const monday: OpeningHour = { day: "monday", closed: false, opensAt: "09:00", closesAt: "18:00" };

describe("OpeningHoursFields", () => {
  it("opens a missing day and clears the times when it closes", () => {
    const onChange = vi.fn();
    const view = render(
      <OpeningHoursFields
        hours={[monday, { day: "tuesday", closed: true, opensAt: "", closesAt: "" }]}
        className="hours"
        onChange={onChange}
      />,
    );
    expect(screen.getByText("Open timings")).toBeTruthy();

    fireEvent.change(screen.getByLabelText("Monday Opens"), { target: { value: "10:15:00" } });
    fireEvent.change(screen.getByLabelText("Monday Closes"), { target: { value: "19:00" } });
    fireEvent.change(screen.getByLabelText("Tuesday Opens"), { target: { value: "11:00" } });
    expect(JSON.stringify(onChange.mock.calls)).toContain("10:15");

    fireEvent.click(screen.getByLabelText("Monday Closed"));
    const closed = onChange.mock.calls
      .map((call) => call[0] as OpeningHour[])
      .find((hours) => hours.find((hour) => hour.day === "monday")?.closed);
    expect(closed?.find((hour) => hour.day === "monday")).toMatchObject({
      closed: true,
      opensAt: "",
      closesAt: "",
    });

    view.rerender(
      <OpeningHoursFields
        hours={[{ ...monday, closed: true, opensAt: "", closesAt: "" }]}
        onChange={onChange}
      />,
    );
    fireEvent.click(screen.getByLabelText("Monday Closed"));
    const opened = onChange.mock.calls.at(-1)?.[0] as OpeningHour[];
    expect(opened.find((hour) => hour.day === "monday")?.closed).toBe(false);
  });
});
