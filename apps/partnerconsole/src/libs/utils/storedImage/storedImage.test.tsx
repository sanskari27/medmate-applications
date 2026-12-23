import { cleanup, render, screen, waitFor } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { useStoredImage } from "./storedImage";

function Probe({ source }: { source: string | null }) {
  const src = useStoredImage(source);
  return src ? <img alt="stored" src={src} /> : <span>none</span>;
}

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
});

describe("useStoredImage", () => {
  it("uses a remote address and loads a stored path with auth", async () => {
    vi.spyOn(URL, "createObjectURL").mockReturnValue("blob:stored");
    vi.spyOn(URL, "revokeObjectURL").mockImplementation(() => undefined);
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => new Response(new Blob(["img"], { type: "image/png" }), { status: 200 })),
    );
    const view = render(<Probe source="https://cdn.example/logo.png" />);
    expect(screen.getByRole("img", { name: "stored" }).getAttribute("src")).toBe(
      "https://cdn.example/logo.png",
    );

    view.rerender(<Probe source="/pharmacies/1/documents/logo" />);
    await waitFor(() => {
      expect(screen.getByRole("img", { name: "stored" }).getAttribute("src")).toBe("blob:stored");
    });

    view.rerender(<Probe source={null} />);
    expect(screen.getByText("none")).toBeTruthy();
  });

  it("hides the image when the stored path cannot be read", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => new Response(JSON.stringify({ detail: "Nope" }), { status: 404 })),
    );
    render(<Probe source="/pharmacies/1/documents/logo" />);
    await waitFor(() => {
      expect(screen.getByText("none")).toBeTruthy();
    });
  });

  it("ignores a stored image that arrives after the view is gone", async () => {
    let succeed: (value: Response) => void = () => undefined;
    let fail: (reason?: unknown) => void = () => undefined;
    vi.stubGlobal(
      "fetch",
      vi.fn(
        () =>
          new Promise<Response>((resolve, reject) => {
            succeed = resolve;
            fail = reject;
          }),
      ),
    );
    const first = render(<Probe source="/pharmacies/1/documents/logo" />);
    first.unmount();
    succeed(new Response(new Blob(["img"], { type: "image/png" }), { status: 200 }));
    const second = render(<Probe source="/pharmacies/1/documents/signature" />);
    second.unmount();
    fail(new Error("gone"));
  });
});
