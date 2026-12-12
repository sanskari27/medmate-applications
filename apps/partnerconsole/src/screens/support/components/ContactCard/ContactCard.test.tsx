import { fireEvent, render, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import { ContactCard } from "./ContactCard";

describe("ContactCard", () => {
  it("links when an href is set and clicks otherwise", () => {
    const onClick = vi.fn();
    const view = render(
      <ContactCard
        icon="@"
        title="Email"
        detail="help@medmate.in"
        action="Write"
        href="mailto:help@medmate.in"
      />,
    );
    expect(screen.getByRole("link", { name: "Write" }).getAttribute("href")).toBe(
      "mailto:help@medmate.in",
    );
    view.rerender(
      <ContactCard icon="@" title="Phone" detail="080" action="Call" onClick={onClick} />,
    );
    fireEvent.click(screen.getByRole("button", { name: "Call" }));
    expect(onClick).toHaveBeenCalledOnce();
  });
});
