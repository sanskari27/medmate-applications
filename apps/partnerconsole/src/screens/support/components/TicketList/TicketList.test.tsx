import { fireEvent, render, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import type { SupportCase } from "@/libs/utils/supportUtils/model";
import { TicketList } from "./TicketList";

function ticket(status: SupportCase["status"]): SupportCase {
  return {
    id: status,
    ticketNumber: "TKT-1",
    pharmacyId: "pharmacy-1",
    pharmacyName: "Sri Sai",
    subject: status === "resolved" ? "Done" : "Open issue",
    category: "Billing",
    status,
    assigneeId: null,
    assigneeName: null,
    createdAt: "2026-11-12T10:00:00Z",
    resolvedAt: null,
  };
}

describe("TicketList", () => {
  it("raises a ticket and opens a waiting or resolved row", () => {
    const onRaise = vi.fn();
    const onOpen = vi.fn();
    const view = render(<TicketList items={[]} onRaise={onRaise} onOpen={onOpen} />);
    expect(screen.getByText("No tickets yet.")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Raise ticket" }));
    expect(onRaise).toHaveBeenCalledOnce();

    view.rerender(
      <TicketList
        items={[ticket("waiting"), ticket("resolved")]}
        onRaise={onRaise}
        onOpen={onOpen}
      />,
    );
    fireEvent.click(screen.getByRole("button", { name: /Open issue/ }));
    fireEvent.click(screen.getByRole("button", { name: /Done/ }));
    expect(onOpen).toHaveBeenCalledWith("waiting");
    expect(onOpen).toHaveBeenCalledWith("resolved");
  });
});
