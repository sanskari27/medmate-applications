import { useEffect, useState } from "react";
import { useNavigate } from "react-router-dom";
import { asyncView } from "@/libs/types/asyncState";
import { problemMessage } from "@/libs/utils/problemMessage";
import {
  canCreateHospitals,
  canUpdateHospitals,
  hospitalDraftProblem,
  type HospitalDraft,
  type HospitalRow,
} from "@/libs/utils/hospitalsUtils/model";
import { nationalPhoneDigits } from "@/libs/utils/phoneUtils";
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
import { useDebounced } from "@/libs/hooks/useDebounced";
import { useRegisterQuery } from "@/libs/hooks/useRegisterQuery";
import {
  Box,
  Button,
  FilterField,
  Heading,
  Input,
  Label,
  LoadingState,
  Select,
  Stack,
  Text,
} from "@medmate/ui";
import { EmptyState } from "@/components/molecules/EmptyState";
import { IconCredit, IconEdit, IconHistory, IconReceipt } from "@/components/atoms/Icon";

const emptyDraft: HospitalDraft = { name: "", phone: "", contactName: "" };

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

  return (
    <Stack gap={3}>
      <Stack direction="row" align="end" wrap className="gap-3">
        <FilterField label="Search" className="w-[260px]">
          <Input
            aria-label="Search hospitals"
            placeholder="Name, phone, or contact"
            value={register.q}
            onChange={(event) => register.setQuery({ q: event.target.value })}
          />
        </FilterField>
        {canCreate ? (
          <Button type="button" onClick={() => setEditing("new")}>
            Add hospital
          </Button>
        ) : null}
      </Stack>
      {list.isError ? (
        <Text className="text-[12.5px] font-bold text-rose" role="alert">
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
        <Box className="overflow-x-auto rounded-md border border-line bg-paper">
          <table className="w-full border-separate border-spacing-0 text-[13px]">
            <thead>
              <tr>
                {["Hospital", "Phone", "Contact", "Outstanding", "Actions"].map((heading) => (
                  <th
                    key={heading}
                    className={`border-b border-line px-3.5 py-2.5 text-xs font-bold tracking-[0.07em] text-muted uppercase ${heading === "Outstanding" || heading === "Actions" ? "text-right" : "text-left"}`}
                  >
                    {heading}
                  </th>
                ))}
              </tr>
            </thead>
            <tbody>
              {rows.map((row) => (
                <tr key={row.id}>
                  <td className="border-t border-line px-3.5 py-2.5 font-semibold">{row.name}</td>
                  <td className="border-t border-line px-3.5 py-2.5">{row.phone}</td>
                  <td className="border-t border-line px-3.5 py-2.5">{row.contactName}</td>
                  <td className="border-t border-line px-3.5 py-2.5 text-right whitespace-nowrap tabular-nums">
                    ₹{row.outstanding}
                  </td>
                  <td className="border-t border-line px-3.5 py-2.5 text-right">
                    <Stack direction="row" gap={1} justify="end">
                      <Button
                        type="button"
                        size="sm"
                        variant="ghost"
                        aria-label={`History for ${row.name}`}
                        onClick={() =>
                          navigate(`/hospital-sales?q=${encodeURIComponent(row.phone)}`)
                        }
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
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </Box>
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
      ? { name: hospital.name, phone: hospital.phone, contactName: hospital.contactName }
      : emptyDraft,
  );

  const problem = hospitalDraftProblem(draft);

  async function submit() {
    const saved = await dispatch(
      saveHospitalRequest({
        id: hospital?.id,
        body: { ...draft, phone: nationalPhoneDigits(draft.phone) },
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
          <Field
            label="Phone"
            value={draft.phone}
            onChange={(phone) => setDraft({ ...draft, phone: nationalPhoneDigits(phone) })}
          />
          <Field
            label="Person of contact"
            value={draft.contactName}
            onChange={(contactName) => setDraft({ ...draft, contactName })}
          />
          {problem ? (
            <Text className="text-[12.5px] font-bold text-rose" role="alert">
              {problem}
            </Text>
          ) : null}
          {save.isError ? (
            <Text className="text-[12.5px] font-bold text-rose" role="alert">
              {problemMessage(save.error, "Could not save this hospital")}
            </Text>
          ) : null}
          <Stack direction="row" justify="end" gap={2}>
            <Button type="button" variant="secondary" onClick={onClose}>
              Cancel
            </Button>
            <Button
              type="button"
              disabled={save.isLoading || Boolean(problem)}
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

  useEffect(() => {
    void dispatch(readHospitalDetail(id));
  }, [dispatch, id]);

  const hospital = detail.data?.hospital;
  const outstanding = Number(hospital?.outstanding);
  const paid = Number(amount);
  const over = Number.isFinite(paid) && Number.isFinite(outstanding) && paid > outstanding;

  async function settle() {
    const saved = await dispatch(repayHospitalRequest({ id, amount, mode, note }));
    if (repayHospitalRequest.fulfilled.match(saved)) {
      setAmount("");
      setNote("");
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
          <Text className="text-[12.5px] text-muted">
            {hospital ? `${hospital.phone} · ${hospital.contactName}` : "Loading"}
          </Text>
          <Text className="font-bold">Outstanding ₹{hospital?.outstanding ?? "0.00"}</Text>
        </Stack>
        <Box className="min-h-0 flex-1 overflow-y-auto p-5">
          {detail.isLoading ? <LoadingState label="Loading ledger" /> : null}
          <Stack gap={2}>
            {(detail.data?.transactions ?? []).map((txn) => (
              <Stack key={`${txn.kind}-${txn.number}`} direction="row" justify="between">
                <Text className="text-[13px]">
                  {txn.kind === "sale" ? "Sale" : txn.kind === "return" ? "Return" : "Payment"}{" "}
                  {txn.number}
                  {txn.note ? ` · ${txn.note}` : ""}
                </Text>
                <Text className="text-[13px] font-bold tabular-nums">₹{txn.amount}</Text>
              </Stack>
            ))}
          </Stack>
          {canUpdate && hospital ? (
            <Stack gap={2} className="mt-4 border-t border-line pt-4">
              <Heading level={3} className="text-[14px]">
                Settle payment
              </Heading>
              <Field label="Amount" value={amount} onChange={setAmount} />
              {over ? (
                <Text className="text-[12.5px] font-bold text-rose" role="alert">
                  Amount is more than outstanding
                </Text>
              ) : null}
              <Label>
                Mode
                <Select
                  aria-label="Payment mode"
                  value={mode}
                  onChange={(event) => setMode(event.target.value as "cash" | "upi" | "card")}
                >
                  <option value="cash">Cash</option>
                  <option value="upi">UPI</option>
                  <option value="card">Card</option>
                </Select>
              </Label>
              <Field label="Note" value={note} onChange={setNote} />
              {save.isError ? (
                <Text className="text-[12.5px] font-bold text-rose" role="alert">
                  {problemMessage(save.error, "Could not record this payment")}
                </Text>
              ) : null}
              <Button
                type="button"
                disabled={save.isLoading || !(paid > 0) || over}
                onClick={() => void settle()}
              >
                Record payment
              </Button>
            </Stack>
          ) : null}
        </Box>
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
    <Label>
      {label}
      <Input aria-label={label} value={value} onChange={(event) => onChange(event.target.value)} />
    </Label>
  );
}
