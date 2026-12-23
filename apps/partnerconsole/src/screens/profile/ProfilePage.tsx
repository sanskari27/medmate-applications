import { useEffect, useState } from "react";
import { Text } from "@medmate/ui";
import { asyncView } from "@/libs/types/asyncState";
import { problemMessage } from "@/libs/utils/problemMessage";
import { useAppDispatch, useAppSelector } from "@/store/hooks";
import { applicationSubmitted, useAuthState } from "@/store/slices/auth";
import { loadApplication, selectApplication } from "@/store/slices/application";
import { saveProfile, selectProfileSave } from "@/store/slices/profile";
import { BusinessCard } from "./components/BusinessCard";
import { CategoriesCard } from "./components/CategoriesCard";
import { ExtraDetailsCard } from "./components/ExtraDetailsCard";
import { OpeningHoursCard } from "./components/OpeningHoursCard";
import { SaveBar } from "./components/SaveBar";
import { SaveConfirm } from "./components/SaveConfirm";
import { TaxCard } from "./components/TaxCard";
import {
  formFromApplication,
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

  if (profile.isError) return <Text>Could not load the profile</Text>;
  if (!draft || !baseline) return <Text>Loading your profile</Text>;
  const dirty = isDirty(baseline, draft);
  const review = needsReview(baseline, draft);
  const problem = profileProblem(draft);
  return (
    <div className="mx-auto flex w-full flex-col">
      <div className="flex flex-row gap-4">
        <div className="w-full flex flex-col gap-2">
          <BusinessCard
            draft={draft}
            phone={session?.account.phone ?? ""}
            documents={profile.data?.documents ?? []}
            onChange={patch}
          />
          <OpeningHoursCard draft={draft} onChange={patch} />
          <CategoriesCard draft={draft} onChange={patch} />
          <ExtraDetailsCard details={draft.extraDetails} onChange={patch} />
        </div>
        <div className="w-full flex flex-col gap-2">
          <TaxCard
            draft={draft}
            documents={profile.data?.documents ?? []}
            terms={profile.data?.terms ?? ""}
            invoicePrefix={profile.data?.invoicePrefix ?? ""}
            features={{
              acceptOnlineOrders: Boolean(profile.data?.acceptOnlineOrders),
              selfOrderKiosk: Boolean(profile.data?.selfOrderKiosk),
              looseSelling: Boolean(profile.data?.looseSelling),
              lowStockAlerts: Boolean(profile.data?.lowStockAlerts),
            }}
            onChange={patch}
          />
        </div>
      </div>
      <SaveBar
        dirty={dirty}
        problem={problem}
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
