import { fireEvent, render, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import { Back } from "./index";

describe("Back", () => {
  it("calls onClick", () => {
    const onClick = vi.fn();
    render(<Back onClick={onClick} />);
    fireEvent.click(screen.getByRole("button", { name: /Back/ }));
    expect(onClick).toHaveBeenCalledOnce();
  });
});
