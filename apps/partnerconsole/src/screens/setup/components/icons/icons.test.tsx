import { render } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import {
  IconBox,
  IconBulb,
  IconInventory,
  IconKiosk,
  IconRupee,
  IconSparkle,
  IconUpload,
} from "./icons";

describe("setup icons", () => {
  it("draws each icon at the default size and a custom size", () => {
    const view = render(
      <div>
        <IconBox />
        <IconUpload />
        <IconRupee />
        <IconKiosk />
        <IconInventory />
        <IconSparkle />
        <IconBulb />
      </div>,
    );
    expect(view.container.querySelectorAll("svg").length).toBe(7);
    view.rerender(
      <div>
        <IconBox size={12} />
        <IconUpload size={12} />
        <IconRupee size={12} />
        <IconKiosk size={12} />
        <IconInventory size={12} />
        <IconSparkle size={12} />
        <IconBulb size={12} />
      </div>,
    );
    expect(view.container.querySelector("svg")?.getAttribute("width")).toBe("12");
  });
});
