import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { BrandLogo } from "./BrandLogo";

describe("BrandLogo", () => {
  it("renders the wordmark and the compact mark", () => {
    const view = render(<BrandLogo className="extra" />);
    expect(screen.getByRole("img", { name: "MedMate Partner Console" }).className).toContain(
      "extra",
    );
    view.rerender(<BrandLogo compact className="rail" />);
    expect(screen.getByRole("img", { name: "MedMate Partner Console" }).className).toContain(
      "rail",
    );
    view.rerender(<BrandLogo onLight className="light" />);
    expect(screen.getByRole("img", { name: "MedMate Partner Console" }).className).toContain(
      "light",
    );
  });
});
