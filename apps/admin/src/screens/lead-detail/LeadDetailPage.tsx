import { useParams } from "react-router-dom";
import { Button } from "@medmate/ui";
import { FactList, Section, type Fact } from "@/components/molecules/Section";
import { StatusPill } from "@/components/molecules/StatusPill";
import { LoadedRecord, RecordPage } from "@/components/organisms";
import { useAction } from "@/libs/hooks/useAction";
import { useLoad } from "@/libs/hooks/useLoad";
import { useQueueNext } from "@/libs/hooks/useQueueNext";
import {
  fieldValue,
  formatWhen,
  formLabel,
  siteLabel,
  statusLabel,
  statusTone,
  type Lead,
} from "@/libs/utils/leads/model";
import { leadsService } from "@/services/leads";
import { useAppDispatch, useAppSelector } from "@/store";
import { fetchLead, markLead, selectLead } from "@/store/slices/leads";

function contact(lead: Lead): Fact[] {
  return [
    ["Name", fieldValue(lead.name)],
    ["Phone", fieldValue(lead.phone)],
    ["Email", fieldValue(lead.email)],
    ["Pharmacy", fieldValue(lead.pharmacyName)],
    ["City or pincode", fieldValue(lead.cityPincode)],
    ["Area", fieldValue(lead.area)],
    ["City", fieldValue(lead.city)],
    ["Preferred time", fieldValue(lead.preferredTime)],
    ["Monthly sales", fieldValue(lead.monthlySales)],
    ["Consent", fieldValue(lead.consent)],
  ];
}

function request(lead: Lead): Fact[] {
  return [
    ["Subject", fieldValue(lead.subject)],
    ["Message", fieldValue(lead.message)],
    ["Source", fieldValue(lead.source)],
    ["Notes", fieldValue(lead.notes)],
    ["Plan", fieldValue(lead.plan)],
  ];
}

const BACK = { to: "/leads", label: "Leads" };

export function LeadDetailPage() {
  const { leadId = "" } = useParams();
  const dispatch = useAppDispatch();
  const detail = useAppSelector(selectLead);
  const reload = useLoad(() => leadId && dispatch(fetchLead(leadId)), leadId);
  return (
    <LoadedRecord
      title="Lead"
      back={BACK}
      state={detail}
      arg={leadId}
      loading="Loading lead"
      failed="Could not open this lead"
      onRetry={reload}
    >
      {({ lead }) => <LeadRecord lead={lead} />}
    </LoadedRecord>
  );
}

function LeadRecord({ lead }: { lead: Lead }) {
  const dispatch = useAppDispatch();
  const openNext = useQueueNext("/leads", async () =>
    (await leadsService.list({ page: 1, size: 2, status: "new" })).leads.map((row) => row.id),
  );
  const { busy, error, notice, run } = useAction("Could not update this lead");
  const next = lead.status === "new" ? "contacted" : "new";

  function mark() {
    void run(
      async () => {
        await dispatch(markLead({ id: lead.id, status: next })).unwrap();
        // Inside `run`, so a second click cannot turn the change back while the next lead opens.
        if (next === "contacted") await openNext(lead.id, `${lead.name} is marked as contacted.`);
      },
      // The next lead says that this one is marked.
      next === "new" ? "The lead is marked as new." : undefined,
    );
  }

  return (
    <RecordPage
      title={lead.name}
      back={BACK}
      status={<StatusPill tone={statusTone(lead.status)} label={statusLabel(lead.status)} />}
      sub={`${formLabel(lead.type)} form on ${siteLabel(lead.site)}, received ${formatWhen(lead.createdAt)}`}
      notice={notice}
      error={error}
      actions={
        <Button
          type="button"
          variant={next === "contacted" ? "primary" : "line"}
          disabled={busy}
          onClick={mark}
        >
          Mark as {next}
        </Button>
      }
      history={{ type: "lead", id: lead.id }}
      tabs={[
        {
          id: "details",
          label: "Details",
          content: (
            <>
              <Section title="Contact">
                <FactList columns={2} items={contact(lead)} />
              </Section>
              <Section title="Request">
                <FactList items={request(lead)} />
              </Section>
            </>
          ),
        },
      ]}
    />
  );
}
