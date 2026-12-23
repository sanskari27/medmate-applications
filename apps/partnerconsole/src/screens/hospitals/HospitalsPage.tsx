import { IconCredit, IconEdit, IconHistory, IconReceipt } from "@/components/atoms/Icon";
import { EmptyState } from "@/components/molecules/EmptyState";
import { useDebounced } from "@/libs/hooks/useDebounced";
import { useRegisterQuery } from "@/libs/hooks/useRegisterQuery";
import { asyncView } from "@/libs/types/asyncState";
import {
  canCreateHospitals,
  canUpdateHospitals,
  hospitalDraftProblem,
  type HospitalDraft,
  type HospitalRow,
} from "@/libs/utils/hospitalsUtils/model";
import { inr } from "@/libs/utils/moneyUtils";
import { displayPhone } from "@/libs/utils/phoneUtils";
import { problemMessage } from "@/libs/utils/problemMessage";
import { saveServerCsv } from "@/libs/utils/csvUtils/csv";
import { withQuery } from "@/services/http";
import { FilterBar, SearchField } from "@/components/molecules/FilterBar/FilterBar";
import { PageBar } from "@/components/molecules/PageBar";
import { NameCell, TonePill } from "@/components/molecules/TonePill/TonePill";
import { cn } from "@/libs/utils/className";
import { StatStrip } from "@/components/molecules/StatStrip/StatStrip";
import { PageActions } from "@/components/organisms/PageChrome/PageActions";
import { usePageExport } from "@/components/organisms/PageChrome/PageChromeContext";
import { useAppDispatch, useAppSelector } from "@/store/hooks";
import { useAuthState } from "@/store/slices/auth";
import {
  loadHospitals,
  readHospitalDetail,
  repayHospitalRequest,
  saveHospitalRequest,
  selectHospitalDetail,
  selectHospitalRows,
  selectHospitalSave,
  selectHospitals,
} from "@/store/slices/hospitals";
import {
  Box,
  Button,
  DataTable,
  Heading,
  Input,
  Label,
  LoadingState,
  PhoneInput,
  Select,
  Stack,
  Text,
  phoneDigits,
} from "@medmate/ui";
import { useEffect, useState } from "react";
import { useNavigate } from "react-router-dom";

const emptyDraft: HospitalDraft = { name: "", phone: "", contactName: "", gstin: "" };
const historyPageSize = 5;

