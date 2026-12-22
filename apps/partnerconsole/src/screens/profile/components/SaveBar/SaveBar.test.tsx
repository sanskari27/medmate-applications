import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import { Header } from "@/components/organisms/Header/Header";
import { PageChromeProvider } from "@/components/organisms/PageChrome/PageChromeContext";
import { createAppStore } from "@/store";
import { SaveBar } from "./SaveBar";

afterEach(cleanup);

describe("SaveBar", () => {
  it("saves and discards only while the form is dirty", () => {
    const onSave = vi.fn();
    const onDiscard = vi.fn();
    const view = render(<SaveBar dirty onSave={onSave} onDiscard={onDiscard} />);
    expect(screen.getByText("Unsaved changes")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: /Save changes/ }));
    fireEvent.click(screen.getByRole("button", { name: "Discard" }));
    expect(onSave).toHaveBeenCalledOnce();
    expect(onDiscard).toHaveBeenCalledOnce();
    view.rerender(<SaveBar dirty={false} onSave={onSave} onDiscard={onDiscard} />);
    expect(screen.queryByText("Unsaved changes")).toBeNull();
  });

  it("places save and discard in the page header", async () => {
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter>
          <PageChromeProvider>
            <Header
              title="Profile"
              sub=""
              rail={false}
              onMenu={() => undefined}
              onToggleRail={() => undefined}
            />
            <SaveBar dirty onSave={() => undefined} onDiscard={() => undefined} />
          </PageChromeProvider>
        </MemoryRouter>
      </Provider>,
    );
    const save = await screen.findByRole("button", { name: /Save changes/ });
    const discard = screen.getByRole("button", { name: "Discard" });
    expect(save.closest("[data-slot=app-header]")).toBeTruthy();
    expect(discard.closest("[data-slot=app-header]")).toBeTruthy();
  });

  it("keeps Save off while PAN is missing", () => {
    const onSave = vi.fn();
    render(
      <SaveBar
        dirty
        problem="Enter a 10-character PAN, such as ABCDE1234F."
        onSave={onSave}
        onDiscard={() => undefined}
      />,
    );
    expect(screen.queryByRole("alert")).toBeNull();
    expect(
      (screen.getByRole("button", { name: /Save changes/ }) as HTMLButtonElement).disabled,
    ).toBe(true);
    fireEvent.click(screen.getByRole("button", { name: /Save changes/ }));
    expect(onSave).not.toHaveBeenCalled();
  });
});
