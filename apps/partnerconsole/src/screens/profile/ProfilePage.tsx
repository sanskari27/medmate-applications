import { useEffect, useState } from "react";
import { LoadingState, Text } from "@medmate/ui";
import { asyncView } from "@/libs/types/asyncState";
import { problemMessage } from "@/libs/utils/problemMessage";
import { useAppDispatch, useAppSelector } from "@/store/hooks";
import { applicationSubmitted, useAuthState } from "@/store/slices/auth";
import { loadApplication, selectApplication } from "@/store/slices/application";
import { saveProfile, selectProfileSave } from "@/store/slices/profile";
import { BusinessCard } from "./components/BusinessCard";
import { ExtraDetailsCard } from "./components/ExtraDetailsCard";
import { IdentityCard } from "./components/IdentityCard";
import { InvoiceCard } from "./components/InvoiceCard";
import { LocationCard } from "./components/LocationCard";
import { OpeningHoursCard } from "./components/OpeningHoursCard";
import { SaveBar } from "./components/SaveBar";
import { SaveConfirm } from "./components/SaveConfirm";
import { SectionMenu } from "./components/SectionMenu";
import { TaxCard } from "./components/TaxCard";
import {
  formFromApplication,
  gstinProblem,
  isDirty,
  needsReview,
  profileProblem,
  toFormData,
  type ProfileForm,
} from "@/libs/utils/profileUtils/model";

export function ProfilePage() {
  const { session } = useAuthState();
  const dispatch = useAppDispatch();
  const profile = asyncView(useAppSelector(selectApplication));
  const update = asyncView(useAppSelector(selectProfileSave));
  useEffect(() => {
    void dispatch(loadApplication());
  }, [dispatch]);
  const [baseline, setBaseline] = useState<ProfileForm | null>(null);
  const [draft, setDraft] = useState<ProfileForm | null>(null);
  const [confirming, setConfirming] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (!profile.data) return;
    const next = formFromApplication(profile.data);
    setBaseline(next);
    setDraft(next);
  }, [profile.data]);

  function patch(partial: Partial<ProfileForm>) {
    setDraft((current) => {
      if (!current) return current;
      return {
        ...current,
        ...partial,
        files: partial.files ? { ...current.files, ...partial.files } : current.files,
      };
    });
  }

  async function confirmSave() {
    const current = draft!;
    setError(null);
    try {
      const saved = await dispatch(saveProfile(toFormData(current))).unwrap();
      dispatch(
        applicationSubmitted({
          status: saved.status,
          rejection: saved.rejection,
          pinSetupRequired: saved.pinSetupRequired,
          displayName: current.name.trim(),
        }),
      );
      if (saved.status === "approved") {
        const next = { ...current, removeLogo: false, removeBanner: false, files: {} };
        setBaseline(next);
        setDraft(next);
      }
      setConfirming(false);
    } catch (caught) {
      setError(problemMessage(caught, "Could not save the profile"));
    }
  }

  if (profile.isError) return <Text role="alert">Could not load the profile</Text>;
  if (!profile.data || !draft || !baseline) {
    return <LoadingState label="Loading your profile" />;
  }
  const dirty = isDirty(baseline, draft);
  const review = needsReview(baseline, draft);
  const problem = profileProblem(draft);
  const phone = session?.account.phone ?? "";
  const documents = profile.data.documents ?? [];
  return (
    // relative keeps the hidden file inputs in the page scroller, so a jump cannot scroll the app header away
    <div className="relative mx-auto flex w-full max-w-[1280px] flex-col gap-4">
      <IdentityCard draft={draft} phone={phone} documents={documents} onChange={patch} />
      <div className="flex flex-col gap-4 min-[1280px]:flex-row min-[1280px]:gap-5">
        <SectionMenu problemIn={problem ? "section-licences" : null} />
        <div className="flex min-w-0 flex-1 flex-col gap-4">
          <BusinessCard draft={draft} phone={phone} onChange={patch} />
          <LocationCard draft={draft} onChange={patch} />
          <OpeningHoursCard draft={draft} onChange={patch} />
          <TaxCard draft={draft} documents={documents} onChange={patch} />
          <InvoiceCard profile={profile.data} documents={documents} />
          <ExtraDetailsCard details={draft.extraDetails} onChange={patch} />
          {dirty ? (
            <SaveBar
              problem={problem}
              onProblem={() =>
                document
                  .getElementById(gstinProblem(draft.gstin) ? "profile-gstin" : "profile-pan")!
                  .focus()
              }
              onDiscard={() => {
                setDraft(baseline);
                setConfirming(false);
                setError(null);
              }}
              onSave={() => {
                setError(null);
                setConfirming(true);
              }}
            />
          ) : null}
        </div>
      </div>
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
    </div>
  );
}
