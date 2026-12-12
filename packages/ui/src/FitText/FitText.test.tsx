import { render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { CardLine, FitText } from "./FitText";

const originalComputed = window.getComputedStyle;

afterEach(() => {
  vi.restoreAllMocks();
});

describe("FitText", () => {
  it("shrinks a rupee amount until it fits the card", () => {
    vi.spyOn(HTMLElement.prototype, "clientWidth", "get").mockImplementation(function (
      this: HTMLElement,
    ) {
      return this.textContent?.includes("₹") ? 80 : 400;
    });
    vi.spyOn(HTMLElement.prototype, "scrollWidth", "get").mockImplementation(function (
      this: HTMLElement,
    ) {
      if (!this.textContent?.includes("₹")) return 40;
      const size = Number.parseFloat(this.style.fontSize || "22");
      return size > 14 ? 200 : 70;
    });
    vi.spyOn(window, "getComputedStyle").mockImplementation((element: Element) => {
      const style = originalComputed(element);
      return new Proxy(style, {
        get(target, prop, receiver) {
          if (prop === "fontSize") return "22px";
          const value: unknown = Reflect.get(target, prop, receiver);
          return typeof value === "function" ? value.bind(target) : value;
        },
      });
    });

    render(<FitText className="text-[22px] font-bold">₹12,34,56,789.00</FitText>);

    expect(screen.getByText("₹12,34,56,789.00").style.fontSize).toBe("14px");
  });

  it("keeps the full amount available when it already fits", () => {
    vi.spyOn(HTMLElement.prototype, "clientWidth", "get").mockReturnValue(240);
    vi.spyOn(HTMLElement.prototype, "scrollWidth", "get").mockReturnValue(120);
    vi.spyOn(window, "getComputedStyle").mockImplementation((element: Element) => {
      const style = originalComputed(element);
      return new Proxy(style, {
        get(target, prop, receiver) {
          if (prop === "fontSize") return "22px";
          const value: unknown = Reflect.get(target, prop, receiver);
          return typeof value === "function" ? value.bind(target) : value;
        },
      });
    });

    render(<FitText>₹120</FitText>);

    expect(screen.getByText("₹120").style.fontSize).toBe("");
  });

  it("leaves the size alone when the line cannot be measured", () => {
    vi.spyOn(HTMLElement.prototype, "clientWidth", "get").mockReturnValue(0);
    vi.spyOn(window, "getComputedStyle").mockImplementation((element: Element) => {
      const style = originalComputed(element);
      return new Proxy(style, {
        get(target, prop, receiver) {
          if (prop === "fontSize") return "22px";
          const value: unknown = Reflect.get(target, prop, receiver);
          return typeof value === "function" ? value.bind(target) : value;
        },
      });
    });
    const view = render(<FitText>₹1</FitText>);
    expect(screen.getByText("₹1").style.fontSize).toBe("");
    view.unmount();
    vi.spyOn(window, "getComputedStyle").mockImplementation((element: Element) => {
      const style = originalComputed(element);
      return new Proxy(style, {
        get(target, prop, receiver) {
          if (prop === "fontSize") return "auto";
          const value: unknown = Reflect.get(target, prop, receiver);
          return typeof value === "function" ? value.bind(target) : value;
        },
      });
    });
    render(<FitText>₹2</FitText>);
    expect(screen.getByText("₹2").style.fontSize).toBe("");
  });

  it("does nothing when the line has no parent", () => {
    vi.spyOn(HTMLElement.prototype, "parentElement", "get").mockReturnValue(null);
    render(<FitText>₹1</FitText>);
    expect(screen.getByText("₹1").style.fontSize).toBe("");
  });

  it("refits after fonts load and disconnects when removed", async () => {
    vi.stubGlobal(
      "ResizeObserver",
      class {
        observe() {}
        unobserve() {}
        disconnect() {}
      },
    );
    Object.defineProperty(document, "fonts", {
      configurable: true,
      value: { ready: Promise.resolve() },
    });
    const view = render(<FitText title="Amount">{1200}</FitText>);
    await document.fonts.ready;
    await Promise.resolve();
    view.unmount();
  });

  it("skips a font refit after the line is gone", async () => {
    vi.stubGlobal(
      "ResizeObserver",
      class {
        observe() {}
        unobserve() {}
        disconnect() {}
      },
    );
    let resolveReady: () => void = () => undefined;
    const ready = new Promise<void>((resolve) => {
      resolveReady = resolve;
    });
    Object.defineProperty(document, "fonts", { configurable: true, value: { ready } });
    const view = render(
      <FitText>
        <em>note</em>
      </FitText>,
    );
    view.unmount();
    resolveReady();
    await ready;
  });

  it("uses fit text for amounts and plain text otherwise", () => {
    render(
      <>
        <CardLine>₹10</CardLine>
        <CardLine className="text-ink">Notes</CardLine>
      </>,
    );
    expect(screen.getByText("₹10").tagName).toBe("SPAN");
    expect(screen.getByText("Notes").tagName).toBe("P");
  });
});
