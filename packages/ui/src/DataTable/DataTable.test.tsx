import { fireEvent, render, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import { DataTable } from "./DataTable";

const rows = [
  { id: "1", name: "Paracetamol" },
  { id: "2", name: "Amoxicillin" },
];

describe("DataTable", () => {
  it("renders an empty state", () => {
    render(
      <DataTable
        columns={[{ key: "name", header: "Product", render: (row) => row.name }]}
        rows={[]}
        rowKey={(row) => row.id}
        empty="No products match this filter."
      />,
    );
    expect(screen.getByText("No products match this filter.")).toBeTruthy();
  });

  it("renders a custom cell", () => {
    render(
      <DataTable
        columns={[
          {
            key: "name",
            header: "Product",
            render: (row) => <strong>{row.name}</strong>,
          },
        ]}
        rows={rows}
        rowKey={(row) => row.id}
      />,
    );
    expect(screen.getByText("Paracetamol").tagName).toBe("STRONG");
  });

  it("activates a row on click", () => {
    const onRowActivate = vi.fn();
    render(
      <DataTable
        columns={[{ key: "name", header: "Product", render: (row) => row.name }]}
        rows={rows}
        rowKey={(row) => row.id}
        onRowActivate={onRowActivate}
      />,
    );
    fireEvent.click(screen.getByText("Paracetamol"));
    expect(onRowActivate).toHaveBeenCalledWith(rows[0]);
  });

  it("does not activate when clicking a nested button", () => {
    const onRowActivate = vi.fn();
    const onEdit = vi.fn();
    render(
      <DataTable
        columns={[
          { key: "name", header: "Product", render: (row) => row.name },
          {
            key: "edit",
            header: "Actions",
            render: () => (
              <button type="button" onClick={onEdit}>
                Edit
              </button>
            ),
          },
        ]}
        rows={rows}
        rowKey={(row) => row.id}
        onRowActivate={onRowActivate}
      />,
    );
    fireEvent.click(screen.getAllByRole("button", { name: "Edit" })[0]);
    expect(onEdit).toHaveBeenCalledTimes(1);
    expect(onRowActivate).not.toHaveBeenCalled();
  });

  it("activates a row from Enter and Space", () => {
    const onRowActivate = vi.fn();
    render(
      <DataTable
        columns={[
          {
            key: "name",
            header: "Product",
            align: "right",
            cellClassName: (row) => (row.id === "1" ? "font-bold" : ""),
            render: (row) => row.name,
          },
        ]}
        rows={rows}
        rowKey={(row) => row.id}
        onRowActivate={onRowActivate}
        rowInteractive={(row) => row.id === "1"}
        footer={
          <tr>
            <td>Total</td>
          </tr>
        }
      />,
    );
    const active = screen.getByText("Paracetamol").closest("tr");
    const idle = screen.getByText("Amoxicillin").closest("tr");
    expect(active).toBeTruthy();
    fireEvent.keyDown(active as HTMLElement, { key: "Enter" });
    fireEvent.keyDown(active as HTMLElement, { key: " " });
    fireEvent.keyDown(active as HTMLElement, { key: "Tab" });
    fireEvent.click(idle as HTMLElement);
    expect(onRowActivate).toHaveBeenCalledTimes(2);
    expect(onRowActivate).toHaveBeenCalledWith(rows[0]);
    expect(screen.getByText("Total")).toBeTruthy();
  });

  // The browser opens a link on Enter only when no handler stops the key.
  it("leaves the keys of a link in a row to the browser", () => {
    const onRowActivate = vi.fn();
    render(
      <DataTable
        columns={[
          { key: "name", header: "Product", render: (row) => <a href="#open">{row.name}</a> },
        ]}
        rows={rows}
        rowKey={(row) => row.id}
        empty="None"
        onRowActivate={onRowActivate}
      />,
    );
    expect(
      fireEvent.keyDown(screen.getByRole("link", { name: "Paracetamol" }), { key: "Enter" }),
    ).toBe(true);
    expect(onRowActivate).not.toHaveBeenCalled();
  });

  it("names the table, its columns, and its rows for a screen reader", () => {
    render(
      <DataTable
        caption="Medicines"
        rowClassName="even:bg-paper"
        rowTabStop={false}
        onRowActivate={vi.fn()}
        columns={[
          { key: "name", header: "Product", rowHeader: true, render: (row) => row.name },
          { key: "id", header: "Id", render: (row) => row.id },
        ]}
        rows={rows}
        rowKey={(row) => row.id}
      />,
    );
    expect(screen.getByRole("table", { name: "Medicines" })).toBeTruthy();
    expect(screen.getAllByRole("columnheader")[0].getAttribute("scope")).toBe("col");
    const header = screen.getByRole("rowheader", { name: "Paracetamol" });
    const row = header.closest("tr")!;
    expect(row.className).toContain("even:bg-paper");
    expect(row.hasAttribute("tabindex")).toBe(false);
  });
});
