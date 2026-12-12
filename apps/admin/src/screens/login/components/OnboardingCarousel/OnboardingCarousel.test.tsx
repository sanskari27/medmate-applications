import { act, cleanup, fireEvent, render, screen } from "@testing-library/react";
import { Provider } from "react-redux";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import { OnboardingCarousel } from "./OnboardingCarousel";

afterEach(() => {
  cleanup();
  vi.useRealTimers();
});

describe("OnboardingCarousel", () => {
  it("renders the start button", () => {
    render(<OnboardingCarousel />);
    expect(screen.getByRole("button", { name: /Get started/ })).toBeTruthy();
  });

  it("advances slides, opens login, and returns", async () => {
    vi.useFakeTimers();
    render(
      <Provider store={createAppStore()}>
        <OnboardingCarousel />
      </Provider>,
    );
    fireEvent.click(screen.getByRole("button", { name: "Slide 2" }));
    await act(async () => {
      await vi.advanceTimersByTimeAsync(4000);
    });
    fireEvent.click(screen.getByRole("button", { name: /Get started/ }));
    expect(screen.getByRole("heading", { name: "Sign in" })).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: /Back/ }));
    expect(screen.getByRole("button", { name: /Get started/ })).toBeTruthy();
  });
});
