import { useEffect, useId, useRef, useState, type FormEvent } from "react";
import { Button } from "@/components/ui/Button";
import { Heading } from "@/components/ui/Heading";
import { IconX } from "@/components/ui/Icon";
import { Input } from "@/components/ui/Input";
import { Label } from "@/components/ui/Label";
import { Stack } from "@/components/ui/Stack";
import { Text } from "@/components/ui/Text";
import {
  blankOnlineDraft,
  draftFromOnline,
  onlineProblem,
  type OnlineDiscount,
  type OnlineDraft,
  type OnlineOffer,
} from "../../online";

export function OnlineOfferDialog({
  offer,
  saving,
  error,
  onClose,
  onSave,
}: {
  offer: OnlineOffer | null;
  saving: boolean;
  error: string | null;
  onClose: () => void;
  onSave: (draft: OnlineDraft) => void;
}) {
  const creating = offer == null;
  const formId = useId();
  const titleId = useId();
  const dialogRef = useRef<HTMLDialogElement>(null);
  const [draft, setDraft] = useState<OnlineDraft>(
    offer ? draftFromOnline(offer) : blankOnlineDraft(),
  );
  const [localError, setLocalError] = useState<string | null>(null);
  const [invalidId, setInvalidId] = useState<string | null>(null);
  const [preview, setPreview] = useState<string | null>(null);
  const message = localError ?? error;
  const shownBanner = preview ?? offer?.banner.url ?? null;

  useEffect(() => {
    const node = dialogRef.current;
    if (!node || node.open) return;
    if (typeof node.showModal === "function") node.showModal();
    else node.setAttribute("open", "");
    return () => {
      if (typeof node.close === "function" && node.open) node.close();
      else node.removeAttribute("open");
    };
  }, []);

  useEffect(() => {
    if (!draft.banner || typeof URL.createObjectURL !== "function") {
      setPreview(null);
      return;
    }
    const url = URL.createObjectURL(draft.banner);
    setPreview(url);
    return () => URL.revokeObjectURL(url);
  }, [draft.banner]);

  function patch(next: Partial<OnlineDraft>) {
    setLocalError(null);
    setInvalidId(null);
    setDraft((current) => ({ ...current, ...next }));
  }

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const problem = onlineProblem(draft, creating);
    if (problem) {
      setLocalError(problem.message);
      setInvalidId(problem.id);
      document.getElementById(problem.id)?.focus();
      return;
    }
    setLocalError(null);
    onSave(draft);
  }

  return (
    <dialog
      ref={dialogRef}
      aria-labelledby={titleId}
      className="m-auto max-h-[90vh] w-full max-w-[540px] flex-col overflow-hidden rounded-lg border-0 bg-paper p-0 shadow-pop open:flex overscroll-contain backdrop:overflow-hidden backdrop:bg-[rgba(13,32,21,0.5)] backdrop:backdrop-blur-[3px] backdrop:overscroll-contain max-[767px]:mt-auto max-[767px]:mb-0 max-[767px]:max-h-[92dvh] max-[767px]:max-w-none max-[767px]:rounded-t-2xl max-[767px]:rounded-b-none"
      onCancel={(event) => {
        event.preventDefault();
        onClose();
      }}
    >
      <Stack
        direction="row"
        align="center"
        justify="between"
        className="border-b border-line px-5 py-4"
      >
        <Heading id={titleId} level={1} className="text-[17px]">
          {creating ? "Create coupon" : "Edit coupon"}
        </Heading>
        <Button type="button" variant="ghost" size="sm" aria-label="Close" onClick={onClose}>
          <IconX size={18} />
        </Button>
      </Stack>
      <div className="min-h-0 flex-1 overflow-y-auto p-5">
        {message ? (
          <Text role="alert" className="mb-3 text-[12.5px] font-bold text-rose">
            {message}
          </Text>
        ) : null}
        <form id={formId} className="grid gap-4" onSubmit={submit}>
          <Stack className="gap-1.5">
            <Label htmlFor="online-code">Coupon code</Label>
            <Text id="online-code-hint" className="text-[12px] text-muted">
              4–20 letters, numbers, or hyphens
            </Text>
            <Input
              id="online-code"
              name="code"
              autoComplete="off"
              autoCapitalize="characters"
              autoCorrect="off"
              spellCheck={false}
              autoFocus={creating}
              maxLength={20}
              required={creating}
              readOnly={!creating}
              aria-invalid={invalidId === "online-code"}
              aria-describedby="online-code-hint"
              value={draft.code}
              onChange={(event) => patch({ code: event.target.value.toUpperCase() })}
            />
          </Stack>
          <Stack className="gap-1.5">
            <Label htmlFor="online-title">Title</Label>
            <Input
              id="online-title"
              name="title"
              autoComplete="off"
              maxLength={80}
              required
              autoFocus={!creating}
              aria-invalid={invalidId === "online-title"}
              value={draft.title}
              onChange={(event) => patch({ title: event.target.value })}
            />
          </Stack>
          <fieldset className="grid gap-2 border-0 p-0">
            <legend className="mb-1 text-[11.5px] font-bold text-ink-2">Discount</legend>
            <Stack direction="row" className="gap-4">
              <Label className="inline-flex items-center gap-2 font-semibold">
                <input
                  type="radio"
                  name="discountType"
                  value="pct"
                  checked={draft.discountType === "pct"}
                  onChange={() => patch({ discountType: "pct" as OnlineDiscount })}
                />
                Percent
              </Label>
              <Label className="inline-flex items-center gap-2 font-semibold">
                <input
                  type="radio"
                  name="discountType"
                  value="flat"
                  checked={draft.discountType === "flat"}
                  onChange={() =>
                    patch({ discountType: "flat" as OnlineDiscount, maxDiscount: "" })
                  }
                />
                Flat amount
              </Label>
            </Stack>
          </fieldset>
          <Stack className="gap-1.5">
            <Label htmlFor="online-discount">
              {draft.discountType === "pct" ? "Percent off" : "Amount off (₹)"}
            </Label>
            <Input
              id="online-discount"
              name="discountValue"
              inputMode="decimal"
              autoComplete="off"
              required
              aria-invalid={invalidId === "online-discount"}
              value={draft.discountValue}
              onChange={(event) => patch({ discountValue: event.target.value })}
            />
          </Stack>
          {draft.discountType === "pct" ? (
            <Stack className="gap-1.5">
              <Label htmlFor="online-max">Maximum discount (₹)</Label>
              <Input
                id="online-max"
                name="maxDiscount"
                inputMode="decimal"
                autoComplete="off"
                aria-invalid={invalidId === "online-max"}
                value={draft.maxDiscount}
                onChange={(event) => patch({ maxDiscount: event.target.value })}
              />
            </Stack>
          ) : null}
          <Stack className="gap-1.5">
            <Label htmlFor="online-min">Minimum order (₹)</Label>
            <Input
              id="online-min"
              name="minOrder"
              inputMode="decimal"
              autoComplete="off"
              aria-invalid={invalidId === "online-min"}
              value={draft.minOrder}
              onChange={(event) => patch({ minOrder: event.target.value })}
            />
          </Stack>
          <Stack direction="row" className="gap-3 max-md:flex-col">
            <Stack className="flex-1 gap-1.5">
              <Label htmlFor="online-starts">Starts</Label>
              <Input
                id="online-starts"
                name="startsAt"
                type="datetime-local"
                required
                aria-invalid={invalidId === "online-starts"}
                value={draft.startsAt}
                onChange={(event) => patch({ startsAt: event.target.value })}
              />
            </Stack>
            <Stack className="flex-1 gap-1.5">
              <Label htmlFor="online-ends">Ends</Label>
              <Input
                id="online-ends"
                name="endsAt"
                type="datetime-local"
                required
                aria-invalid={invalidId === "online-ends"}
                value={draft.endsAt}
                onChange={(event) => patch({ endsAt: event.target.value })}
              />
            </Stack>
          </Stack>
          <Stack direction="row" className="gap-3 max-md:flex-col">
            <Stack className="flex-1 gap-1.5">
              <Label htmlFor="online-uses">Use limit</Label>
              <Input
                id="online-uses"
                name="maxRedemptions"
                inputMode="numeric"
                autoComplete="off"
                aria-invalid={invalidId === "online-uses"}
                value={draft.maxRedemptions}
                onChange={(event) => patch({ maxRedemptions: event.target.value })}
              />
            </Stack>
            <Stack className="flex-1 gap-1.5">
              <Label htmlFor="online-per-customer">Per customer</Label>
              <Input
                id="online-per-customer"
                name="maxPerCustomer"
                inputMode="numeric"
                autoComplete="off"
                aria-invalid={invalidId === "online-per-customer"}
                value={draft.maxPerCustomer}
                onChange={(event) => patch({ maxPerCustomer: event.target.value })}
              />
            </Stack>
          </Stack>
          <Stack className="gap-1.5">
            <Label htmlFor="online-banner">{creating ? "Banner" : "Replace banner"}</Label>
            <Input
              id="online-banner"
              name="banner"
              type="file"
              accept="image/jpeg,image/png,image/webp"
              aria-invalid={invalidId === "online-banner"}
              onChange={(event) => patch({ banner: event.target.files?.[0] ?? null })}
            />
            {shownBanner ? (
              <img
                src={shownBanner}
                alt=""
                width={160}
                height={72}
                className="h-[72px] w-40 rounded-sm object-cover"
              />
            ) : null}
          </Stack>
          <Label className="inline-flex items-center gap-2 font-semibold">
            <input
              type="checkbox"
              name="active"
              checked={draft.active}
              onChange={(event) => patch({ active: event.target.checked })}
            />
            Active
          </Label>
        </form>
      </div>
      <Stack
        direction="row"
        justify="end"
        className="mt-auto gap-2.5 border-t border-line px-5 py-3.5"
      >
        <Button type="button" variant="ghost" onClick={onClose}>
          Cancel
        </Button>
        <Button type="submit" form={formId} disabled={saving}>
          {creating ? "Create coupon" : "Save coupon"}
        </Button>
      </Stack>
    </dialog>
  );
}
