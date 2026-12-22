import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { Session } from "@/libs/types";
import { writeSession } from "@/services/storage";
import { createAppStore } from "@/store";
import { PageChromeProvider, usePageExport } from "../PageChrome/PageChromeContext";
import { ExportCsvButton } from "./ExportCsvButton";
import { Header } from "./Header";

const session: Session = {
  accessToken: "access",
  refreshToken: "refresh",
  expiresIn: 900,
  account: {
    id: "account-id",
    accountType: "pharmacy",
    phone: "+919876543210",
    displayName: "Ada",
    pharmacyId: "pharmacy-1",
    pharmacyRole: "owner",
    verificationStatus: "approved",
    rejection: null,
    subtypes: [],
    permissions: [],
    pinSetupRequired: false,
  },
};

function RegisterExport({
  run,
  disabled,
}: {
  run: () => void | Promise<void>;
  disabled?: boolean;
}) {
  usePageExport({ run, disabled });
  return null;
}

function renderHeader(role: Session["account"]["pharmacyRole"] = "owner") {
  writeSession({ ...session, account: { ...session.account, pharmacyRole: role } });
  return render(
    <Provider store={createAppStore()}>
      <MemoryRouter>
        <PageChromeProvider>
          <Header
            title="Sales"
            sub="Every sale"
            rail={false}
            onMenu={() => undefined}
            onToggleRail={() => undefined}
          />
        </PageChromeProvider>
      </MemoryRouter>
    </Provider>,
  );
}

afterEach(() => {
  cleanup();
});

describe("Header export", () => {
  it("hides Export CSV until a screen registers it, then places it left of New Sale", async () => {
    const run = vi.fn();
    const view = renderHeader();
    expect(screen.queryByRole("button", { name: "Export CSV" })).toBeNull();
    expect(screen.getByRole("button", { name: "New Sale" })).toBeTruthy();
    view.rerender(
      <Provider store={createAppStore()}>
        <MemoryRouter>
          <PageChromeProvider>
            <RegisterExport run={run} />
            <Header
              title="Sales"
              sub="Every sale"
              rail={false}
              onMenu={() => undefined}
              onToggleRail={() => undefined}
            />
          </PageChromeProvider>
        </MemoryRouter>
      </Provider>,
    );
    const exportButton = await screen.findByRole("button", { name: "Export CSV" });
    const saleButton = screen.getByRole("button", { name: "New Sale" });
    expect(
      exportButton.compareDocumentPosition(saleButton) & Node.DOCUMENT_POSITION_FOLLOWING,
    ).toBeTruthy();
    fireEvent.click(exportButton);
    expect(run).toHaveBeenCalledTimes(1);
  });

  it("keeps Export CSV on the right when New Sale is hidden", async () => {
    writeSession({
      ...session,
      account: { ...session.account, pharmacyRole: "staff", permissions: ["sales:read"] },
    });
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter>
          <PageChromeProvider>
            <RegisterExport run={() => undefined} />
            <Header
              title="Sales"
              sub="Every sale"
              rail={false}
              onMenu={() => undefined}
              onToggleRail={() => undefined}
            />
          </PageChromeProvider>
        </MemoryRouter>
      </Provider>,
    );
    expect(await screen.findByRole("button", { name: "Export CSV" })).toBeTruthy();
    expect(screen.queryByRole("button", { name: "New Sale" })).toBeNull();
  });

  it("disables export, shows a failure, and ignores a second click while busy", async () => {
    let release: (() => void) | undefined;
    const run = vi.fn(
      () =>
        new Promise<void>((resolve) => {
          release = resolve;
        }),
    );
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter>
          <PageChromeProvider>
            <RegisterExport run={run} />
            <Header
              title="Sales"
              sub="Every sale"
              rail={false}
              onMenu={() => undefined}
              onToggleRail={() => undefined}
            />
          </PageChromeProvider>
        </MemoryRouter>
      </Provider>,
    );
    const button = await screen.findByRole("button", { name: "Export CSV" });
    fireEvent.click(button);
    fireEvent.click(button);
    expect(run).toHaveBeenCalledTimes(1);
    expect(
      ((await screen.findByRole("button", { name: "Export CSV" })) as HTMLButtonElement).disabled,
    ).toBe(true);
    release?.();
    await screen.findByRole("button", { name: "Export CSV" });

    const failing = vi.fn(async () => {
      throw new Error("Nope");
    });
    cleanup();
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter>
          <PageChromeProvider>
            <RegisterExport run={failing} />
            <Header
              title="Sales"
              sub="Every sale"
              rail={false}
              onMenu={() => undefined}
              onToggleRail={() => undefined}
            />
          </PageChromeProvider>
        </MemoryRouter>
      </Provider>,
    );
    fireEvent.click(await screen.findByRole("button", { name: "Export CSV" }));
    expect(await screen.findByRole("alert")).toBeTruthy();
  });

  it("renders nothing for export outside the provider", () => {
    render(<ExportCsvButton />);
    expect(screen.queryByRole("button", { name: "Export CSV" })).toBeNull();
  });

  it("renders the header without a page-actions host", () => {
    writeSession(session);
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter>
          <Header
            title="Sales"
            sub="Every sale"
            rail={false}
            onMenu={() => undefined}
            onToggleRail={() => undefined}
          />
        </MemoryRouter>
      </Provider>,
    );
    expect(screen.getByRole("heading", { name: "Sales" })).toBeTruthy();
  });

  it("does not run export while the page marks it disabled", async () => {
    const run = vi.fn();
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter>
          <PageChromeProvider>
            <RegisterExport run={run} disabled />
            <Header
              title="Sales"
              sub="Every sale"
              rail={false}
              onMenu={() => undefined}
              onToggleRail={() => undefined}
            />
          </PageChromeProvider>
        </MemoryRouter>
      </Provider>,
    );
    const button = await screen.findByRole("button", { name: "Export CSV" });
    expect((button as HTMLButtonElement).disabled).toBe(true);
    fireEvent.click(button);
    expect(run).not.toHaveBeenCalled();
  });
});
