import { fireEvent, render, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import { PageBar } from "./PageBar";

describe("PageBar", () => {
  it("jumps, rejects a bad page, and steps through the range", () => {
    const onPage = vi.fn();
    const view = render(<PageBar page={2} size={10} total={40} onPage={onPage} />);
    expect(screen.getByText("11–20 of 40")).toBeTruthy();

    const input = screen.getByLabelText("Page");
    fireEvent.change(input, { target: { value: "3a" } });
    fireEvent.submit(input.closest("form")!);
    expect(onPage).toHaveBeenCalledWith(3);

    fireEvent.change(input, { target: { value: "9" } });
    fireEvent.blur(input);
    expect((input as HTMLInputElement).value).toBe("2");
    fireEvent.change(input, { target: { value: "" } });
    fireEvent.blur(input);
    expect((input as HTMLInputElement).value).toBe("2");
    fireEvent.change(input, { target: { value: "2" } });
    fireEvent.blur(input);
    expect(onPage).toHaveBeenCalledTimes(1);

    fireEvent.click(screen.getByRole("button", { name: "Previous" }));
    fireEvent.click(screen.getByRole("button", { name: "Next" }));
    expect(onPage).toHaveBeenCalledWith(1);
    expect(onPage).toHaveBeenCalledWith(3);

    view.rerender(<PageBar page={1} size={0} total={0} onPage={onPage} />);
    expect(screen.getByText("0–0 of 0")).toBeTruthy();
    expect((screen.getByRole("button", { name: "Previous" }) as HTMLButtonElement).disabled).toBe(
      true,
    );
    expect((screen.getByRole("button", { name: "Next" }) as HTMLButtonElement).disabled).toBe(true);

    view.rerender(<PageBar page={9} size={10} total={40} onPage={onPage} />);
    expect(screen.getByText("31–40 of 40")).toBeTruthy();
  });
});
