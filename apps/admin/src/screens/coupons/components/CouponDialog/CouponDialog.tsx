import { useEffect, useState, type FormEvent } from "react";
import { Button, Field, Input, Label, Stack, Switch, Text } from "@medmate/ui";
import { ModalDialog } from "@/components/molecules/ModalDialog";
import { Notice } from "@/components/molecules/Notice";
import { apiFileUrl } from "@/services/api";
import {
  couponProblem,
  draftFrom,
  type CouponDetail,
  type CouponDraft,
} from "@/libs/utils/coupons/model";
import { DiscountFields } from "../DiscountFields";
import { LimitFields } from "../LimitFields";
import { PharmacyFields } from "../PharmacyFields";

export function CouponDialog({
  coupon,
  saving,
  error,
  onClose,
  onSave,
}: {
  coupon: CouponDetail | null;
  saving: boolean;
  error: string | null;
  onClose: () => void;
  onSave: (draft: CouponDraft) => void;
}) {
  const creating = coupon == null;
  const [draft, setDraft] = useState<CouponDraft>(() => draftFrom(coupon));
  const [localError, setLocalError] = useState<string | null>(null);
  const [invalidId, setInvalidId] = useState<string | null>(null);
  const [preview, setPreview] = useState<string | null>(null);
  const message = localError ?? error;
  const shownBanner = preview ?? (coupon ? apiFileUrl(coupon.banner.url) : null);

  useEffect(() => {
    if (!draft.banner || typeof URL.createObjectURL !== "function") {
      setPreview(null);
      return;
    }
    const url = URL.createObjectURL(draft.banner);
    setPreview(url);
    return () => URL.revokeObjectURL(url);
  }, [draft.banner]);

  function patch(next: Partial<CouponDraft>) {
    setLocalError(null);
    setInvalidId(null);
    setDraft((current) => ({ ...current, ...next }));
  }

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (saving) return;
    const problem = couponProblem(draft, creating);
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
    <ModalDialog
      title={creating ? "Add coupon" : "Edit coupon"}
      titleId="coupon-dialog-title"
      width="wide"
      locked={saving}
      onClose={onClose}
    >
      <form
        noValidate
        className="grid gap-4"
        aria-labelledby="coupon-dialog-title"
        onSubmit={submit}
      >
        <Field label="Code" htmlFor="coupon-code" hint="4–20 letters, numbers, or hyphens">
          <Input
            id="coupon-code"
            name="code"
            autoComplete="off"
            autoCapitalize="characters"
            autoCorrect="off"
            spellCheck={false}
            autoFocus={creating}
            maxLength={20}
            required={creating}
            readOnly={!creating}
            aria-invalid={invalidId === "coupon-code"}
            value={draft.code}
            onChange={(event) => patch({ code: event.target.value })}
          />
        </Field>
        <Field label="Title" htmlFor="coupon-title">
          <Input
            id="coupon-title"
            name="title"
            autoComplete="off"
            maxLength={80}
            required
            autoFocus={!creating}
            aria-invalid={invalidId === "coupon-title"}
            value={draft.title}
            onChange={(event) => patch({ title: event.target.value })}
          />
        </Field>
        <DiscountFields draft={draft} invalidId={invalidId} patch={patch} />
        <LimitFields draft={draft} invalidId={invalidId} patch={patch} />
        <PharmacyFields draft={draft} invalidId={invalidId} patch={patch} />
        <Field
          label="Banner"
          htmlFor="coupon-banner"
          hint={
            creating ? "JPEG, PNG, or WebP, up to 2 MB" : "Leave empty to keep the current banner"
          }
        >
          <Input
            id="coupon-banner"
            name="banner"
            type="file"
            accept="image/jpeg,image/png,image/webp"
            aria-invalid={invalidId === "coupon-banner"}
            onChange={(event) => patch({ banner: event.target.files?.[0] ?? null })}
          />
        </Field>
        {shownBanner ? (
          <img
            src={shownBanner}
            alt="Banner preview"
            width={640}
            height={240}
            className="h-36 w-full rounded-sm object-cover"
          />
        ) : null}
        <Stack direction="row" align="center" justify="between" className="gap-3">
          <span className="grid gap-0.5">
            <Label htmlFor="coupon-active">Active</Label>
            <Text variant="caption">Customers can redeem this coupon while it is on</Text>
          </span>
          <Switch
            id="coupon-active"
            checked={draft.active}
            label="Active"
            onClick={() => patch({ active: !draft.active })}
          />
        </Stack>
        {message ? <Notice tone="bad">{message}</Notice> : null}
        <Stack direction="row" className="justify-end gap-2">
          <Button type="button" variant="ghost" disabled={saving} onClick={onClose}>
            Cancel
          </Button>
          <Button type="submit" disabled={saving}>
            Save coupon
          </Button>
        </Stack>
      </form>
    </ModalDialog>
  );
}
