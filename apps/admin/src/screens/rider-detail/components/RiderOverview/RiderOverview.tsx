import { FactList, Section, type Fact } from "@/components/molecules/Section";
import { fieldValue, formatWhen, partnerLabel, type RiderDetail } from "@/libs/utils/riders/model";
import { RiderNumberValue } from "../RiderNumberValue";

export function RiderOverview({ rider }: { rider: RiderDetail }) {
  const items: Fact[] = [
    ["Phone", fieldValue(rider.phone)],
    ["Partner type", partnerLabel(rider.partnerType)],
    ["WhatsApp", fieldValue(rider.whatsappNumber)],
    ["Email", fieldValue(rider.email)],
    ["Date of birth", fieldValue(rider.dateOfBirth)],
    ["Emergency contact", fieldValue(rider.emergencyPhone)],
    ["Referral code", fieldValue(rider.referralCode)],
    ["Aadhaar", <RiderNumberValue rider={rider} field="aadhaarNumber" name="Aadhaar" />],
    ["PAN", <RiderNumberValue rider={rider} field="panNumber" name="PAN" />],
    ["Police consent", rider.policeConsent ? "Yes" : "No"],
    [
      "Driving licence",
      <RiderNumberValue rider={rider} field="drivingLicenceNumber" name="driving licence number" />,
    ],
    [
      "Registration certificate",
      <RiderNumberValue
        rider={rider}
        field="registrationCertificateNumber"
        name="registration certificate number"
      />,
    ],
    ["Online", rider.online ? "Yes" : "No"],
    ["Reviewed", formatWhen(rider.reviewedAt)],
    ["Review comment", fieldValue(rider.reviewComment)],
  ];
  return (
    <Section title="Profile">
      <FactList columns={2} items={items} />
    </Section>
  );
}
