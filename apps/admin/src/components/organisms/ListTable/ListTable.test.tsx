import { act, cleanup, fireEvent, render, screen, within } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter, Route, Routes, useLocation } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import { SearchField } from "@/components/molecules/Filters";
import { RecordLink } from "@/components/molecules/RecordLink";
import { argKey, type AsyncState } from "@/libs/types/asyncState";
import { createAppStore } from "@/store";
import { ListTable } from "./ListTable";

afterEach(cleanup);

type Row = { id: string; name: string };
type Data = { rows: Row[]; total: number };

const state = (rows: Row[], total: number): AsyncState<Data> => ({
  data: { rows, total },
  status: "succeeded",
  error: null,
  key: argKey(undefined),
  loadedAt: Date.now(),
});
const asha = { id: "a", name: "Asha" };
const locked = { id: "b", name: "Locked" };

function Target() {
  const { pathname, state } = useLocation();
  return <p>{`${pathname} from ${(state as { from: string }).from}`}</p>;
}

function show(
  list: AsyncState<Data>,
  props: Partial<Parameters<typeof ListTable<Row, Data>>[0]> = {},
) {
  const onRefresh = vi.fn();
  render(
    <Provider store={createAppStore()}>
      <MemoryRouter initialEntries={["/riders?q=a"]}>
        <Routes>
          <Route
            path="/riders"
            element={
              <ListTable<Row, Data>
                noun={["rider", "riders"]}
                state={list}
                rows={(data) => data.rows}
                total={(data) => data.total}
                size={25}
                columns={[
                  {
                    key: "name",
                    header: "Name",
                    render: (row) => <RecordLink to={`/riders/${row.id}`}>{row.name}</RecordLink>,
                  },
                  { key: "id", header: "Id", cellClassName: "x", render: (row) => row.id },
                  { key: "z", header: "Z", cellClassName: () => "y", render: () => "z" },
                ]}
                rowKey={(row) => row.id}
                rowTo={(row) => (row === locked ? undefined : `/riders/${row.id}`)}
                empty={{ title: "No riders yet", body: "They sign up in the app." }}
                failed="Could not load riders"
                onRefresh={onRefresh}
                {...props}
              />
            }
          />
          <Route path="/riders/:id" element={<Target />} />
        </Routes>
      </MemoryRouter>
    </Provider>,
  );
  return onRefresh;
}

const view = { page: 2, changed: false, setPage: vi.fn(), clear: vi.fn() };

describe("ListTable", () => {
  it("shows the true total, the time of the data and a named table", () => {
    const onRefresh = show(state([asha, locked], 312), {
      view,
      tabs: <p>Tabs</p>,
      filters: <p>Filters</p>,
      bulk: <p>Bulk</p>,
    });
    expect(screen.getByText("312 riders")).toBeTruthy();
    expect(screen.getByText("26–50 of 312")).toBeTruthy();
    expect(screen.getByText(/^Updated \d\d:\d\d IST$/)).toBeTruthy();
    const table = within(screen.getByRole("table", { name: "riders" }));
    expect(table.getByRole("rowheader", { name: "Asha" })).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Refresh" }));
    expect(onRefresh).toHaveBeenCalled();
    fireEvent.click(table.getByRole("cell", { name: "b" }));
    expect(screen.getByText("Tabs")).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Clear filters" })).toBeNull();
  });

  it("opens a row with a click, and remembers the list", () => {
    show(state([asha], 1));
    expect(screen.getByText("1 rider")).toBeTruthy();
    fireEvent.click(screen.getByRole("cell", { name: "a" }));
    expect(screen.getByText("/riders/a from /riders?q=a")).toBeTruthy();
  });

  it("counts the rows when the server sends all of them", () => {
    show(state([asha, locked], 0), { total: undefined, rowTo: undefined });
    expect(screen.getByText("2 riders")).toBeTruthy();
  });

  it("says why it is empty and what to do", () => {
    show(state([], 0));
    expect(screen.getByRole("heading", { name: "No riders yet" })).toBeTruthy();
    cleanup();
    show(state([], 0), { view: { ...view, changed: true }, filters: <p>Filters</p> });
    expect(screen.getByRole("heading", { name: "No riders match these filters" })).toBeTruthy();
    screen.getAllByRole("button", { name: "Clear filters" }).forEach((b) => fireEvent.click(b));
    expect(view.clear).toHaveBeenCalledTimes(2);
    cleanup();
    show(state([], 26), { view });
    expect(screen.getByText("The list became shorter. It has 26 riders now.")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Go to page 1" }));
    expect(view.setPage).toHaveBeenCalledWith(1);
    cleanup();
    show(state([], 1));
    expect(screen.getByText("The list became shorter. It has 1 rider now.")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Go to page 1" }));
  });

  it("shows why the list did not load", () => {
    const onRefresh = show({ data: null, status: "failed", error: null });
    fireEvent.click(screen.getByRole("button", { name: "Try again" }));
    expect(onRefresh).toHaveBeenCalled();
    expect(screen.getByText("Could not load riders")).toBeTruthy();
  });

  it("does not search for text that was typed just before the filters were cleared", () => {
    vi.useFakeTimers();
    const onSearch = vi.fn();
    show(state([asha], 1), {
      view: { ...view, changed: true },
      filters: <SearchField label="Search riders" hint="Name" value="" onSearch={onSearch} />,
    });
    const field = () => screen.getByLabelText("Search riders") as HTMLInputElement;
    fireEvent.change(field(), { target: { value: "ria" } });
    fireEvent.click(screen.getByRole("button", { name: "Clear filters" }));
    expect(field().value).toBe("");
    act(() => void vi.advanceTimersByTime(1_000));
    expect(onSearch).not.toHaveBeenCalled();
    vi.useRealTimers();
  });
});
