import { fireEvent, render, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import type { ProfileForm } from "@/libs/utils/profileUtils/model";
import { OpeningHoursCard } from "./OpeningHoursCard";

const draft = { openingHours: [] } as unknown as ProfileForm;

describe("OpeningHoursCard", () => {
  it("marks opening hours for inclusion", () => {
    const onChange = vi.fn();
    render(<OpeningHoursCard draft={draft} onChange={onChange} />);
    fireEvent.change(screen.getByLabelText("Monday Opens"), { target: { value: "09:00" } });
    expect(onChange).toHaveBeenCalledWith(expect.objectContaining({ includeOpeningHours: true }));
  });
});
