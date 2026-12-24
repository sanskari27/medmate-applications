import type { ReactNode } from "react";
import { Link } from "react-router-dom";
import { Button, Stack } from "@medmate/ui";
import { TonePill } from "@/components/molecules/TonePill/TonePill";
import type { ProfileApplication, ProfileDocument } from "@/libs/utils/profileUtils/model";
import { ProfileSection } from "../controls";
import { DocumentField } from "../DocumentField";

const FEATURES = [
  ["acceptOnlineOrders", "Online orders"],
  ["selfOrderKiosk", "Kiosk"],
  ["looseSelling", "Loose selling"],
  ["lowStockAlerts", "Low-stock alerts"],
] as const;

export function InvoiceCard({
  profile,
  documents,
}: {
  profile: ProfileApplication;
  documents: ProfileDocument[];
}) {
  const signature = documents.find((document) => document.slot === "signature");
  return (
    <ProfileSection
      id="section-invoice"
      title="Invoice details"
      hint="Printed on every invoice."
      action={
        <Button asChild variant="line" size="sm">
          <Link to="/invoice-settings">Edit in Invoice Settings</Link>
        </Button>
      }
    >
      <dl className="m-0 grid grid-cols-1 gap-4 sm:grid-cols-2">
        <Fact label="Invoice number prefix">{profile.invoicePrefix || "Not set"}</Fact>
        <Fact label="Signature">
          <DocumentField
            layout="inline"
            label="Signature"
            accept=""
            stored={Boolean(signature)}
            storedUrl={signature?.url}
            contentType={signature?.contentType}
            locked
          />
        </Fact>
        <Fact label="Terms & conditions" className="sm:col-span-2">
          <span className="whitespace-pre-line">{profile.terms || "Not set"}</span>
        </Fact>
        <Fact label="Store features (chosen during setup)" className="sm:col-span-2">
          <Stack direction="row" wrap gap={2} className="pt-1">
            {FEATURES.map(([key, label]) => (
              <TonePill key={key} tone={profile[key] ? "green" : "gray"}>
                {label}: {profile[key] ? "On" : "Off"}
              </TonePill>
            ))}
          </Stack>
        </Fact>
      </dl>
    </ProfileSection>
  );
}

function Fact({
  label,
  className,
  children,
}: {
  label: string;
  className?: string;
  children: ReactNode;
}) {
  return (
    <div className={className}>
      <dt className="text-xs font-bold text-ink-2">{label}</dt>
      <dd className="m-0 mt-1 text-sm break-words text-ink">{children}</dd>
    </div>
  );
}
