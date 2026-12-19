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
});
