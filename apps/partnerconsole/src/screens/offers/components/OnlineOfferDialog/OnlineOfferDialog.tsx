import { useEffect, useId, useRef, useState, type FormEvent } from "react";
import { apiFileUrl } from "@/config/env";
import { Button, Heading, Input, Label, Stack, Text } from "@medmate/ui";
import { IconX } from "@/components/atoms/Icon";
import {
  blankOnlineDraft,
  draftFromOnline,
  onlineProblem,
  type OnlineDiscount,
  type OnlineDraft,
  type OnlineOffer,
} from "@/libs/utils/offersUtils/online";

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
  const problem = onlineProblem(draft, creating);
  const message = localError ?? error;
  const shownBanner = preview ?? (offer ? apiFileUrl(offer.banner.url) : null);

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
        <Heading id={titleId} level={3} className="text-[17px]">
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
              aria-invalid={invalidId === "online-code" || problem?.id === "online-code"}
              aria-describedby="online-code-hint"
              value={draft.code}
              onChange={(event) => patch({ code: event.target.value.toUpperCase() })}
            />
            <FieldHint id="online-code" problem={problem} />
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
              aria-invalid={invalidId === "online-title" || problem?.id === "online-title"}
              value={draft.title}
              onChange={(event) => patch({ title: event.target.value })}
            />
            <FieldHint id="online-title" problem={problem} />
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
              aria-invalid={invalidId === "online-discount" || problem?.id === "online-discount"}
              value={draft.discountValue}
              onChange={(event) => patch({ discountValue: event.target.value })}
            />
            <FieldHint id="online-discount" problem={problem} />
          </Stack>
          {draft.discountType === "pct" ? (
            <Stack className="gap-1.5">
              <Label htmlFor="online-max">Maximum discount (₹)</Label>
              <Input
                id="online-max"
                name="maxDiscount"
                inputMode="decimal"
                autoComplete="off"
                aria-invalid={invalidId === "online-max" || problem?.id === "online-max"}
                value={draft.maxDiscount}
                onChange={(event) => patch({ maxDiscount: event.target.value })}
              />
              <FieldHint id="online-max" problem={problem} />
            </Stack>
          ) : null}
          <Stack className="gap-1.5">
            <Label htmlFor="online-min">Minimum order (₹)</Label>
            <Input
              id="online-min"
              name="minOrder"
              inputMode="decimal"
              autoComplete="off"
              aria-invalid={invalidId === "online-min" || problem?.id === "online-min"}
              value={draft.minOrder}
              onChange={(event) => patch({ minOrder: event.target.value })}
            />
            <FieldHint id="online-min" problem={problem} />
          </Stack>
          <Stack direction="row" className="gap-3 max-md:flex-col">
            <Stack className="flex-1 gap-1.5">
              <Label htmlFor="online-starts">Starts</Label>
              <Input
                id="online-starts"
                name="startsAt"
                type="datetime-local"
                aria-invalid={invalidId === "online-starts" || problem?.id === "online-starts"}
                value={draft.startsAt}
                onChange={(event) => patch({ startsAt: event.target.value })}
              />
              <FieldHint id="online-starts" problem={problem} />
            </Stack>
            <Stack className="flex-1 gap-1.5">
              <Label htmlFor="online-ends">Ends</Label>
              <Input
                id="online-ends"
                name="endsAt"
                type="datetime-local"
                aria-invalid={invalidId === "online-ends" || problem?.id === "online-ends"}
                value={draft.endsAt}
                onChange={(event) => patch({ endsAt: event.target.value })}
              />
              <FieldHint id="online-ends" problem={problem} />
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
                aria-invalid={invalidId === "online-uses" || problem?.id === "online-uses"}
                value={draft.maxRedemptions}
                onChange={(event) => patch({ maxRedemptions: event.target.value })}
              />
              <FieldHint id="online-uses" problem={problem} />
            </Stack>
            <Stack className="flex-1 gap-1.5">
              <Label htmlFor="online-per-customer">Per customer</Label>
              <Input
                id="online-per-customer"
                name="maxPerCustomer"
                inputMode="numeric"
                autoComplete="off"
                aria-invalid={
                  invalidId === "online-per-customer" || problem?.id === "online-per-customer"
                }
                value={draft.maxPerCustomer}
                onChange={(event) => patch({ maxPerCustomer: event.target.value })}
              />
              <FieldHint id="online-per-customer" problem={problem} />
            </Stack>
          </Stack>
          <Stack className="gap-1.5">
            <Label htmlFor="online-banner">{creating ? "Banner *" : "Replace banner"}</Label>
            <Input
              id="online-banner"
              name="banner"
              type="file"
              accept="image/jpeg,image/png,image/webp"
              aria-invalid={invalidId === "online-banner" || problem?.id === "online-banner"}
              onChange={(event) => patch({ banner: event.target.files?.[0] ?? null })}
            />
            <FieldHint id="online-banner" problem={problem} />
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

function FieldHint({
  id,
  problem,
}: {
  id: string;
  problem: { id: string; message: string } | null;
}) {
  if (problem?.id !== id) return null;
  return <Text className="text-[12.5px] font-bold text-rose">{problem.message}</Text>;
}
