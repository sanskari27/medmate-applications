import { renderHook } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { describe, expect, it } from "vitest";
import { useRegisterQuery } from "./useRegisterQuery";

describe("useRegisterQuery", () => {
  it("reads the search query", () => {
    const { result } = renderHook(() => useRegisterQuery(), {
      wrapper: ({ children }) => (
        <MemoryRouter initialEntries={["/?q=ada"]}>{children}</MemoryRouter>
      ),
    });
    expect(result.current.q).toBe("ada");
    expect(result.current.page).toBe(1);
  });

  it("falls back when the page is not a positive integer", () => {
    const { result } = renderHook(() => useRegisterQuery(), {
      wrapper: ({ children }) => (
        <MemoryRouter initialEntries={["/?page=0"]}>{children}</MemoryRouter>
      ),
    });
    expect(result.current.page).toBe(1);
  });
});
