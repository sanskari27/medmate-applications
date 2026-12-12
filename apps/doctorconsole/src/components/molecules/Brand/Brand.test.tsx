import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { Brand } from "./index";

describe("Brand", () => {
  it("names the clinic console", () => {
    render(<Brand />);
    expect(screen.getByText("Clinic console")).toBeTruthy();
    expect(document.body.textContent).toContain("Namma");
    expect(document.body.textContent).toContain("MedMate");
  });
});
