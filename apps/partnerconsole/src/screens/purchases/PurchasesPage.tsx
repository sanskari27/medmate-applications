import { useEffect, useRef, useState, type ChangeEvent } from "react";
import { Link, useNavigate, useParams } from "react-router-dom";
import {
  Box,
  Button,
  CardLine,
  DateFields,
  FilterField,
  FitText,
  Input,
  Stack,
  Text,
} from "@medmate/ui";

import { PageBar } from "@/components/molecules/PageBar";
import { useDebounced } from "@/libs/hooks/useDebounced";
import { countLabel } from "@/libs/utils/countLabel";
import { displayDate } from "@/libs/utils/dateUtils";
import { useRegisterQuery } from "@/libs/hooks/useRegisterQuery";
import { asyncView } from "@/libs/types/asyncState";
import { actionError, problemMessage } from "@/libs/utils/problemMessage";
import { useAppDispatch, useAppSelector } from "@/store/hooks";
import { useAuthState } from "@/store/slices/auth";
import { PurchaseForm } from "./components/PurchaseForm";
import { ReceiptDialog } from "./components/ReceiptDialog";
import { ReturnDialog } from "./components/ReturnDialog";
import { draftFromCsv, parsePurchaseCsv } from "@/screens/purchases/model/csv";
import {
  inr,
  inr2,
  moneyTone,
  purchaseAccess,
  purchasePayload,
  type DraftLine,
  type PurchaseDraft,
  typeLabel,
} from "@/libs/utils/purchasesUtils/model";
import {
  createPurchaseRequest,
  createPurchaseReturn,
  loadPurchases,
  readPurchaseDetail,
  selectPurchaseDetail,
  selectPurchaseRows,
  selectPurchaseSave,
  selectPurchases,
  validateMedicinesRequest,
} from "@/store/slices/purchases";

