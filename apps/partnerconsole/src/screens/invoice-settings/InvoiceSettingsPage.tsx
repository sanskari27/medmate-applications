import { useEffect, useState } from "react";

import { Box, Button, LoadingState, Stack, Text } from "@medmate/ui";
import { asyncView } from "@/libs/types/asyncState";
import { problemMessage } from "@/libs/utils/problemMessage";
import { useAppDispatch, useAppSelector } from "@/store/hooks";
import { applicationSubmitted, useAuthState } from "@/store/slices/auth";
import {
  loadInvoiceSettings,
  saveInvoiceSettings,
  selectInvoiceSettings,
  selectInvoiceSettingsSave,
} from "@/store/slices/invoiceSettings";
import { BrandingCard } from "./components/BrandingCard";
import { ContentCard } from "./components/ContentCard";
import { InvoicePreview } from "./components/InvoicePreview";
import { SaveConfirm } from "./components/SaveConfirm";
import { TemplateCard } from "./components/TemplateCard";
import {
  canUpdateInvoiceSettings,
  draftFromSettings,
  invoiceDraftProblem,
  isDirty,
  signatureChanged,
  toFormData,
  type InvoiceDraft,
} from "@/libs/utils/invoiceSettingsUtils/model";

export function InvoiceSettingsPage() {
  const { session } = useAuthState();
  const dispatch = useAppDispatch();
  const canUpdate = canUpdateInvoiceSettings(
    session?.account.pharmacyRole,
    session?.account.permissions,
  );
  const settings = asyncView(useAppSelector(selectInvoiceSettings));
  const update = asyncView(useAppSelector(selectInvoiceSettingsSave));
  useEffect(() => {
    void dispatch(loadInvoiceSettings());
  }, [dispatch]);
  const [baseline, setBaseline] = useState<InvoiceDraft | null>(null);
  const [draft, setDraft] = useState<InvoiceDraft | null>(null);
  const [confirming, setConfirming] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (!settings.data) return;
    const next = draftFromSettings(settings.data);
    setBaseline(next);
    setDraft(next);
  }, [settings.data]);

  function patch(partial: Partial<InvoiceDraft>) {
    setDraft((current) => (current ? { ...current, ...partial } : current));
  }

  async function confirmSave() {
    const current = draft!;
    setError(null);
    try {
      const saved = await dispatch(saveInvoiceSettings(toFormData(current))).unwrap();
      dispatch(
        applicationSubmitted({
          status: saved.status,
          rejection: saved.rejection,
          pinSetupRequired: saved.pinSetupRequired,
          displayName: session?.account.displayName ?? null,
        }),
      );
      if (saved.status === "approved") {
        const next = draftFromSettings(saved);
        setBaseline(next);
        setDraft(next);
      }
      setConfirming(false);
    } catch (caught) {
      setError(problemMessage(caught, "Could not save invoice settings"));
    }
  }

  if (settings.isError) {
    return (
      <Text className="text-[12.5px] font-bold text-rose">Could not load invoice settings</Text>
    );
  }
  if (!draft || !baseline || !settings.data) {
    return <LoadingState label="Loading invoice settings" />;
  }
  const dirty = isDirty(baseline, draft);
  const review = signatureChanged(draft);
  const problem = invoiceDraftProblem(draft);
  return (
    <>
      <Box className="mx-auto grid w-full max-w-[1680px] items-start gap-[18px] grid-cols-[minmax(0,1fr)_minmax(0,1.05fr)] max-[1080px]:grid-cols-1">
        <Stack className="min-w-0 gap-4">
          <fieldset disabled={!canUpdate} className="m-0 flex min-w-0 flex-col gap-4 border-0 p-0">
            <TemplateCard draft={draft} disabled={!canUpdate} onChange={patch} />
            <BrandingCard
              draft={draft}
              logo={settings.data.logo}
              signature={settings.data.signature}
              disabled={!canUpdate}
              onChange={patch}
            />
            <ContentCard draft={draft} disabled={!canUpdate} onChange={patch} />
          </fieldset>
          {canUpdate ? (
            <Stack direction="row" justify="center" className="border-t border-line pt-4">
              {problem ? (
                <Text className="mr-auto text-[12.5px] font-bold text-rose" role="alert">
                  {problem}
                </Text>
              ) : null}
              <Button
                type="button"
                disabled={!dirty || update.isLoading || Boolean(problem)}
                onClick={() => {
                  setConfirming(true);
                }}
              >
                Save
              </Button>
            </Stack>
          ) : null}
        </Stack>
        <InvoicePreview
          draft={draft}
          logo={settings.data.logo}
          signature={settings.data.signature}
          pharmacy={settings.data.pharmacy}
        />
      </Box>
      {confirming ? (
        <SaveConfirm
          review={review}
          saving={update.isLoading}
          error={error}
          onCancel={() => {
            if (update.isLoading) return;
            setConfirming(false);
            setError(null);
          }}
          onConfirm={() => void confirmSave()}
        />
      ) : null}
    </>
  );
}
