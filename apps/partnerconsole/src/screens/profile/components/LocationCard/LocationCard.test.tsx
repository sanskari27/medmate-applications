import { fireEvent, render, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import { PIN_MESSAGE } from "@/components/organisms/PharmacyPin/pin";
import type { ProfileForm } from "@/libs/utils/profileUtils/model";
import { LocationCard } from "./LocationCard";

const draft = {
  address: "",
  city: "Kept",
  state: "",
  pincode: "",
  latitude: 12.9,
  longitude: 77.5,
} as ProfileForm;

describe("LocationCard", () => {
  it("edits the address and fills only its empty fields from a map pin", () => {
    const onChange = vi.fn();
    render(<LocationCard draft={draft} onChange={onChange} />);
    fireEvent.change(screen.getByLabelText("Billing address"), { target: { value: "Road" } });
    fireEvent.change(screen.getByLabelText("State"), { target: { value: "Karnataka" } });
    fireEvent.change(screen.getByLabelText("City"), { target: { value: "Bengaluru" } });
    fireEvent.change(screen.getByLabelText("Pincode"), { target: { value: "560001" } });
    expect(onChange.mock.calls).toEqual([
      [{ address: "Road" }],
      [{ state: "Karnataka" }],
      [{ city: "Bengaluru" }],
      [{ pincode: "560001" }],
    ]);

    const frame = screen.getByTitle("Pharmacy location map") as HTMLIFrameElement;
    const fake = { postMessage() {} };
    Object.defineProperty(frame, "contentWindow", { configurable: true, get: () => fake });
    window.dispatchEvent(
      new MessageEvent("message", {
        origin: window.location.origin,
        data: { type: PIN_MESSAGE, latitude: 1, longitude: 2, address: "Lane", city: "Other" },
        source: fake as unknown as MessageEventSource,
      }),
    );
    expect(onChange).toHaveBeenLastCalledWith({ latitude: 1, longitude: 2, address: "Lane" });
  });
});
