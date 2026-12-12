import { fireEvent, render, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import { PIN_MESSAGE } from "./pin";
import { PharmacyPin } from "./PharmacyPin";

describe("PharmacyPin", () => {
  it("posts the pin into the map and ignores a message from somewhere else", () => {
    vi.stubEnv("VITE_GOOGLE_MAPS_API_KEY", "map key");
    const onPin = vi.fn();
    const posted: unknown[] = [];
    const fake = { postMessage: (data: unknown) => posted.push(data) };
    const view = render(<PharmacyPin latitude={null} longitude={null} onPin={onPin} />);
    const frame = screen.getByTitle("Pharmacy location map") as HTMLIFrameElement;
    expect(frame.getAttribute("src")).toContain("key=map%20key");

    Object.defineProperty(frame, "contentWindow", {
      configurable: true,
      get: () => null,
    });
    fireEvent.load(frame);
    expect(posted).toEqual([]);

    Object.defineProperty(frame, "contentWindow", {
      configurable: true,
      get: () => fake,
    });
    fireEvent.load(frame);
    view.rerender(<PharmacyPin latitude={12.9} longitude={77.5} onPin={onPin} />);
    expect(posted.length).toBeGreaterThan(0);

    const data = {
      type: PIN_MESSAGE,
      latitude: 12.9,
      longitude: 77.5,
      address: "12 Market",
    };
    window.dispatchEvent(
      new MessageEvent("message", {
        origin: window.location.origin,
        data,
        source: fake as unknown as MessageEventSource,
      }),
    );
    expect(onPin).toHaveBeenCalledWith(expect.objectContaining({ latitude: 12.9 }));

    window.dispatchEvent(
      new MessageEvent("message", {
        origin: window.location.origin,
        data: { type: "other" },
        source: fake as unknown as MessageEventSource,
      }),
    );
    window.dispatchEvent(
      new MessageEvent("message", {
        origin: window.location.origin,
        data,
        source: window,
      }),
    );
    expect(onPin).toHaveBeenCalledTimes(1);

    view.unmount();
    vi.stubEnv("VITE_GOOGLE_MAPS_API_KEY", undefined as unknown as string);
    const frameProto = HTMLIFrameElement.prototype;
    const contentWindow = Object.getOwnPropertyDescriptor(frameProto, "contentWindow");
    Object.defineProperty(frameProto, "contentWindow", { configurable: true, get: () => null });
    const again = render(<PharmacyPin latitude={1} longitude={2} onPin={onPin} />);
    expect(screen.getByTitle("Pharmacy location map").getAttribute("src")).toBe(
      "/pharmacy-pin/index.html",
    );
    again.unmount();
    if (contentWindow) Object.defineProperty(frameProto, "contentWindow", contentWindow);
  });
});