export function PurchasesPage() {
  const { session } = useAuthState();
  const access = purchaseAccess(session?.account.pharmacyRole, session?.account.permissions);
  const params = useParams();
  const register = useRegisterQuery();
  const navigate = useNavigate();
  const dispatch = useAppDispatch();
  const needle = useDebounced(register.q.trim());
  const distributorId = register.get("distributorId") || undefined;
  const productId = register.get("productId") || undefined;
  const list = asyncView(useAppSelector(selectPurchases));
  const detail = asyncView(useAppSelector(selectPurchaseDetail));
  const saveState = asyncView(useAppSelector(selectPurchaseSave));
  const createState = saveState;
  const returnState = saveState;
  useEffect(() => {
    void dispatch(
      loadPurchases({
        page: register.page,
        size: 25,
        q: needle || undefined,
        from: register.from || undefined,
        to: register.to || undefined,
        distributorId,
        productId,
      }),
    );
  }, [dispatch, register.page, needle, register.from, register.to, distributorId, productId]);
  const held = useRef(list.data);
  if (list.data) held.current = list.data;
  const [form, setForm] = useState<PurchaseDraft | null>(null);
  const [issues, setIssues] = useState<string[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [opened, setOpened] = useState<string | null>(null);
  const [returnFor, setReturnFor] = useState<string | null>(null);
  const openedNew = useRef(false);
  const purchaseRows = useAppSelector(selectPurchaseRows);
  const shown = list.data ?? held.current;
  const documents = (list.data ? purchaseRows : shown?.purchases) ?? [];
  const stats = shown?.stats;
  const selectedId = params.id || register.get("id") || opened;
  useEffect(() => {
    if (!selectedId) return;
    void dispatch(readPurchaseDetail(selectedId));
  }, [dispatch, selectedId]);
  const selected =
    (detail.data?.purchase?.id === selectedId ? detail.data.purchase : null) ??
    documents.find((row) => row.id === selectedId) ??
    null;
  const returning = Boolean(selected && returnFor === selected.id);

  function openPurchase(id: string) {
    setOpened(id);
    register.setQuery({ id }, { keepPage: true });
  }

  function closeReceipt() {
    setReturnFor(null);
    setOpened(null);
    register.setQuery({ id: null }, { keepPage: true });
    if (params.id) navigate("/purchases");
  }

  useEffect(() => {
    if (register.get("new") === "1" && access.create && !openedNew.current) {
      openedNew.current = true;
      setForm({ distributorId: "", invoiceNo: "", invoiceDate: "", lines: [] });
    }
  }, [access.create, register]);

  async function save(draft: PurchaseDraft) {
    setError(null);
    const result = await dispatch(createPurchaseRequest(purchasePayload(draft)));
    const fault = actionError(result, "Could not save this purchase");
    if (fault) {
      setError(fault);
      return;
    }
    setForm(null);
    setIssues([]);
  }

  async function upload(text: string): Promise<DraftLine[] | null> {
    const parsed = parsePurchaseCsv(text);
    const ids = [...new Set(parsed.lines.map((line) => line.productId))];
    let data = {
      products: [] as { productId: string; name: string }[],
      missing: [] as string[],
      ambiguous: [] as string[],
    };
    if (ids.length > 0) {
      try {
        data = await dispatch(validateMedicinesRequest({ ids })).unwrap();
      } catch (error) {
        setIssues([problemMessage(error, "Could not check these products")]);
        return null;
      }
    }
    const known = new Map(data.products.map((product) => [product.productId, product.name]));
    const rejected = new Set([...data.missing, ...data.ambiguous]);
    const kept = parsed.lines.filter((line) => known.has(line.productId));
    const catalogIssues = parsed.lines
      .filter((line) => rejected.has(line.productId))
      .map((line) => `Row ${line.line}: Product was not found`);
    setIssues([
      ...parsed.issues.map((issue) => `Row ${issue.line}: ${issue.message}`),
      ...catalogIssues,
    ]);
    return kept.map((line) => draftFromCsv(line, known.get(line.productId) ?? line.productId));
  }

  if (!shown && list.isLoading)
    return <Text className="text-[13.5px] text-muted">Loading purchases</Text>;

  return (
    <Box className="mx-auto max-w-[1680px]">
      {list.isError ? (
        <Text className="mb-3 text-[12.5px] font-bold text-rose" role="alert">
          {problemMessage(list.error, "Could not load purchases")}
        </Text>
      ) : null}
      <Stack direction="row" align="end" wrap className="mb-4 gap-3">
        <DateFields
          from={register.from}
          to={register.to}
          onFrom={(value) => register.setQuery({ from: value })}
          onTo={(value) => register.setQuery({ to: value })}
        />
        <FilterField label="Search" className="w-[280px]">
          <Input
            aria-label="Search purchases"
            placeholder="Reference, invoice, distributor…"
            value={register.q}
            onChange={(event: ChangeEvent<HTMLInputElement>) =>
              register.setQuery({ q: event.target.value })
            }
          />
        </FilterField>
        <Box className="flex-1" />
        {access.create ? (
          <Button
            type="button"
            onClick={() => {
              setIssues([]);
              setForm({ distributorId: "", invoiceNo: "", invoiceDate: "", lines: [] });
            }}
          >
            New purchase entry
          </Button>
        ) : null}
      </Stack>
      {stats ? (
        <Box className="mb-4 grid min-w-0 grid-cols-[repeat(auto-fit,minmax(min(100%,168px),1fr))] gap-3">
          <Stat
            label="Purchases this month"
            value={inr2(stats.purchasesThisMonth)}
            hint={countLabel(stats.purchaseCount, "bill")}
          />
          <Stat
            label="Total outstanding payable"
            value={inr(stats.outstanding)}
            valueClass={moneyTone(stats.outstanding)}
          />
          <Stat
            label="Returns this month"
            value={inr2(stats.returnsThisMonth)}
            hint={countLabel(stats.returnCount, "return")}
          />
        </Box>
      ) : null}
      <Box className="overflow-x-auto">
        <table className="w-full border-separate border-spacing-0 text-[13.5px]">
          <thead>
            <tr>
              {[
                "Type",
                "Reference",
                "Distributor",
                "Invoice no.",
                "Date",
                "Items",
                "Taxable",
                "GST",
                "Total",
              ].map((heading) => (
                <th
                  key={heading}
                  className={`sticky top-0 z-[1] border-b border-line bg-wash-2 px-3.5 py-[11px] text-xs font-bold tracking-[0.07em] whitespace-nowrap text-muted uppercase ${["Items", "Taxable", "GST", "Total"].includes(heading) ? "text-right" : "text-left"}`}
                >
                  {heading}
                </th>
              ))}
            </tr>
          </thead>
          <tbody>
            {documents.map((row) => (
              <tr key={row.id}>
                <td className="border-t border-line px-3.5 py-[11px]">{typeLabel(row.type)}</td>
                <td className="border-t border-line px-3.5 py-[11px]">
                  <Button type="button" variant="link" onClick={() => openPurchase(row.id)}>
                    {row.id}
                  </Button>
                </td>
                <td className="border-t border-line px-3.5 py-[11px]">
                  <Button variant="link" asChild>
                    <Link to={`/distributors?q=${encodeURIComponent(row.distributorName)}`}>
                      {row.distributorName}
                    </Link>
                  </Button>
                </td>
                <td className="border-t border-line px-3.5 py-[11px]">{row.invoiceNo}</td>
                <td className="border-t border-line px-3.5 py-[11px]">
                  {displayDate(row.invoiceDate)}
                </td>
                <td className="border-t border-line px-3.5 py-[11px] text-right tabular-nums">
                  {row.lines.length}
                </td>
                <td className="border-t border-line px-3.5 py-[11px] text-right whitespace-nowrap tabular-nums">
                  {inr2(row.taxable)}
                </td>
                <td className="border-t border-line px-3.5 py-[11px] text-right whitespace-nowrap tabular-nums">
                  {inr2(row.gst)}
                </td>
                <td className="border-t border-line px-3.5 py-[11px] text-right font-bold whitespace-nowrap tabular-nums">
                  {inr(row.ledgerAmount)}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </Box>
      <PageBar
        page={shown?.page ?? register.page}
        size={shown?.size ?? 25}
        total={shown?.total ?? documents.length}
        onPage={(next) => register.setQuery({ page: next })}
      />
      {form ? (
        <PurchaseForm
          issues={issues}
          saving={createState.isLoading}
          error={error}
          onClose={() => setForm(null)}
          onImport={upload}
          onSave={(draft) => void save(draft)}
        />
      ) : null}
      {selected && !returning ? (
        <ReceiptDialog
          document={selected}
          canCreateReturn={access.returnBill}
          onClose={closeReceipt}
          onCreateReturn={() => {
            setError(null);
            setReturnFor(selected.id);
          }}
        />
      ) : null}
      {selected && returning ? (
        <ReturnDialog
          document={selected}
          saving={returnState.isLoading}
          error={error}
          onClose={() => {
            setError(null);
            setReturnFor(null);
          }}
          onReturn={async (lines) => {
            setError(null);
            const result = await dispatch(
              createPurchaseReturn({ id: selected.id, body: { lines } }),
            );
            const fault = actionError(result, "Could not save this return");
            if (fault) setError(fault);
            else closeReceipt();
          }}
        />
      ) : null}
    </Box>
  );
}

function Stat({
  label,
  value,
  hint,
  valueClass = "text-dark",
}: {
  label: string;
  value: string;
  hint?: string;
  valueClass?: string;
}) {
  return (
    <Box className="min-w-0 max-w-full overflow-hidden rounded-md border border-line bg-paper p-4">
      <CardLine className="text-[11px] font-bold text-muted uppercase">{label}</CardLine>
      <FitText className={`text-[22px] font-bold ${valueClass}`}>{value}</FitText>
      {hint ? <CardLine className="text-[12px] text-muted">{hint}</CardLine> : null}
    </Box>
  );
}