export function HospitalsPage() {
  const { session } = useAuthState();
  const dispatch = useAppDispatch();
  const navigate = useNavigate();
  const register = useRegisterQuery();
  const needle = useDebounced(register.q.trim());
  const canCreate = canCreateHospitals(session?.account.pharmacyRole, session?.account.permissions);
  const canUpdate = canUpdateHospitals(session?.account.pharmacyRole, session?.account.permissions);
  const list = asyncView(useAppSelector(selectHospitals));
  const rows = useAppSelector(selectHospitalRows);
  const [editing, setEditing] = useState<HospitalRow | null | "new">(null);
  const [ledgerId, setLedgerId] = useState<string | null>(null);

  useEffect(() => {
    void dispatch(loadHospitals(needle));
  }, [dispatch, needle]);
  usePageExport({
    run: () =>
      saveServerCsv(
        "hospitals.csv",
        withQuery("/pharmacy/hospitals/export", { q: needle || undefined }),
      ),
  });

  return (
    <Stack gap={3}>
      {canCreate ? (
        <PageActions>
          <Button type="button" onClick={() => setEditing("new")}>
            Add hospital
          </Button>
        </PageActions>
      ) : null}
      <StatStrip
        items={[
          { label: "Hospitals", value: String(rows.length) },
          {
            label: "Outstanding",
            value: inr(rows.reduce((sum, row) => sum + Number(row.outstanding), 0)),
          },
          {
            label: "Advance",
            value: inr(rows.reduce((sum, row) => sum + Number(row.advance), 0)),
          },
        ]}
      />
      <FilterBar label="Hospital filters">
        <SearchField
          label="Search hospitals"
          placeholder="Name, phone, or contact"
          value={register.q}
          onChange={(value) => register.setQuery({ q: value })}
        />
      </FilterBar>
      {list.isError ? (
        <Text className="text-13 font-bold text-rose" role="alert">
          {problemMessage(list.error, "Could not load hospitals")}
        </Text>
      ) : null}
      {list.isLoading && rows.length === 0 ? (
        <LoadingState label="Loading hospitals" />
      ) : rows.length === 0 ? (
        <EmptyState
          compact
          title={needle ? "No hospitals match your search." : "No hospitals yet."}
        />
      ) : (
        <DataTable
          rows={rows}
          rowKey={(row) => row.id}
          onRowActivate={(row) => setLedgerId(row.id)}
          columns={[
            {
              key: "hospital",
              header: "Hospital",
              render: (row) => (
                <NameCell
                  title={row.name}
                  subtitle={`${row.contactName} · ${displayPhone(row.phone)}`}
                />
              ),
            },
            {
              key: "outstanding",
              header: "Outstanding",
              align: "right",
              cellClassName: "whitespace-nowrap tabular-nums",
              render: (row) =>
                Number(row.outstanding) > 0 ? (
                  <TonePill tone="rose">{inr(row.outstanding)}</TonePill>
                ) : (
                  <Text className="text-muted">{inr(row.outstanding)}</Text>
                ),
            },
            {
              key: "advance",
              header: "Advance",
              align: "right",
              cellClassName: "whitespace-nowrap tabular-nums",
              render: (row) =>
                Number(row.advance) > 0 ? (
                  <TonePill tone="green">{`Advance ${inr(row.advance)}`}</TonePill>
                ) : (
                  <Text className="text-muted">{inr(row.advance)}</Text>
                ),
            },
            {
              key: "actions",
              header: "Actions",
              align: "right",
              render: (row) => (
                <Stack direction="row" gap={1} justify="end">
                  <Button
                    type="button"
                    size="sm"
                    variant="ghost"
                    aria-label={`History for ${row.name}`}
                    onClick={() => navigate(`/hospital-sales?q=${encodeURIComponent(row.phone)}`)}
                  >
                    <IconHistory size={16} />
                  </Button>
                  <Button
                    type="button"
                    size="sm"
                    variant="ghost"
                    aria-label={`Credit for ${row.name}`}
                    onClick={() => setLedgerId(row.id)}
                  >
                    <IconCredit size={16} />
                  </Button>
                  <Button
                    type="button"
                    size="sm"
                    variant="ghost"
                    aria-label={`Bill for ${row.name}`}
                    onClick={() =>
                      navigate(`/hospital-billing?hospital=${encodeURIComponent(row.id)}`)
                    }
                  >
                    <IconReceipt size={16} />
                  </Button>
                  {canUpdate ? (
                    <Button
                      type="button"
                      size="sm"
                      variant="ghost"
                      aria-label={`Edit ${row.name}`}
                      onClick={() => setEditing(row)}
                    >
                      <IconEdit size={16} />
                    </Button>
                  ) : null}
                </Stack>
              ),
            },
          ]}
        />
      )}
      {editing ? (
        <HospitalForm
          hospital={editing === "new" ? null : editing}
          onClose={() => setEditing(null)}
        />
      ) : null}
      {ledgerId ? (
        <Ledger
          id={ledgerId}
          canUpdate={canUpdate}
          onEdit={(row) => {
            setLedgerId(null);
            setEditing(row);
          }}
          onClose={() => setLedgerId(null)}
        />
      ) : null}
    </Stack>
  );
}

