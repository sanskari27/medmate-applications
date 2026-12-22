import { cleanup, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it } from "vitest";
import { Button } from "@medmate/ui";
import { Header } from "@/components/organisms/Header/Header";
import { PageChromeProvider } from "./PageChromeContext";
import { PageActions } from "./PageActions";
import { Provider } from "react-redux";
import { MemoryRouter } from "react-router-dom";
import { createAppStore } from "@/store";

afterEach(() => {
  cleanup();
});

describe("PageActions", () => {
  it("renders in place when the header host is missing", () => {
    render(
      <PageActions>
        <Button type="button">Add hospital</Button>
      </PageActions>,
    );
    expect(screen.getByRole("button", { name: "Add hospital" })).toBeTruthy();
  });

  it("moves the action into the header when the host is ready", async () => {
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter>
          <PageChromeProvider>
            <Header
              title="Hospitals"
              sub=""
              rail={false}
              onMenu={() => undefined}
              onToggleRail={() => undefined}
            />
            <PageActions>
              <Button type="button">Add hospital</Button>
            </PageActions>
          </PageChromeProvider>
        </MemoryRouter>
      </Provider>,
    );
    const action = await screen.findByRole("button", { name: "Add hospital" });
    expect(action.closest("[data-slot=app-header]")).toBeTruthy();
  });
});
