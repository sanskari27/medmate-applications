import { fireEvent, render, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import type { ProfileForm } from "@/libs/utils/profileUtils/model";
import { BUSINESS_TYPES } from "@/screens/profile/model/options";
import { CategoriesCard } from "./CategoriesCard";

function draft(patch: Partial<ProfileForm> = {}): ProfileForm {
  return {
    name: "Sri Sai",
    tagline: "",
    email: "",
    address: "",
    city: "",
    state: "",
    pincode: "",
    latitude: null,
    longitude: null,
    businessTypes: [BUSINESS_TYPES[0]],
    industry: "Pharmacy & Healthcare",
    registrationType: "Proprietorship",
    pharmacyType: "clinic",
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

describe("CategoriesCard", () => {
  it("keeps an unknown pharmacy type and toggles store categories", () => {
    const onChange = vi.fn();
    const view = render(<CategoriesCard draft={draft()} onChange={onChange} />);
    expect(screen.getByRole("option", { name: "clinic" })).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Pharmacy type"), { target: { value: "pharmacy" } });
    fireEvent.change(screen.getByLabelText("Industry Type"), { target: { value: "Retail" } });
    expect(onChange).toHaveBeenCalledWith({ industry: "Retail" });
    fireEvent.change(screen.getByLabelText("Business Registration Type"), {
      target: { value: "LLP" },
    });
    expect(onChange).toHaveBeenCalledWith({ registrationType: "LLP" });
    fireEvent.click(screen.getByRole("button", { name: BUSINESS_TYPES[1], pressed: false }));
    expect(onChange).toHaveBeenCalledWith({
      businessTypes: [BUSINESS_TYPES[0], BUSINESS_TYPES[1]],
    });
    view.rerender(
      <CategoriesCard
        draft={draft({
          pharmacyType: "pharmacy",
          industry: "Custom industry",
          registrationType: "Trust",
        })}
        onChange={onChange}
      />,
    );
    expect(screen.getByRole("option", { name: "Custom industry" })).toBeTruthy();
    expect(screen.getByRole("option", { name: "Trust" })).toBeTruthy();
    view.rerender(
      <CategoriesCard draft={draft({ pharmacyType: "pharmacy" })} onChange={onChange} />,
    );
    fireEvent.click(screen.getByRole("button", { name: BUSINESS_TYPES[0], pressed: true }));
    expect(onChange).toHaveBeenCalledWith({ businessTypes: [] });
  });
});
