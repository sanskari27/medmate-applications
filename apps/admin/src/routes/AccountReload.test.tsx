import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { AccountReload } from "./AccountReload";

const reloadAccount = vi.fn(async () => {});
const signOut = vi.fn();
vi.mock("@/store/slices/auth", () => ({
  useAuthActions: () => ({ reloadAccount, signOut }),
}));

afterEach(cleanup);

describe("AccountReload", () => {
  it("ignores an answer that arrives after the page is gone", async () => {
    render(<AccountReload />).unmount();
    await Promise.resolve();
    expect(screen.queryByRole("alert")).toBeNull();
    reloadAccount.mockClear();
  });

  it("announces the load, then offers another try or log out", async () => {
    render(<AccountReload />);
    expect(screen.getByRole("status").textContent).toContain("Loading your account");
    expect((await screen.findByRole("alert")).textContent).toContain(
      "Your account could not be loaded.",
    );
    fireEvent.click(screen.getByRole("button", { name: "Try again" }));
    expect(await screen.findByRole("alert")).toBeTruthy();
    expect(reloadAccount).toHaveBeenCalledTimes(2);
    fireEvent.click(screen.getByRole("button", { name: "Log out" }));
    expect(signOut).toHaveBeenCalledOnce();
  });
});
