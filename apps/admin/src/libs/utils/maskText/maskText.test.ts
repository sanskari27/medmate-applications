import { expect, it } from "vitest";
import { maskText } from "./maskText";

it("keeps the last 4 characters, and hides a short value whole", () => {
  expect(maskText(" 50100234567890 ")).toBe("•••• 7890");
  expect(maskText("1234")).toBe("••••");
  expect(maskText("ra•••@okaxis")).toBe("ra•••@okaxis");
  expect(maskText(" ")).toBeNull();
  expect(maskText(null)).toBeNull();
});
