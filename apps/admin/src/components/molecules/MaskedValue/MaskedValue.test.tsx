import { act, cleanup, fireEvent, render, screen } from "@testing-library/react";
import { Provider } from "react-redux";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import { signInAs } from "../../../../test-rights";
import { MaskedValue } from "./MaskedValue";

beforeEach(() => void vi.useFakeTimers());
afterEach(() => {
  cleanup();
  vi.useRealTimers();
});

function show(role: string, masked: string | null, reveal = vi.fn(async () => "50100234567890")) {
  signInAs(role);
  const store = createAppStore();
  const value = (now: string | null) => (
    <Provider store={store}>
      <MaskedValue name="account number" masked={now} right="rider-bank:read" reveal={reveal} />
    </Provider>
  );
  const view = render(value(masked));
  return {
    reveal,
    text: () => view.container.textContent,
    reload: (now: string) => view.rerender(value(now)),
  };
}
const press = (name: string) =>
  act(async () => fireEvent.click(screen.getByRole("button", { name })));

const ask = async (reason = "Bank asked for it") => {
  await press("Show account number");
  await act(async () => void vi.advanceTimersByTime(0));
  if (reason) fireEvent.change(screen.getByLabelText("Reason"), { target: { value: reason } });
  await press("Show number");
};

describe("MaskedValue", () => {
  // 02 AC-6
  it("shows the last 4 digits, and fetches the rest only with a reason", async () => {
    const { reveal } = show("finance", "•••• 7890");
    expect(screen.getByText("Ends in 7890")).toBeTruthy();
    await ask("");
    expect(screen.getByText("Write the reason first.")).toBeTruthy();
    expect(reveal).not.toHaveBeenCalled();
    fireEvent.change(screen.getByLabelText("Reason"), { target: { value: "Bank asked" } });
    await press("Show number");
    expect(screen.queryByRole("dialog")).toBeNull();
    expect(screen.getByText("50100234567890")).toBeTruthy();
    await press("Hide account number");
    expect(screen.queryByText("50100234567890")).toBeNull();
    expect(reveal.mock.calls).toEqual([["Bank asked"]]);
  });

  it("hides the value again after 60 seconds", async () => {
    show("finance", "•••• 7890");
    await ask();
    act(() => void vi.advanceTimersByTime(59_000));
    expect(screen.getByText("50100234567890")).toBeTruthy();
    act(() => void vi.advanceTimersByTime(1_000));
    expect(screen.queryByText("50100234567890")).toBeNull();
  });

  // fix round 2, N-1
  it("drops the old number when the record loads again with another one", async () => {
    const { reload } = show("finance", "•••• 7890");
    await ask();
    reload("•••• 7890");
    expect(screen.getByText("50100234567890")).toBeTruthy();
    reload("•••• 1111");
    expect(screen.queryByText("50100234567890")).toBeNull();
    expect(screen.getByText("Ends in 1111")).toBeTruthy();
    expect(screen.getByRole("button", { name: "Show account number" })).toBeTruthy();
  });

  it("says why the value cannot be shown", async () => {
    show(
      "finance",
      "•••• 7890",
      vi.fn().mockRejectedValue({ detail: "The bank details are gone" }),
    );
    await ask();
    expect(screen.getByText("The bank details are gone")).toBeTruthy();
    await press("Go back");
    expect(screen.getByRole("button", { name: "Show account number" })).toBeTruthy();
  });

  it("has no button for a role without the right, and says that a short value is hidden", () => {
    show("sales", "••••");
    expect(screen.getByText("Hidden")).toBeTruthy();
    expect(screen.queryByRole("button")).toBeNull();
  });

  it("shows a dash when nothing is stored", () => {
    expect(show("finance", null).text()).toBe("—");
  });
});
