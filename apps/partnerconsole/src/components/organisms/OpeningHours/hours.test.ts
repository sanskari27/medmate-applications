import { describe, expect, it } from "vitest";
import { closedWeek, openingHoursFrom, serializeOpeningHours, WEEKDAYS } from "./hours";

describe("opening hours", () => {
  it("builds a closed week and drops an empty schedule", () => {
    expect(closedWeek()).toHaveLength(WEEKDAYS.length);
    expect(closedWeek().every((hour) => hour.closed && hour.opensAt === "")).toBe(true);
    expect(openingHoursFrom(null)).toBeNull();
    expect(openingHoursFrom(undefined)).toBeNull();
    expect(openingHoursFrom([])).toBeNull();
  });

  it("fills missing days and clears times when a day is closed", () => {
    const hours = openingHoursFrom([
      { day: "monday", closed: false, opensAt: "09:00", closesAt: null },
      { day: "tuesday", closed: true, opensAt: "09:00", closesAt: "18:00" },
      { day: "wednesday", closed: false, opensAt: null, closesAt: "18:00" },
    ]);
    expect(hours?.find((hour) => hour.day === "monday")).toEqual({
      day: "monday",
      closed: false,
      opensAt: "09:00",
      closesAt: "",
    });
    expect(hours?.find((hour) => hour.day === "tuesday")).toEqual({
      day: "tuesday",
      closed: true,
      opensAt: "",
      closesAt: "",
    });
    expect(hours?.find((hour) => hour.day === "wednesday")?.closesAt).toBe("18:00");
    expect(hours?.find((hour) => hour.day === "sunday")).toEqual({
      day: "sunday",
      closed: true,
      opensAt: "",
      closesAt: "",
    });
  });

  it("serializes closed days and blank times as null", () => {
    expect(
      serializeOpeningHours([
        { day: "monday", closed: false, opensAt: "09:00", closesAt: "18:00" },
        { day: "tuesday", closed: false, opensAt: "", closesAt: "" },
        { day: "wednesday", closed: true, opensAt: "09:00", closesAt: "18:00" },
      ]),
    ).toEqual([
      { day: "monday", closed: false, opensAt: "09:00", closesAt: "18:00" },
      { day: "tuesday", closed: false, opensAt: null, closesAt: null },
      { day: "wednesday", closed: true, opensAt: null, closesAt: null },
    ]);
  });
});