function HospitalForm({
  hospital,
  onClose,
}: {
  hospital: HospitalRow | null;
  onClose: () => void;
}) {
  const dispatch = useAppDispatch();
  const save = asyncView(useAppSelector(selectHospitalSave));
  const [draft, setDraft] = useState<HospitalDraft>(
    hospital
      ? {
          name: hospital.name,
          phone: phoneDigits(hospital.phone),
          contactName: hospital.contactName,
          gstin: hospital.gstin ?? "",
        }
      : emptyDraft,
  );
  const problem = hospitalDraftProblem(draft);

  async function submit() {
    const saved = await dispatch(
      saveHospitalRequest({
        id: hospital?.id,
        body: { ...draft, gstin: draft.gstin.trim().toUpperCase() },
      }),
    );
    if (saveHospitalRequest.fulfilled.match(saved)) onClose();
  }

  return (
    <Box
      className="fixed inset-0 z-[100] flex items-center justify-center bg-[rgba(13,32,21,0.5)] p-6"
      onClick={onClose}
    >
      <Box
        role="dialog"
        aria-modal="true"
        aria-label={hospital ? "Edit hospital" : "Add hospital"}
        className="w-full max-w-[440px] rounded-lg bg-paper p-5 shadow-pop"
        onClick={(event) => event.stopPropagation()}
      >
        <Heading level={3}>{hospital ? "Edit hospital" : "Add hospital"}</Heading>
        <Stack gap={2} className="mt-4">
          <Field
            label="Name"
            value={draft.name}
            onChange={(name) => setDraft({ ...draft, name })}
          />
          <Label>
            Phone
            <PhoneInput
              aria-label="Phone"
              value={draft.phone}
              onChange={(phone) => setDraft({ ...draft, phone })}
            />
          </Label>
          <Field
            label="Person of contact"
            value={draft.contactName}
            onChange={(contactName) => setDraft({ ...draft, contactName })}
          />
          <Field
            label="GSTIN"
            value={draft.gstin}
            onChange={(gstin) => setDraft({ ...draft, gstin })}
          />
          {save.isError ? (
            <Text className="text-13 font-bold text-rose" role="alert">
              {problemMessage(save.error, "Could not save this hospital")}
            </Text>
          ) : null}
          <Stack direction="row" align="center" justify="end" gap={2}>
            {problem && !save.isLoading ? (
              <Text className="mr-auto text-xs text-muted">{problem}</Text>
            ) : null}
            <Button type="button" variant="secondary" onClick={onClose}>
              Cancel
            </Button>
            <Button
              type="button"
              disabled={save.isLoading || !/^[0-9]{10}$/.test(draft.phone) || problem != null}
              onClick={() => void submit()}
            >
              Save
            </Button>
          </Stack>
        </Stack>
      </Box>
    </Box>
  );
}

