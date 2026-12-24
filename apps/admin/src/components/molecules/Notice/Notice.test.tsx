import { cleanup, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it } from "vitest";
import { Notice } from "./Notice";

afterEach(cleanup);

describe("Notice", () => {
  it("announces a failure, and leaves a result to the status region of the page", () => {
    render(
      <>
        <Notice tone="bad" action={<button type="button">Try again</button>}>
          Failed
        </Notice>
        <Notice tone="good">Saved</Notice>
        <Notice tone="warn">Paused</Notice>
      </>,
    );
    expect(screen.getByRole("alert").textContent).toBe("Failed");
    for (const text of ["Saved", "Paused"]) {
      expect(screen.getByText(text).parentElement!.hasAttribute("role")).toBe(false);
    }
  });
});
