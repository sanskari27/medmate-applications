import { render } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { IconBell, IconDashboard, IconEdit } from "./Icon";

describe("IconDashboard", () => {
  it("draws an icon", () => {
    const view = render(<IconDashboard />);
    expect(view.container.querySelector("svg")).toBeTruthy();
    const edit = render(<IconEdit size={16} />);
    expect(edit.container.querySelector("svg")).toBeTruthy();
    const bell = render(<IconBell />);
    expect(bell.container.querySelector("svg")).toBeTruthy();
  });
});
