import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { useState } from "react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { emptyDraft } from "@/screens/setup/model/draft";
import type { SetupDraft } from "@/libs/utils/setupUtils/types";
import { FeatureRow, FileField, LogoPicker, SelectField } from "./fields";

beforeEach(() => {
  URL.createObjectURL = vi.fn(() => "blob:logo");
  URL.revokeObjectURL = vi.fn();
});

afterEach(() => {
  cleanup();
});

describe("SelectField", () => {
  it("changes the selected option, including a disabled choice", () => {
    const onChange = vi.fn();
    render(
      <SelectField
        label="Kind"
        value=""
        options={[
          { value: "", label: "Select" },
          { value: "pharmacy", label: "Pharmacy" },
          { value: "hospital", label: "Hospital", disabled: true },
        ]}
        onChange={onChange}
      />,
    );
    fireEvent.change(screen.getByRole("combobox"), { target: { value: "pharmacy" } });
    expect(onChange).toHaveBeenCalledWith("pharmacy");
    expect((screen.getByRole("option", { name: "Hospital" }) as HTMLOptionElement).disabled).toBe(
      true,
    );
  });
});

describe("LogoPicker", () => {
  it("previews a chosen file, ignores an empty pick, and shows a stored logo", () => {
    const onFile = vi.fn();
    const click = vi.spyOn(HTMLInputElement.prototype, "click").mockImplementation(() => undefined);
    const file = new File(["a"], "logo.png", { type: "image/png" });
    const view = render(<LogoPicker stored={false} onFile={onFile} />);
    fireEvent.click(screen.getByRole("button", { name: "Upload logo" }));
    expect(click).toHaveBeenCalled();
    const input = view.container.querySelector('input[type="file"]') as HTMLInputElement;
    fireEvent.change(input, { target: { files: [] } });
    expect(onFile).not.toHaveBeenCalled();
    fireEvent.change(input, { target: { files: [file] } });
    expect(onFile).toHaveBeenCalledWith(file);
    view.rerender(<LogoPicker file={file} stored={false} onFile={onFile} />);
    expect(view.container.querySelector("img")?.getAttribute("src")).toBe("blob:logo");
    expect(screen.getByRole("button", { name: "Replace logo" })).toBeTruthy();
    view.rerender(<LogoPicker stored onFile={onFile} />);
    expect(screen.getByText("Attached")).toBeTruthy();
    expect(URL.revokeObjectURL).toHaveBeenCalledWith("blob:logo");
    view.unmount();
    click.mockRestore();
  });
});

describe("FileField", () => {
  it("attaches, replaces, and ignores an empty pick", () => {
    const onFile = vi.fn();
    const chosen = new File(["a"], "gst.pdf", { type: "application/pdf" });
    function Harness({ draft }: { draft: SetupDraft }) {
      return (
        <FileField
          label="GST certificate"
          slot="gst"
          draft={draft}
          accept="application/pdf"
          onFile={onFile}
        />
      );
    }
    const view = render(<Harness draft={emptyDraft()} />);
    const input = view.container.querySelector('input[type="file"]') as HTMLInputElement;
    fireEvent.click(screen.getByRole("button", { name: "Attach" }));
    fireEvent.change(input, { target: { files: [] } });
    expect(onFile).not.toHaveBeenCalled();
    fireEvent.change(input, { target: { files: [chosen] } });
    expect(onFile).toHaveBeenCalledWith("gst", chosen);
    const stored = {
      ...emptyDraft(),
      stored: [{ slot: "gst", contentType: "application/pdf", url: "/gst" }],
    };
    view.rerender(<Harness draft={stored} />);
    expect(screen.getByText("Attached")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Replace" }));
    view.rerender(<Harness draft={{ ...emptyDraft(), files: { gst: chosen } }} />);
    expect(screen.getByText("gst.pdf")).toBeTruthy();
  });
});

describe("FeatureRow", () => {
  it("toggles an open switch and shows a locked row as on", () => {
    function Harness() {
      const [checked, setChecked] = useState(false);
      return (
        <FeatureRow
          icon={<span>₹</span>}
          title="Enable TDS"
          subtitle="Deduct"
          checked={checked}
          onToggle={() => setChecked((current) => !current)}
        />
      );
    }
    render(<Harness />);
    const toggle = screen.getByRole("switch", { name: "Enable TDS" });
    expect(toggle.getAttribute("aria-checked")).toBe("false");
    fireEvent.click(toggle);
    expect(toggle.getAttribute("aria-checked")).toBe("true");
    render(<FeatureRow icon={<span>₹</span>} title="Alerts" subtitle="Always" locked checked />);
    expect(screen.getByText("On")).toBeTruthy();
    expect(screen.queryByRole("switch", { name: "Alerts" })).toBeNull();
  });
});
