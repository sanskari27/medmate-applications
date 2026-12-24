import { act, renderHook, waitFor } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { useBlobPreview } from "./useBlobPreview";

const revoke = vi.fn();

beforeEach(() => {
  vi.stubGlobal("URL", { ...URL, createObjectURL: () => "blob:file", revokeObjectURL: revoke });
  revoke.mockClear();
});
afterEach(() => vi.unstubAllGlobals());

function png() {
  return Promise.resolve(new Blob(["x"], { type: "image/png" }));
}

describe("useBlobPreview", () => {
  it("opens a file, and frees it when another one is chosen or none", async () => {
    const view = renderHook(({ id }) => useBlobPreview(id, png), {
      initialProps: { id: "a" as string | null },
    });
    expect(view.result.current.loading).toBe(true);
    await waitFor(() => expect(view.result.current.src).toBe("blob:file"));
    expect(view.result.current.contentType).toBe("image/png");
    view.rerender({ id: null });
    expect(revoke).toHaveBeenCalledWith("blob:file");
    expect(view.result.current).toEqual({
      src: null,
      contentType: "",
      error: null,
      loading: false,
    });
  });

  it("says why a file did not open", async () => {
    const view = renderHook(() => useBlobPreview("a", () => Promise.reject("File was removed")));
    await waitFor(() => expect(view.result.current.error).toBe("File was removed"));
    const plain = renderHook(() =>
      useBlobPreview("a", () => Promise.reject(new Error("x")), "Could not open the photo"),
    );
    await waitFor(() => expect(plain.result.current.error).toBe("Could not open the photo"));
  });

  it("drops an answer that comes after the page closed", async () => {
    let resolve!: (blob: Blob) => void;
    let reject!: (error: unknown) => void;
    const slow = renderHook(() => useBlobPreview("a", () => new Promise((yes) => (resolve = yes))));
    const bad = renderHook(() => useBlobPreview("b", () => new Promise((_, no) => (reject = no))));
    slow.unmount();
    bad.unmount();
    await act(async () => {
      resolve(new Blob(["x"]));
      reject("late");
    });
    expect(slow.result.current.src).toBeNull();
    expect(bad.result.current.error).toBeNull();
    expect(revoke).not.toHaveBeenCalled();
  });
});
