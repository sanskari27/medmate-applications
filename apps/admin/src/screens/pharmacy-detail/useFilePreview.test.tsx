import { act, renderHook, waitFor } from "@testing-library/react";
import { Provider } from "react-redux";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { OwnerDocument } from "@/libs/types/pharmacy";
import { createAppStore } from "@/store";
import { useFilePreview } from "./useFilePreview";

function doc(url: string): OwnerDocument {
  return { slot: "gst", contentType: "application/pdf", url };
}

function renderPreview(document: OwnerDocument | null) {
  const store = createAppStore();
  const wrapper = ({ children }: { children: React.ReactNode }) => (
    <Provider store={store}>{children}</Provider>
  );
  return { store, ...renderHook(() => useFilePreview(document), { wrapper }) };
}

afterEach(() => {
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
});

describe("pharmacy useFilePreview", () => {
  it("stays empty without a document and uses a remote url directly", () => {
    expect(renderPreview(null).result.current).toEqual({ src: null, error: null, loading: false });
    const remote = renderPreview(doc("https://cdn.example/a.pdf"));
    expect(remote.result.current).toEqual({
      src: "https://cdn.example/a.pdf",
      error: null,
      loading: false,
    });
  });

  it("turns a stored file into an object url and reports a failed read", async () => {
    const create = vi.spyOn(URL, "createObjectURL").mockReturnValue("blob:preview");
    const revoke = vi.spyOn(URL, "revokeObjectURL").mockImplementation(() => undefined);
    let release: (response: Response) => void = () => {};
    vi.stubGlobal(
      "fetch",
      vi.fn(
        () =>
          new Promise<Response>((resolve) => {
            release = resolve;
          }),
      ),
    );
    const pending = renderPreview(doc("/files/a.pdf"));
    await waitFor(() => expect(pending.result.current.loading).toBe(true));
    await act(async () => {
      release(new Response(new Blob(["pdf"])));
    });
    await waitFor(() => expect(pending.result.current.src).toBe("blob:preview"));
    expect(pending.result.current.error).toBeNull();
    pending.unmount();
    expect(revoke).toHaveBeenCalled();
    expect(create).toHaveBeenCalled();

    vi.stubGlobal(
      "fetch",
      vi.fn(async () => new Response("nope", { status: 500 })),
    );
    const failed = renderPreview(doc("/files/missing.pdf"));
    await waitFor(() => expect(failed.result.current.error).toBe("Could not open this file"));
    expect(failed.result.current.loading).toBe(false);

    const store = createAppStore();
    vi.spyOn(store, "dispatch").mockImplementation(
      () => ({ unwrap: () => Promise.reject({ detail: "closed" }) }) as never,
    );
    const wrapper = ({ children }: { children: React.ReactNode }) => (
      <Provider store={store}>{children}</Provider>
    );
    const rejected = renderHook(() => useFilePreview(doc("/files/bad.pdf")), { wrapper });
    await waitFor(() => expect(rejected.result.current.error).toBe("Could not open this file"));
    rejected.unmount();

    let fail: (error: unknown) => void = () => {};
    vi.spyOn(store, "dispatch").mockImplementation(
      () =>
        ({
          unwrap: () =>
            new Promise((_resolve, reject) => {
              fail = reject;
            }),
        }) as never,
    );
    const cancelled = renderHook(() => useFilePreview(doc("/files/late.pdf")), { wrapper });
    cancelled.unmount();
    await act(async () => {
      fail("too late");
    });

    let releaseBlob: (blob: Blob) => void = () => {};
    vi.spyOn(store, "dispatch").mockImplementation(
      () =>
        ({
          unwrap: () =>
            new Promise((resolve) => {
              releaseBlob = resolve;
            }),
        }) as never,
    );
    const late = renderHook(() => useFilePreview(doc("/files/later.pdf")), { wrapper });
    late.unmount();
    await act(async () => {
      releaseBlob(new Blob(["pdf"]));
    });

    vi.spyOn(store, "dispatch").mockImplementation(
      () => ({ unwrap: () => Promise.reject("closed") }) as never,
    );
    const named = renderHook(() => useFilePreview(doc("/files/named.pdf")), { wrapper });
    await waitFor(() => expect(named.result.current.error).toBe("closed"));
  });
});