function Ledger({
  id,
  canUpdate,
  onEdit,
  onClose,
}: {
  id: string;
  canUpdate: boolean;
  onEdit: (row: HospitalRow) => void;
  onClose: () => void;
}) {
  const dispatch = useAppDispatch();
  const detail = asyncView(useAppSelector(selectHospitalDetail));
  const save = asyncView(useAppSelector(selectHospitalSave));
  const [amount, setAmount] = useState("");
  const [mode, setMode] = useState<"cash" | "upi" | "card">("cash");
  const [note, setNote] = useState("");
  // One key per payment, so a retry after a lost answer is not saved twice.
  const [key, setKey] = useState(() => crypto.randomUUID());
  const [tab, setTab] = useState<"repayment" | "history">("repayment");
  const [historyPage, setHistoryPage] = useState(1);

  useEffect(() => {
    void dispatch(readHospitalDetail(id));
  }, [dispatch, id]);

  const hospital = detail.data?.hospital;
  const outstanding = Number(hospital?.outstanding ?? "0.00");
  const entered = Math.round(Number(amount) * 100);
  const extra = entered - Math.round(outstanding * 100);
  const keepingAdvance = extra > 0;
  const transactions = detail.data?.transactions ?? [];
  const historyPages = Math.max(1, Math.ceil(transactions.length / historyPageSize));
  const historyPageSafe = Math.min(historyPage, historyPages);
  const historyRows = transactions.slice(
    (historyPageSafe - 1) * historyPageSize,
    historyPageSafe * historyPageSize,
  );

  async function settle() {
    const paid = await dispatch(repayHospitalRequest({ id, amount, mode, note, key }));
    if (repayHospitalRequest.fulfilled.match(paid)) {
      setAmount("");
      setNote("");
      setKey(crypto.randomUUID());
    }
  }

  return (
    <Box
      className="fixed inset-0 z-[100] flex items-center justify-center bg-[rgba(13,32,21,0.5)] p-6"
      onClick={onClose}
    >
      <Box
        role="dialog"
        aria-modal="true"
        aria-label="Hospital ledger"
        className="flex max-h-[90vh] w-full max-w-[640px] flex-col overflow-hidden rounded-lg bg-paper shadow-pop"
        onClick={(event) => event.stopPropagation()}
      >
        <Stack className="gap-1 border-b border-line px-5 py-4">
          <Heading level={3}>{hospital?.name ?? "Hospital"}</Heading>
          <Text className="text-13 text-muted">
            {hospital ? `${displayPhone(hospital.phone)} · ${hospital.contactName}` : "Loading"}
          </Text>
          <Text className="font-bold">Outstanding {inr(hospital?.outstanding ?? "0.00")}</Text>
          {hospital && Number(hospital.advance) > 0 ? (
            <Text className="font-bold">Advance {inr(hospital.advance)}</Text>
          ) : null}
        </Stack>
        <Box className="px-5 pt-3">
          <Stack
            direction="row"
            role="tablist"
            aria-label="Hospital ledger view"
            className="inline-flex gap-0.5 rounded-[10px] border border-line bg-canvas p-[3px]"
          >
            <Button
              type="button"
              role="tab"
              variant="ghost"
              size="sm"
              aria-selected={tab === "repayment"}
              className={cn(
                "rounded-[7px] border-transparent shadow-none",
                tab === "repayment"
                  ? "bg-dark text-white hover:bg-dark hover:text-white"
                  : "bg-transparent text-muted hover:bg-wash hover:text-ink",
              )}
              onClick={() => setTab("repayment")}
            >
              Repayment
            </Button>
            <Button
              type="button"
              role="tab"
              variant="ghost"
              size="sm"
              aria-selected={tab === "history"}
              className={cn(
                "rounded-[7px] border-transparent shadow-none",
                tab === "history"
                  ? "bg-dark text-white hover:bg-dark hover:text-white"
                  : "bg-transparent text-muted hover:bg-wash hover:text-ink",
              )}
              onClick={() => setTab("history")}
            >
              History
            </Button>
          </Stack>
        </Box>
        <Box className="min-h-0 flex-1 overflow-y-auto p-5">
          {detail.isLoading ? (
            <LoadingState label={tab === "history" ? "Loading history" : "Loading ledger"} />
          ) : null}
          {tab === "repayment" && canUpdate && hospital ? (
            <Stack gap={2}>
              <Field label="Amount" value={amount} onChange={setAmount} />
              <Label className="flex flex-col gap-1.5">
                Mode
                <Select
                  aria-label="Payment mode"
                  className="w-full"
                  value={mode}
                  onChange={(event) => setMode(event.target.value as "cash" | "upi" | "card")}
                >
                  <option value="cash">Cash</option>
                  <option value="upi">UPI</option>
                  <option value="card">Card</option>
                </Select>
              </Label>
              <Field label="Note" value={note} onChange={setNote} />
              {keepingAdvance ? (
                <Text className="text-13 text-muted">
                  {inr((extra / 100).toFixed(2))} will be kept as advance
                </Text>
              ) : null}
              {save.isError ? (
                <Text className="text-13 font-bold text-rose" role="alert">
                  {problemMessage(save.error, "Could not record this payment")}
                </Text>
              ) : null}
              <Button
                type="button"
                disabled={save.isLoading || !amount}
                onClick={() => void settle()}
              >
                Record payment
              </Button>
            </Stack>
          ) : null}
          {tab === "history" && !detail.isLoading ? (
            historyRows.length === 0 ? (
              <Text className="text-13 text-muted">No history yet.</Text>
            ) : (
              <Stack gap={2}>
                {historyRows.map((txn) => (
                  <Stack key={`${txn.kind}-${txn.number}`} direction="row" justify="between">
                    <Text className="text-13">
                      {txn.kind === "sale" ? "Sale" : txn.kind === "return" ? "Return" : "Payment"}{" "}
                      {txn.number}
                      {txn.note ? ` · ${txn.note}` : ""}
                    </Text>
                    <Text className="text-13 font-bold tabular-nums">{inr(txn.amount)}</Text>
                  </Stack>
                ))}
              </Stack>
            )
          ) : null}
        </Box>
        {tab === "history" ? (
          <PageBar
            page={historyPageSafe}
            size={historyPageSize}
            total={transactions.length}
            onPage={setHistoryPage}
          />
        ) : null}
        <Stack direction="row" justify="end" gap={2} className="border-t border-line px-5 py-3">
          {hospital && canUpdate ? (
            <Button type="button" variant="secondary" onClick={() => onEdit(hospital)}>
              Edit
            </Button>
          ) : null}
          <Button type="button" variant="secondary" onClick={onClose}>
            Close
          </Button>
        </Stack>
      </Box>
    </Box>
  );
}

function Field({
  label,
  value,
  onChange,
}: {
  label: string;
  value: string;
  onChange: (value: string) => void;
}) {
  return (
    <Label className="flex flex-col gap-1.5">
      {label}
      <Input aria-label={label} value={value} onChange={(event) => onChange(event.target.value)} />
    </Label>
  );
}
