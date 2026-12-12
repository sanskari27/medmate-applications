import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { LoginPage } from "./LoginPage";

describe("LoginPage", () => {
  it("opens on the first onboarding slide", () => {
    render(<LoginPage />);
    expect(screen.getByRole("heading", { name: "Review pharmacy applications" })).toBeTruthy();
  });
});
