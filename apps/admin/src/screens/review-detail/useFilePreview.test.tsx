import { act, renderHook, waitFor } from "@testing-library/react";
import { Provider } from "react-redux";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { ApplicationDocument } from "@/libs/types/reviews";
import { createAppStore } from "@/store";
import { useFilePreview } from "./useFilePreview";

function doc(url: string): ApplicationDocument {
  return { slot: "licence", contentType: "application/pdf", url };
}

function renderPreview(document: ApplicationDocument | null) {
  const store = createAppStore();
  const wrapper = ({ children }: { children: React.ReactNode }) => (
    <Provider store={store}>{children}</Provider>
  );
  return renderHook(() => useFilePreview(document), { wrapper });
}

afterEach(() => {
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
});

describe("review useFilePreview", () => {
  it("stays empty without a document and uses a remote url directly", () => {
    expect(renderPreview(null).result.current).toEqual({ src: null, error: null, loading: false });
    expect(renderPreview(doc("https://cdn.example/licence.pdf")).result.current.src).toBe(
      "https://cdn.example/licence.pdf",
    );
  });

  it("turns a stored file into an object url and reports a failed read", async () => {
    vi.spyOn(URL, "createObjectURL").mockReturnValue("blob:review");
    vi.spyOn(URL, "revokeObjectURL").mockImplementation(() => undefined);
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
    const pending = renderPreview(doc("/files/licence.pdf"));
    await waitFor(() => expect(pending.result.current.loading).toBe(true));
    pending.unmount();
    await act(async () => {
      release(new Response(new Blob(["pdf"])));
    });

    vi.stubGlobal(
      "fetch",
      vi.fn(async () => new Response(new Blob(["pdf"]), { status: 200 })),
    );
    const loaded = renderPreview(doc("/files/licence.pdf"));
    await waitFor(() => expect(loaded.result.current.src).toBe("blob:review"));

    vi.stubGlobal(
      "fetch",
      vi.fn(async () => new Response("nope", { status: 500 })),
    );
    const failed = renderPreview(doc("/files/missing.pdf"));
    await waitFor(() => expect(failed.result.current.error).toBe("Could not open this file"));

    const store = createAppStore();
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
    const wrapper = ({ children }: { children: React.ReactNode }) => (
      <Provider store={store}>{children}</Provider>
    );
    const cancelled = renderHook(() => useFilePreview(doc("/files/late.pdf")), { wrapper });
    cancelled.unmount();
    await act(async () => {
      fail("too late");
    });
    vi.spyOn(store, "dispatch").mockImplementation(
      () => ({ unwrap: () => Promise.reject({ detail: "closed" }) }) as never,
    );
    const objectError = renderHook(() => useFilePreview(doc("/files/object.pdf")), { wrapper });
    await waitFor(() => expect(objectError.result.current.error).toBe("Could not open this file"));
    vi.spyOn(store, "dispatch").mockImplementation(
      () => ({ unwrap: () => Promise.reject("closed") }) as never,
    );
    const named = renderHook(() => useFilePreview(doc("/files/named.pdf")), { wrapper });
    await waitFor(() => expect(named.result.current.error).toBe("closed"));
  });
});
