import { act, renderHook } from "@testing-library/react";
import { afterEach, describe, expect, it } from "vitest";
import { useTableQuery } from "./useTableQuery";

afterEach(() => {
  sessionStorage.clear();
});

describe("useTableQuery", () => {
  it("starts from the saved term and stores edits", () => {
    sessionStorage.setItem("medmate.tableQuery:employees", "anjali");
    const { result } = renderHook(() => useTableQuery("employees"));
    expect(result.current[0]).toBe("anjali");
    act(() => {
      result.current[1]("cashier");
    });
    expect(result.current[0]).toBe("cashier");
    expect(sessionStorage.getItem("medmate.tableQuery:employees")).toBe("cashier");
    act(() => {
      result.current[1]("");
    });
    expect(sessionStorage.getItem("medmate.tableQuery:employees")).toBeNull();
  });
});
