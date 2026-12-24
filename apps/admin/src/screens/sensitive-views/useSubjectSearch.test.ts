import { act, cleanup, renderHook } from "@testing-library/react";
import { afterEach, expect, it, vi } from "vitest";
import { json, serve } from "../../../test-page";
import { useSubjectSearch } from "./useSubjectSearch";

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

// The address changes a moment after the answer. A search in between keeps its own result.
it("keeps the failure of a search when the address of the search before arrives late", async () => {
  const asha = "7c9e6679-7425-40de-944b-e07fc1f90ae7";
  serve((_url, _request, body) =>
    (body as { phone: string }).phone === "9800011122"
      ? json({ accountIds: [asha] })
      : json({ detail: "Try later." }, 503),
  );
  const { result, rerender } = renderHook(({ subject }) => useSubjectSearch(subject, () => {}), {
    initialProps: { subject: "" },
  });
  await act(() => result.current.search("9800011122"));
  await act(() => result.current.search("9800011133"));
  rerender({ subject: asha });
  expect(result.current.failed).toMatchObject({ text: "9800011133", error: "Try later." });
  expect(result.current.value).toBe("9800011122");
  // The menu entry of the page empties the address.
  rerender({ subject: "" });
  expect(result.current.failed).toBeNull();
});
