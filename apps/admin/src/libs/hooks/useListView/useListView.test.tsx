import { act, renderHook } from "@testing-library/react";
import type { ReactNode } from "react";
import { MemoryRouter, useLocation } from "react-router-dom";
import { describe, expect, it } from "vitest";
import { useListView } from "./useListView";

function open(address: string) {
  return renderHook(
    () => ({ view: useListView({ q: "", sort: "newest" }), address: useLocation().search }),
    {
      wrapper: ({ children }: { children: ReactNode }) => (
        <MemoryRouter initialEntries={[address]}>{children}</MemoryRouter>
      ),
    },
  );
}

describe("useListView", () => {
  // 04 AC-5: the address opened by a colleague shows the same list.
  it("reads the filters and the page from the address", () => {
    const { result } = open("/orders?q=ria&page=3");
    expect(result.current.view).toMatchObject({
      filters: { q: "ria", sort: "newest" },
      page: 3,
      changed: true,
    });
  });

  it("writes only what differs from the default, and starts at page 1 again", () => {
    const { result } = open("/orders?page=3&tab=x");
    expect(result.current.view.changed).toBe(false);
    act(() => result.current.view.set({ q: "ria", sort: "oldest" }));
    expect(result.current.address).toBe("?tab=x&q=ria&sort=oldest");
    act(() => result.current.view.setPage(2));
    expect(result.current.address).toBe("?tab=x&q=ria&sort=oldest&page=2");
    act(() => result.current.view.setPage(1));
    act(() => result.current.view.set({ sort: "newest" }));
    expect(result.current.address).toBe("?tab=x&q=ria");
    act(() => result.current.view.clear());
    expect(result.current.address).toBe("?tab=x");
  });

  it.each(["abc", "0", "-2", "1.5"])("treats page %s as page 1", (page) => {
    expect(open(`/orders?page=${page}`).result.current.view.page).toBe(1);
  });

  it("keeps the main tab and the sort apart from the filters", () => {
    const { result } = renderHook(
      () => ({
        view: useListView({ q: "", status: "new", sort: "newest" }, ["status", "sort"]),
        address: useLocation().search,
      }),
      {
        wrapper: ({ children }: { children: ReactNode }) => (
          <MemoryRouter initialEntries={["/leads?status=all&sort=oldest&page=2"]}>
            {children}
          </MemoryRouter>
        ),
      },
    );
    expect(result.current.view.changed).toBe(false);
    act(() => result.current.view.set({ q: "ria" }));
    expect(result.current.view.changed).toBe(true);
    act(() => result.current.view.clear());
    expect(result.current.address).toBe("?status=all&sort=oldest");
  });
});
