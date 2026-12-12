import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { LoadingState } from "./LoadingState";

describe("LoadingState", () => {
  it("exposes the loading sentence", () => {
    render(<LoadingState label="Loading patients" />);
    expect(screen.getByRole("status").textContent).toBe("Loading patients");
  });
});
