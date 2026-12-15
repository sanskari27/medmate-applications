import { useEffect, useState } from "react";
import { Box, Button, FilterField, Heading, Input, Select, Stack, Text, Toggle } from "@medmate/ui";

import { IconPlus, IconTag } from "@/components/atoms/Icon";

import { apiFileUrl } from "@/config/env";
import { asyncView } from "@/libs/types/asyncState";
import { problemMessage } from "@/libs/utils/problemMessage";
import { useAppDispatch, useAppSelector } from "@/store/hooks";
import { cn } from "@/libs/utils/className";
import { OnlineOfferDialog } from "../OnlineOfferDialog";
import type { OfferAccess } from "@/libs/utils/offersUtils/model";
import {
  draftFromOnline,
  onlineDiscountLabel,
  onlineWindowLabel,
  toOnlineFormData,
  type OnlineDraft,
  type OnlineOffer,
} from "@/libs/utils/offersUtils/online";
import {
  loadOnlineOffers,
  saveOnlineOffer,
  selectOfferSave,
  selectOnlineOffers,
} from "@/store/slices/offers";

export function OnlineOffersSection({ access }: { access: OfferAccess }) {
  const dispatch = useAppDispatch();
  const list = asyncView(useAppSelector(selectOnlineOffers));
  const createState = asyncView(useAppSelector(selectOfferSave));
  const updateState = createState;
  const [toggleFault, setToggleFault] = useState<string | null>(null);
  useEffect(() => {
    void dispatch(loadOnlineOffers());
  }, [dispatch]);
  const [dialog, setDialog] = useState<OnlineOffer | "create" | null>(null);
  const [query, setQuery] = useState("");
  const [status, setStatus] = useState<"all" | "active" | "paused">("all");
  const offers = list.data?.coupons ?? [];
  const needle = query.trim().toLowerCase();
  const shown = offers.filter((offer) => {
    if (status === "active" && !offer.active) return false;
    if (status === "paused" && offer.active) return false;
    if (!needle) return true;
    return `${offer.title} ${offer.code}`.toLowerCase().includes(needle);
  });
  const saving = createState.isLoading || updateState.isLoading;
  const saveError = dialog === "create" ? createState : updateState;
  const dialogError = saveError.isError
    ? problemMessage(saveError.error, "Could not save the coupon")
    : null;

  async function save(draft: OnlineDraft) {
    const body = toOnlineFormData(draft);
    const result =
      dialog === "create"
        ? dispatch(saveOnlineOffer({ body }))
        : dispatch(saveOnlineOffer({ id: (dialog as OnlineOffer).id, body }));
    try {
      await result.unwrap();
      setDialog(null);
    } catch {
      return;
    }
  }

  async function toggle(offer: OnlineOffer) {
    const draft = { ...draftFromOnline(offer), active: !offer.active };
    try {
      await dispatch(saveOnlineOffer({ id: offer.id, body: toOnlineFormData(draft) })).unwrap();
      setToggleFault(null);
    } catch (error) {
      setToggleFault(problemMessage(error, "Could not update the coupon"));
      return;
    }
  }

  return (
    <Box className="mt-10">
      <Stack direction="row" align="end" wrap className="mb-4 gap-3">
        <Stack className="gap-1">
          <Heading level={2} className="text-[16px]">
            Online offers
          </Heading>
          <Text className="text-[12.5px] text-muted">
            Coupons customers can apply on online orders from this pharmacy.
          </Text>
        </Stack>
        <Box className="flex-1" />
        <search>
          <Stack direction="row" align="end" wrap className="gap-3">
            <FilterField label="Search" className="w-[240px]">
              <Input
                aria-label="Search online offers"
                placeholder="Search title or code…"
                value={query}
                onChange={(event) => setQuery(event.target.value)}
              />
            </FilterField>
            <FilterField label="Status">
              <Select
                aria-label="Online offer status"
                value={status}
                onChange={(event) => setStatus(event.target.value as "all" | "active" | "paused")}
                className="min-w-[140px]"
              >
                <option value="all">All</option>
                <option value="active">Active</option>
                <option value="paused">Paused</option>
              </Select>
            </FilterField>
          </Stack>
        </search>
        {access.create ? (
          <Button type="button" onClick={() => setDialog("create")}>
            <IconPlus size={16} /> Create coupon
          </Button>
        ) : null}
      </Stack>
      {list.isLoading ? (
        <Text className="text-[13.5px] text-muted">Loading online offers</Text>
      ) : null}
      {list.isError ? (
        <Text role="alert" className="mb-3 text-[12.5px] font-bold text-rose">
          {problemMessage(list.error, "Could not load online offers")}
        </Text>
      ) : null}
      {toggleFault && dialog == null ? (
        <Text role="alert" className="mb-3 text-[12.5px] font-bold text-rose">
          {toggleFault}
        </Text>
      ) : null}
      {!list.isLoading && !list.isError && offers.length === 0 ? (
        <Box className="flex flex-col rounded-md border border-line bg-paper p-[18px] shadow-sm">
          <Box className="px-5 py-9 text-center text-muted">
            <Box className="mx-auto mb-3 grid h-11 w-11 place-items-center rounded-xl bg-wash text-mid">
              <IconTag size={30} />
            </Box>
            <Heading level={3} className="mb-[5px] text-[15px]">
              No online offers yet
            </Heading>
            <Text>Create a coupon customers can use at checkout.</Text>
          </Box>
        </Box>
      ) : null}
      {!list.isLoading && offers.length > 0 && shown.length === 0 ? (
        <Text className="text-[13.5px] text-muted">No online offers match this filter.</Text>
      ) : null}
      {shown.length > 0 ? (
        <Box className="grid grid-cols-[repeat(auto-fill,minmax(min(100%,280px),1fr))] gap-4">
          {shown.map((offer) => (
            <OnlineOfferCard
              key={offer.id}
              offer={offer}
              canUpdate={access.update}
              onToggle={() => void toggle(offer)}
              onEdit={() => setDialog(offer)}
            />
          ))}
        </Box>
      ) : null}
      {dialog ? (
        <OnlineOfferDialog
          offer={dialog === "create" ? null : dialog}
          saving={saving}
          error={dialogError}
          onClose={() => setDialog(null)}
          onSave={(draft) => void save(draft)}
        />
      ) : null}
    </Box>
  );
}

