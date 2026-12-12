import { fireEvent, render, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import type { Admission } from "@/libs/utils/wardsUtils/model";
import { AdmissionsTable } from "./AdmissionsTable";

function admission(overrides: Partial<Admission> = {}): Admission {
  return {
    id: "a1",
    name: "Ada",
    uhid: "UH1",
    phone: null,
    age: 40,
    gender: "Female",
    wardId: "w1",
    wardName: "General",
    bed: "G-1",
    doctor: "Rao",
    diagnosis: null,
    payerType: "insurance",
    insurer: "Star",
    policyNo: null,
    admittedAt: "2026-06-15T12:00:00Z",
    status: "admitted",
    days: 1,
    dailyRate: "100.00",
    outstanding: "20",
    ...overrides,
  };
}

describe("AdmissionsTable", () => {
  it("filters rows and opens a patient", () => {
    const onOpen = vi.fn();
    const now = Date.parse("2026-06-15T12:00:00Z");
    render(
      <AdmissionsTable
        now={now}
        onOpen={onOpen}
        admissions={[
          admission(),
          admission({
            id: "a2",
            name: "Bea",
            age: null,
            gender: null,
            doctor: null,
            payerType: "self",
            insurer: null,
            outstanding: "0",
          }),
          admission({
            id: "a3",
            name: "Cia",
            payerType: "insurance",
            insurer: null,
            outstanding: "0",
          }),
        ]}
      />,
    );
    fireEvent.click(screen.getByText("Ada"));
    expect(onOpen).toHaveBeenCalledWith("a1");
    fireEvent.change(screen.getByLabelText("Search admissions"), { target: { value: "bea" } });
    expect(screen.queryByText("Ada")).toBeNull();
    expect(screen.getByText("Bea")).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Search admissions"), { target: { value: "nobody" } });
    expect(screen.getByText("No admitted patients.")).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Search admissions"), { target: { value: "   " } });
    expect(screen.getByText("Cia")).toBeTruthy();
  });

  it("shows the empty table", () => {
    render(<AdmissionsTable admissions={[]} now={Date.now()} onOpen={vi.fn()} />);
    expect(screen.getByText("No admitted patients.")).toBeTruthy();
  });
});
