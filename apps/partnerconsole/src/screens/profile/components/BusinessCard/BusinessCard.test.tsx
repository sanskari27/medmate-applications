import { fireEvent, render, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import type { ProfileForm } from "@/libs/utils/profileUtils/model";
import { BusinessCard } from "./BusinessCard";

function draft(patch: Partial<ProfileForm> = {}): ProfileForm {
  return {
    name: "Sri Sai",
    tagline: "",
    email: "",
    address: "",
    city: "",
    state: "",
    pincode: "",
    latitude: 12.9,
    longitude: 77.5,
    businessTypes: [],
    industry: "",
    registrationType: "",
    pharmacyType: "pharmacy",
    gstin: "",
    pan: "",
    drugLicenceNo: "",
    fssaiNo: "",
    tradeLicenceNo: "",
    enableTds: false,
    enableTcs: false,
    eInvoicing: false,
    pharmacistName: "",
    extraDetails: [],
    openingHours: [],
    includeOpeningHours: false,
    removeLogo: false,
    removeBanner: false,
    files: {},
    ...patch,
  };
}

describe("BusinessCard", () => {
  it("edits the business fields and keeps the phone read-only", () => {
    const onChange = vi.fn();
    const view = render(<BusinessCard draft={draft()} phone="9886012345" onChange={onChange} />);
    fireEvent.change(screen.getByLabelText("Business name *"), { target: { value: "New" } });
    fireEvent.change(screen.getByLabelText("Tagline"), { target: { value: "Late" } });
    fireEvent.change(screen.getByLabelText("Email"), { target: { value: "a@b.c" } });
    expect(onChange.mock.calls).toEqual([
      [{ name: "New" }],
      [{ tagline: "Late" }],
      [{ email: "a@b.c" }],
    ]);
    const phone = screen.getByLabelText("Phone") as HTMLInputElement;
    expect(phone.readOnly).toBe(true);
    expect(phone.value).not.toBe("");
    view.rerender(<BusinessCard draft={draft()} phone="" onChange={onChange} />);
    expect(phone.value).toBe("");
  });
});