function OnlineOfferCard({
  offer,
  canUpdate,
  onToggle,
  onEdit,
}: {
  offer: OnlineOffer;
  canUpdate: boolean;
  onToggle: () => void;
  onEdit: () => void;
}) {
  return (
    <Box
      className={cn(
        "flex flex-col rounded-md border border-line bg-paper shadow-sm",
        offer.active ? "opacity-100" : "opacity-[0.62]",
      )}
    >
      <img
        src={apiFileUrl(offer.banner.url)}
        alt=""
        width={640}
        height={120}
        className="h-[120px] w-full rounded-t-md object-cover"
      />
      <Box className="flex-1 p-[18px]">
        <Stack direction="row" align="center" justify="between" className="mb-2.5">
          <Heading level={3} className="text-[15px]">
            {offer.title}
          </Heading>
          {canUpdate ? (
            <Toggle
              checked={offer.active}
              aria-label={`Toggle ${offer.title}`}
              onChange={() => onToggle()}
            />
          ) : null}
        </Stack>
        <Stack direction="row" align="center" className="flex-wrap gap-1.5">
          <Text
            as="span"
            className="inline-flex items-center rounded-full bg-wash px-[9px] py-[3px] text-[11px] font-bold text-mid"
          >
            {onlineDiscountLabel(offer)}
          </Text>
          <Text
            as="span"
            className="inline-flex items-center rounded-xs border border-line-2 bg-paper px-[7px] py-0.5 font-mono text-[10.5px] font-bold text-ink-2"
          >
            {offer.code}
          </Text>
        </Stack>
        <Text className="mt-2.5 text-[12.5px] text-muted">
          {onlineWindowLabel(offer.startsAt, offer.endsAt)}
          {" · "}
          {offer.maxRedemptions == null
            ? `${offer.redemptions} uses`
            : `${offer.redemptions} / ${offer.maxRedemptions} uses`}
        </Text>
      </Box>
      <Stack
        direction="row"
        align="center"
        justify="between"
        className="mt-auto gap-2.5 border-t border-line px-5 py-3.5"
      >
        <Text
          as="span"
          className={cn(
            "inline-flex items-center gap-1 rounded-full px-[9px] py-[3px] text-[11px] font-bold",
            offer.active ? "bg-wash text-mid" : "bg-gray-pill text-muted",
          )}
        >
          <Box className="inline-block h-1.5 w-1.5 shrink-0 rounded-full bg-current" />
          {offer.active ? "Active" : "Paused"}
        </Text>
        {canUpdate ? (
          <Button type="button" variant="line" size="sm" onClick={onEdit}>
            Edit
          </Button>
        ) : null}
      </Stack>
    </Box>
  );
}
