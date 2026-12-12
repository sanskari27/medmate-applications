import { render } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { IconChart, IconHospital, IconReports, IconSettings, IconStore } from "./Icon";

describe("Icon", () => {
  it("renders an icon", () => {
    const view = render(<IconStore />);
    expect(view.container.querySelector("svg")).toBeTruthy();
    for (const Icon of [IconChart, IconHospital, IconReports, IconSettings]) {
      const next = render(<Icon />);
      expect(next.container.querySelector("svg")).toBeTruthy();
    }
  });
});
