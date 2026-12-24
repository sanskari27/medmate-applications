import { cleanup, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it } from "vitest";
import { StatusPill } from "./StatusPill";

afterEach(cleanup);

describe("StatusPill", () => {
  it.each(["warn", "bad", "good", "info", "quiet"] as const)(
    "says the state in words, not only with the colour %s",
    (tone) => {
      render(<StatusPill tone={tone} label="Waiting" />);
      expect(screen.getByText("Waiting").dataset.tone).toBe(tone);
    },
  );
});
