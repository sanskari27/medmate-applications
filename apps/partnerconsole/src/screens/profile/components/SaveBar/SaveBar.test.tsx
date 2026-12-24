import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { SaveBar } from "./SaveBar";

afterEach(cleanup);

describe("SaveBar", () => {
  it("saves and discards", () => {
    const onSave = vi.fn();
    const onDiscard = vi.fn();
    render(
      <SaveBar problem={null} onProblem={() => undefined} onSave={onSave} onDiscard={onDiscard} />,
    );
    fireEvent.click(screen.getByRole("button", { name: "Save changes" }));
    fireEvent.click(screen.getByRole("button", { name: "Discard" }));
    expect(onSave).toHaveBeenCalledOnce();
    expect(onDiscard).toHaveBeenCalledOnce();
  });

  it("names the problem and keeps Save off", () => {
    const onSave = vi.fn();
    const onProblem = vi.fn();
    render(
      <SaveBar
        problem="Enter a PAN."
        onProblem={onProblem}
        onSave={onSave}
        onDiscard={() => undefined}
      />,
    );
    fireEvent.click(screen.getByRole("button", { name: "Save changes" }));
    expect(onSave).not.toHaveBeenCalled();
    fireEvent.click(screen.getByRole("button", { name: "Enter a PAN." }));
    expect(onProblem).toHaveBeenCalledOnce();
  });
});
