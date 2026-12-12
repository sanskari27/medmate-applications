import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { SetupShell } from "./SetupShell";

describe("SetupShell", () => {
  it("shows the sign-out control", () => {
    render(
      <SetupShell onSignOut={() => undefined}>
        <p>Welcome</p>
      </SetupShell>,
    );
    expect(screen.getByRole("button", { name: "Log out" })).toBeTruthy();
  });
});
