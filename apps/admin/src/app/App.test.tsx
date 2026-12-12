import { render, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import { App } from "./App";

vi.mock("./providers", () => ({
  AppProviders: ({ children }: { children: React.ReactNode }) => <div>{children}</div>,
}));

vi.mock("@/routes", () => ({
  AppRouter: () => <div>router</div>,
}));

describe("App", () => {
  it("renders the router inside providers", () => {
    render(<App />);
    expect(screen.getByText("router")).toBeTruthy();
  });
});
