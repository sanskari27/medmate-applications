import { fireEvent, render, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import { ChatDialog } from "./ChatDialog";

describe("ChatDialog", () => {
  it("opens a chat only after a subject is typed", () => {
    const onClose = vi.fn();
    const onSubmit = vi.fn();
    render(<ChatDialog onClose={onClose} onSubmit={onSubmit} />);
    fireEvent.click(screen.getByRole("button", { name: "Open chat" }));
    expect(onSubmit).not.toHaveBeenCalled();
    fireEvent.change(screen.getByPlaceholderText("What do you need help with?"), {
      target: { value: "  GST  " },
    });
    fireEvent.click(screen.getByRole("button", { name: "Open chat" }));
    expect(onSubmit).toHaveBeenCalledWith("GST");
    fireEvent.click(screen.getByRole("button", { name: "Cancel" }));
    expect(onClose).toHaveBeenCalledOnce();
  });
});
