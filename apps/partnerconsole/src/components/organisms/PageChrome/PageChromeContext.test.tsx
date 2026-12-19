import { StrictMode } from "react";
import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { BrowserRouter, Link, Route, Routes } from "react-router-dom";
import { afterEach, describe, expect, it } from "vitest";
import { Button } from "@medmate/ui";
import {
  PageChromeProvider,
  usePageChrome,
  usePageChromeState,
  usePageExport,
} from "./PageChromeContext";
import { ExportCsvButton } from "@/components/organisms/Header/ExportCsvButton";

function Title() {
  const chrome = usePageChromeState();
  return <h1>{chrome?.title ?? "Online orders"}</h1>;
}

let detailRenders = 0;

function Detail() {
  detailRenders += 1;
  usePageChrome("Order 12", "Online order detail");
  return (
    <Button variant="ghost" asChild>
      <Link to="/online-orders">← Online orders</Link>
    </Button>
  );
}

function List() {
  return (
    <p>
      Waiting orders <Link to="/online-orders/12">Open order</Link>
    </p>
  );
}

function Blank() {
  usePageChrome();
  return <p>Blank chrome</p>;
}

afterEach(() => {
  cleanup();
});

describe("usePageChrome", () => {
  it("leaves an open order when the back link is used", async () => {
    detailRenders = 0;
    window.history.pushState({}, "", "/online-orders");
    render(
      <StrictMode>
        <BrowserRouter>
          <PageChromeProvider>
            <Title />
            <Routes>
              <Route path="/online-orders" element={<List />} />
              <Route path="/online-orders/:orderId" element={<Detail />} />
            </Routes>
          </PageChromeProvider>
        </BrowserRouter>
      </StrictMode>,
    );

    fireEvent.click(screen.getByRole("link", { name: "Open order" }));
    expect(await screen.findByRole("heading", { name: "Order 12" })).toBeTruthy();
    expect(detailRenders).toBeLessThan(10);
    fireEvent.click(screen.getByRole("link", { name: "← Online orders" }));
    expect(await screen.findByText(/Waiting orders/)).toBeTruthy();
    expect(screen.getByRole("heading", { name: "Online orders" })).toBeTruthy();
    expect(window.location.pathname).toBe("/online-orders");
  });

  it("clears the bar when the screen has no title", async () => {
    render(
      <PageChromeProvider>
        <Title />
        <Blank />
      </PageChromeProvider>,
    );
    expect(await screen.findByRole("heading", { name: "Online orders" })).toBeTruthy();
  });

  it("ignores chrome outside the provider", () => {
    render(<Blank />);
    expect(screen.getByText("Blank chrome")).toBeTruthy();
  });

  it("registers and clears a page export", async () => {
    function Ready() {
      usePageExport({ run: () => undefined });
      return <ExportCsvButton />;
    }
    const view = render(
      <PageChromeProvider>
        <Ready />
      </PageChromeProvider>,
    );
    expect(await screen.findByRole("button", { name: "Export CSV" })).toBeTruthy();
    view.rerender(
      <PageChromeProvider>
        <ExportCsvButton />
      </PageChromeProvider>,
    );
    expect(screen.queryByRole("button", { name: "Export CSV" })).toBeNull();
  });

  it("ignores export registration outside the provider", () => {
    function Loose() {
      usePageExport({ run: () => undefined });
      return <p>Loose export</p>;
    }
    render(<Loose />);
    expect(screen.getByText("Loose export")).toBeTruthy();
  });
});
