import { render } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import * as icons from "./Icon";

describe("Icon", () => {
  it.each(Object.entries(icons))("%s draws", (_, Icon) => {
    expect(render(<Icon />).container.querySelector("svg")).toBeTruthy();
  });
});
