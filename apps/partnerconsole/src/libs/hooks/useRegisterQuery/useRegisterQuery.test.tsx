import { act, renderHook } from "@testing-library/react";
import type { ReactNode } from "react";
import { MemoryRouter, Route, Routes, useNavigate } from "react-router-dom";
import { afterEach, describe, expect, it } from "vitest";
import { useRegisterQuery } from "./useRegisterQuery";

afterEach(() => {
  sessionStorage.clear();
});

function wrapper(path: string) {
  return function Wrapper({ children }: { children: ReactNode }) {
    return <MemoryRouter initialEntries={[path]}>{children}</MemoryRouter>;
  };
}

describe("useRegisterQuery", () => {
  it("reads the search query", () => {
    const { result } = renderHook(() => useRegisterQuery(), {
      wrapper: wrapper("/?q=ada"),
    });
    expect(result.current.q).toBe("ada");
    expect(result.current.page).toBe(1);
  });

  it("falls back when the page is not a positive integer", () => {
    const { result } = renderHook(() => useRegisterQuery(), {
      wrapper: wrapper("/?page=0"),
    });
    expect(result.current.page).toBe(1);
  });

  it("restores a saved query when the screen opens with an empty url", () => {
    sessionStorage.setItem("medmate.tableSearch:/patients", "q=ada&sort=recent");
    const { result } = renderHook(() => useRegisterQuery(), {
      wrapper: wrapper("/patients"),
    });
    expect(result.current.q).toBe("ada");
    expect(result.current.get("sort")).toBe("recent");
  });

  it("keeps an explicit url instead of the saved query", () => {
    sessionStorage.setItem("medmate.tableSearch:/sales", "q=old");
    const { result } = renderHook(() => useRegisterQuery(), {
      wrapper: wrapper("/sales?q=9886012345"),
    });
    expect(result.current.q).toBe("9886012345");
  });

  it("writes the query and can clear it", () => {
    const { result } = renderHook(() => useRegisterQuery(), {
      wrapper: wrapper("/patients"),
    });
    act(() => {
      result.current.setQuery({ q: "ada", page: 2 });
    });
    expect(result.current.q).toBe("ada");
    expect(result.current.page).toBe(2);
    expect(sessionStorage.getItem("medmate.tableSearch:/patients")).toBe("q=ada&page=2");
    act(() => {
      result.current.setQuery({ q: "" });
    });
    expect(result.current.q).toBe("");
    expect(sessionStorage.getItem("medmate.tableSearch:/patients")).toBeNull();
  });

  it("keeps the page when asked and drops page 1", () => {
    const { result } = renderHook(() => useRegisterQuery(), {
      wrapper: wrapper("/distributors?q=cipla&page=3"),
    });
    act(() => {
      result.current.setQuery({ q: "sun" }, { keepPage: true });
    });
    expect(result.current.page).toBe(3);
    act(() => {
      result.current.setQuery({ page: 1 });
    });
    expect(result.current.page).toBe(1);
    act(() => {
      result.current.setQuery({ from: "2026-01-01", to: null });
    });
    expect(result.current.from).toBe("2026-01-01");
    expect(result.current.to).toBe("");
  });

  it("restores again after the path changes", () => {
    sessionStorage.setItem("medmate.tableSearch:/inventory", "q=dolo");
    const { result } = renderHook(
      () => {
        const register = useRegisterQuery();
        const navigate = useNavigate();
        return { register, navigate };
      },
      {
        wrapper: ({ children }) => (
          <MemoryRouter initialEntries={["/patients"]}>
            <Routes>
              <Route path="*" element={children} />
            </Routes>
          </MemoryRouter>
        ),
      },
    );
    expect(result.current.register.q).toBe("");
    act(() => {
      result.current.navigate("/inventory");
    });
    expect(result.current.register.q).toBe("dolo");
  });
});
