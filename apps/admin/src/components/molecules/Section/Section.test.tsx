import { cleanup, fireEvent, render, screen, within } from "@testing-library/react";
import { Provider } from "react-redux";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import { signInAs } from "../../../../test-rights";
import { FactList, FieldSections, Section } from "./Section";

afterEach(cleanup);

describe("Section", () => {
  it("is a region with its title, an action and facts", () => {
    render(
      <Section title="Customer" action={<button type="button">Edit</button>}>
        <FactList
          items={[
            ["Name", "Ria"],
            ["Phone", ""],
            ["Orders", 0],
            ["Email", null],
            ["Note", undefined],
          ]}
        />
      </Section>,
    );
    const region = within(screen.getByRole("region", { name: "Customer" }));
    expect(region.getByRole("button", { name: "Edit" })).toBeTruthy();
    expect(region.getAllByRole("definition").map((item) => item.textContent)).toEqual([
      "Ria",
      "—",
      "0",
      "—",
      "—",
    ]);
  });

  it("shows field sections with times and masked numbers", async () => {
    signInAs("finance");
    const reveal = vi.fn(async () => "ABCDE1234F");
    render(
      <Provider store={createAppStore()}>
        <Section title="Table" flush>
          rows
        </Section>
        <FieldSections
          sections={[
            {
              title: "Licences",
              rows: [
                { label: "City", value: "Bengaluru" },
                { label: "Created", value: "1 Jan", dateTime: "2026-01-01" },
                {
                  label: "PAN",
                  value: "•••• 234F",
                  masked: { field: "pan", right: "pharmacy-tax:read" },
                },
              ],
            },
          ]}
          reveal={reveal}
        />
      </Provider>,
    );
    expect(screen.getByText("Bengaluru")).toBeTruthy();
    expect(screen.getByText("1 Jan").tagName).toBe("TIME");
    expect(screen.queryByText("ABCDE1234F")).toBeNull();
    fireEvent.click(screen.getByRole("button", { name: "Show PAN" }));
    fireEvent.change(await screen.findByLabelText("Reason"), { target: { value: "Invoice" } });
    fireEvent.click(screen.getByRole("button", { name: "Show number" }));
    expect(await screen.findByText("ABCDE1234F")).toBeTruthy();
    expect(reveal).toHaveBeenCalledWith("pan", "Invoice");
  });
});
