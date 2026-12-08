import type { ChangeEvent } from "react";
import { useState } from "react";
import { Box } from "@/components/ui/Box";
import { Button } from "@/components/ui/Button";
import { Heading } from "@/components/ui/Heading";
import { IconX } from "@/components/ui/Icon";
import { Input } from "@/components/ui/Input";
import { Label } from "@/components/ui/Label";
import { Stack } from "@/components/ui/Stack";
import { Text } from "@/components/ui/Text";
import { inventoryApi } from "@/features/inventory";
import { useDebounced } from "@/hooks/useDebounced";
import {
  appliesLabel,
  blankDraft,
  discountLabel,
  draftFromOffer,
  draftIsValid,
  draftProblem,
  offerWindowLabel,
  type Offer,
  type OfferDraft,
  type OfferScope,
  type OfferType,
} from "../../model";

const selectClass =
  "w-full rounded-sm border border-line-2 bg-paper px-3 py-[9px] text-[13.5px] text-ink outline-none focus:border-mid focus:shadow-focus";

export function OfferDialog({
  offer,
  saving,
  error,
  onClose,
  onSave,
}: {
  offer: Offer | null;
  saving: boolean;
  error: string | null;
  onClose: () => void;
  onSave: (draft: OfferDraft) => void;
}) {
  const [draft, setDraft] = useState<OfferDraft>(offer ? draftFromOffer(offer) : blankDraft());
  const [reviewing, setReviewing] = useState(false);
  const [localError, setLocalError] = useState<string | null>(null);
  const [productQuery, setProductQuery] = useState("");
  const needle = useDebounced(productQuery.trim());
  const search = inventoryApi.useListInventoryQuery(
    { page: 1, size: 25, q: needle },
    { skip: draft.scope !== "product" || needle.length === 0 },
  );
  const creating = offer == null;
  const title = reviewing
    ? creating
      ? "Confirm offer"
      : "Confirm changes"
    : creating
      ? "Create offer"
      : "Edit offer";
  const valid = draftIsValid(draft);
  const message = localError ?? error;
  const choices = (search.data?.products ?? []).map((product) => ({
    value: product.productId,
    label: product.name,
  }));
  if (draft.target && !choices.some((choice) => choice.value === draft.target)) {
    choices.unshift({ value: draft.target, label: draft.target });
  }

  function patch(next: Partial<OfferDraft>) {
    setLocalError(null);
    setDraft((current) => ({ ...current, ...next }));
  }

  function review() {
    const problem = draftProblem(draft);
    if (problem) {
      setLocalError(problem);
      return;
    }
    setLocalError(null);
    setReviewing(true);
  }

  return (
    <Box
      className="fixed inset-0 z-[100] flex items-center justify-center bg-[rgba(13,32,21,0.5)] p-6 backdrop-blur-[3px] max-md:items-end max-md:p-0"
      onClick={onClose}
    >
      <Box
        role="dialog"
        aria-modal="true"
        aria-label={title}
        className="flex max-h-[90vh] w-full max-w-[540px] flex-col overflow-hidden rounded-lg bg-paper shadow-pop max-md:max-h-[92dvh] max-md:max-w-none max-md:rounded-t-2xl max-md:rounded-b-none"
        onClick={(event) => event.stopPropagation()}
      >
        <Stack
          direction="row"
          align="center"
          justify="between"
          className="border-b border-line px-5 py-4"
        >
          <Heading level={3} className="text-[17px]">
            {title}
          </Heading>
          <Button
            type="button"
            variant="ghost"
            aria-label="Close"
            className="grid h-8 w-8 place-items-center rounded-sm border-0 bg-wash-2 p-0 text-ink-2 shadow-none hover:bg-wash"
            onClick={onClose}
          >
            <IconX size={18} />
          </Button>
        </Stack>
        <Box className="overflow-y-auto p-5">
          {reviewing ? (
            <Stack className="gap-3">
              <Text className="text-[13.5px] text-ink-2">
                {creating
                  ? "This offer goes live for the window below. Confirm only if the discount and dates are correct."
                  : "Confirm these changes before they apply."}
              </Text>
              <Box className="rounded-md border border-line bg-wash-2 p-4">
                <Heading level={4} className="text-[15px]">
                  {draft.title.trim() || "Untitled offer"}
                </Heading>
                <Text className="mt-2 text-[13px] font-bold text-mid">
                  {discountLabel(draft.type, Number(draft.value))}
                </Text>
                <Text className="mt-1.5 font-mono text-[12px] font-bold text-ink-2">
                  {draft.code.trim().toUpperCase()}
                </Text>
                <Text className="mt-2.5 text-[12.5px] text-muted">
                  Applies to {appliesLabel(draft.scope)}
                  {draft.scope === "product" && draft.target ? ` · ${draft.target}` : null}
                </Text>
                <Text className="mt-1.5 text-[12.5px] text-muted">
                  {offerWindowLabel(draft.startsAt, draft.endsAt)}
                </Text>
              </Box>
            </Stack>
          ) : (
            <Box className="grid grid-cols-2 gap-3.5 max-md:grid-cols-1">
              <Box className="col-span-2 flex flex-col gap-1.5 max-md:col-span-1">
                <Label>Offer title</Label>
                <Input
                  value={draft.title}
                  placeholder="Monsoon Health Sale"
                  onChange={(event) => patch({ title: event.target.value })}
                />
              </Box>
              <Box className="flex flex-col gap-1.5">
                <Label>Coupon code</Label>
                <Input
                  value={draft.code}
                  placeholder="NAMMA25"
                  className="font-mono"
                  onChange={(event) => patch({ code: event.target.value.toUpperCase() })}
                />
              </Box>
              <Box className="flex flex-col gap-1.5">
                <Label>Discount type</Label>
                <select
                  className={selectClass}
                  value={draft.type}
                  aria-label="Discount type"
                  onChange={(event: ChangeEvent<HTMLSelectElement>) =>
                    patch({ type: event.target.value as OfferType })
                  }
                >
                  <option value="pct">Percentage %</option>
                  <option value="flat">Flat ₹</option>
                </select>
              </Box>
              <Box className="flex flex-col gap-1.5">
                <Label>{draft.type === "pct" ? "Percent off" : "Amount off (₹)"}</Label>
                <Input
                  type="number"
                  min={0}
                  max={draft.type === "pct" ? 100 : undefined}
                  value={draft.value}
                  onChange={(event) => patch({ value: event.target.value })}
                />
              </Box>
              <Box className="flex flex-col gap-1.5">
                <Label>Applies to</Label>
                <select
                  className={selectClass}
                  value={draft.scope}
                  aria-label="Applies to"
                  onChange={(event: ChangeEvent<HTMLSelectElement>) =>
                    patch({ scope: event.target.value as OfferScope, target: "" })
                  }
                >
                  <option value="all">All products</option>
                  <option value="product">One product</option>
                </select>
              </Box>
              {draft.scope === "product" ? (
                <Box className="col-span-2 flex flex-col gap-1.5 max-md:col-span-1">
                  <Label>Product</Label>
                  <Input
                    aria-label="Search product"
                    placeholder="Search inventory"
                    value={productQuery}
                    onChange={(event) => setProductQuery(event.target.value)}
                  />
                  <select
                    className={selectClass}
                    value={draft.target}
                    aria-label="Product"
                    onChange={(event: ChangeEvent<HTMLSelectElement>) =>
                      patch({ target: event.target.value })
                    }
                  >
                    <option value="">Select…</option>
                    {choices.map((choice) => (
                      <option key={choice.value} value={choice.value}>
                        {choice.label}
                      </option>
                    ))}
                  </select>
                </Box>
              ) : null}
              <Box className="flex flex-col gap-1.5">
                <Label htmlFor="offer-starts">Starts</Label>
                <Input
                  id="offer-starts"
                  type="datetime-local"
                  required
                  value={draft.startsAt}
                  onChange={(event) => patch({ startsAt: event.target.value })}
                />
              </Box>
              <Box className="flex flex-col gap-1.5">
                <Label htmlFor="offer-ends">Ends</Label>
                <Input
                  id="offer-ends"
                  type="datetime-local"
                  required
                  value={draft.endsAt}
                  onChange={(event) => patch({ endsAt: event.target.value })}
                />
              </Box>
            </Box>
          )}
          {message ? (
            <Text className="mt-3 text-[12.5px] font-bold text-rose">{message}</Text>
          ) : null}
        </Box>
        <Stack
          direction="row"
          justify="end"
          className="mt-auto gap-2.5 border-t border-line px-5 py-3.5"
        >
          {reviewing ? (
            <>
              <Button type="button" variant="ghost" onClick={() => setReviewing(false)}>
                Back
              </Button>
              <Button type="button" disabled={saving} onClick={() => onSave(draft)}>
                {creating ? "Go live" : "Save offer"}
              </Button>
            </>
          ) : (
            <>
              <Button type="button" variant="ghost" onClick={onClose}>
                Cancel
              </Button>
              <Button type="button" disabled={!valid || saving} onClick={review}>
                {creating ? "Review & launch" : "Review & save"}
              </Button>
            </>
          )}
        </Stack>
      </Box>
    </Box>
  );
}
