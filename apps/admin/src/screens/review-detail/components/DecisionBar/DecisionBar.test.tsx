import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { DecisionBar } from "./DecisionBar";

afterEach(() => {
  cleanup();
});

describe("DecisionBar", () => {
  it("renders the decision actions", () => {
    render(
      <DecisionBar
        note={null}
        live={false}
        busy={false}
        error={null}
        onApprove={() => {}}
        onReject={() => {}}
      />,
    );
    expect(screen.getByRole("button", { name: "Approve" })).toBeTruthy();
  });

  it("rejects a long comment and ignores dismiss while busy", () => {
    const onApprove = vi.fn();
    const onReject = vi.fn();
    const view = render(
      <DecisionBar
        note={null}
        live={false}
        busy={false}
        error={null}
        onApprove={onApprove}
        onReject={onReject}
      />,
    );
    fireEvent.click(screen.getAllByRole("button", { name: "Reject" })[0]!);
    fireEvent.change(screen.getByLabelText("Rejection comment"), {
      target: { value: "x".repeat(2001) },
    });
    fireEvent.click(screen.getByRole("button", { name: "Reject application" }));
    expect(screen.getByText("Comment is too long.")).toBeTruthy();

    fireEvent.change(screen.getByLabelText("Rejection comment"), { target: { value: "closed" } });
    fireEvent.click(screen.getByRole("button", { name: "Reject application" }));
    view.rerender(
      <DecisionBar
        note={null}
        live={false}
        busy
        error="Still saving"
        onApprove={onApprove}
        onReject={onReject}
      />,
    );
    const cancel = screen.getByRole("button", { name: "Cancel" }) as HTMLButtonElement;
    cancel.disabled = false;
    fireEvent.click(cancel);
    expect(onReject).not.toHaveBeenCalled();

    view.rerender(
      <DecisionBar
        note={null}
        live={false}
        busy={false}
        error={null}
        onApprove={onApprove}
        onReject={onReject}
      />,
    );
    fireEvent.click(screen.getByRole("button", { name: "Approve" }));
    fireEvent.click(screen.getAllByRole("button", { name: "Approve" })[1]!);
    expect(onApprove).toHaveBeenCalled();
  });
});
