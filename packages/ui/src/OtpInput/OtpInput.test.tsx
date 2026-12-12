import { fireEvent, render, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import { OtpInput } from "./OtpInput";

describe("OtpInput", () => {
  it("exposes one box per digit", () => {
    render(<OtpInput length={4} value="" onChange={() => undefined} label="Code" />);
    expect(screen.getAllByRole("textbox")).toHaveLength(4);
  });

  it("writes, pastes, and steps back over an empty box", () => {
    const onChange = vi.fn();
    const view = render(
      <OtpInput
        id="code"
        length={4}
        value=""
        onChange={onChange}
        label="Code"
        masked
        invalid
        autoFocus
      />,
    );
    const first = screen.getAllByRole("textbox")[0];
    if (!first) throw new Error("missing box");
    expect(first.id).toBe("code");
    expect(first.className).toContain("text-security");
    expect(first.className).toContain("border-rose");
    fireEvent.change(first, { target: { value: "1" } });
    expect(onChange).toHaveBeenCalledWith("1");

    view.rerender(
      <OtpInput length={4} value="1" onChange={onChange} label="Code" masked invalid autoFocus />,
    );
    const boxes = screen.getAllByRole("textbox");
    const second = boxes[1];
    const current = boxes[0];
    if (!second || !current) throw new Error("missing box");
    fireEvent.keyDown(second, { key: "Backspace" });
    expect(onChange).toHaveBeenCalledWith("");
    fireEvent.keyDown(current, { key: "Backspace" });
    fireEvent.keyDown(current, { key: "ArrowLeft" });
    fireEvent.paste(second, { clipboardData: { getData: () => "9876" } });
    expect(onChange).toHaveBeenCalledWith("9876");
  });
});
