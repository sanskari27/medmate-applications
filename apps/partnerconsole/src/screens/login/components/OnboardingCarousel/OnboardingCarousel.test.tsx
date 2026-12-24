import { act, cleanup, fireEvent, render, screen } from "@testing-library/react";
import { Provider } from "react-redux";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import { OnboardingCarousel } from "./OnboardingCarousel";

const titles = [
  "Billing, GST & inventory in one place",
  "Sell online & accept orders",
  "Reports, credit & CRM",
];

function renderCarousel(className?: string) {
  return render(
    <Provider store={createAppStore()}>
      <OnboardingCarousel className={className} />
    </Provider>,
  );
}

afterEach(() => {
  cleanup();
  vi.useRealTimers();
});

describe("OnboardingCarousel", () => {
  it("advances slides, opens the number step, and returns", () => {
    vi.useFakeTimers();
    const view = renderCarousel("extra");
    expect(view.container.querySelector("[data-slot=onboarding-carousel]")?.className).toContain(
      "extra",
    );
    expect(screen.getByRole("heading", { name: titles[0] })).toBeTruthy();
    act(() => {
      vi.advanceTimersByTime(4000);
    });
    expect(screen.getByRole("heading", { name: titles[1] })).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Slide 3" }));
    expect(screen.getByRole("heading", { name: titles[2] })).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Slide 1" }));
    expect(screen.getByRole("heading", { name: titles[0] })).toBeTruthy();
    act(() => {
      vi.advanceTimersByTime(8000);
    });
    expect(screen.getByRole("heading", { name: titles[2] })).toBeTruthy();

    expect(screen.queryByRole("button", { name: /Log in/ })).toBeNull();
    fireEvent.click(screen.getByRole("button", { name: /Get started/ }));
    expect(screen.getByRole("heading", { name: "Log in or register" })).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: /Back/ }));
    fireEvent.click(screen.getByRole("button", { name: "Slide 1" }));
    expect(screen.getByRole("heading", { name: titles[0] })).toBeTruthy();
    view.unmount();
  });
});
