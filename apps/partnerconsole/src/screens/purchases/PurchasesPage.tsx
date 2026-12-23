import { useEffect, useRef, useState } from "react";
import { Link, useNavigate, useParams } from "react-router-dom";
import { Box, Button, DataTable, Text } from "@medmate/ui";

import {
  DateRangePicker,
  matchDateRange,
} from "@/components/molecules/DateRangePicker/DateRangePicker";
import { FilterBar, SearchField } from "@/components/molecules/FilterBar/FilterBar";
import { StatStrip } from "@/components/molecules/StatStrip/StatStrip";
import { PageBar } from "@/components/molecules/PageBar";
import { TonePill } from "@/components/molecules/TonePill/TonePill";
import { useDebounced } from "@/libs/hooks/useDebounced";
import { countLabel } from "@/libs/utils/countLabel";
import { displayDate, kolkataDay } from "@/libs/utils/dateUtils";
import { EXPENSE_PRESETS, expenseRange } from "@/libs/utils/expensesUtils/model";
import { useRegisterQuery } from "@/libs/hooks/useRegisterQuery";
import { asyncView } from "@/libs/types/asyncState";
import { actionError, problemMessage } from "@/libs/utils/problemMessage";
import { saveServerCsv } from "@/libs/utils/csvUtils/csv";
import { withQuery } from "@/services/http";
import { PageActions } from "@/components/organisms/PageChrome/PageActions";
import { usePageExport } from "@/components/organisms/PageChrome/PageChromeContext";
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
  const today = kolkataDay();
  const purchaseChoices = EXPENSE_PRESETS.map((item) =>
    item.key === "custom" ? item : { ...item, ...expenseRange(item.key, today) },
  );
  const period = register.get("period");
  const purchasePeriod =
    period === "custom"
      ? "custom"
      : period === "all"
        ? "all"
        : matchDateRange(register.from, register.to, purchaseChoices);
  const list = asyncView(useAppSelector(selectPurchases));
  const detail = asyncView(useAppSelector(selectPurchaseDetail));
  const saveState = asyncView(useAppSelector(selectPurchaseSave));
  const createState = saveState;
  const returnState = saveState;
  useEffect(() => {
    if (register.from || register.to) return;
    if (period === "custom" || period === "all") return;
    const range = expenseRange("this-month", today);
    register.setQuery({ from: range.from, to: range.to });
  }, [period, register, register.from, register.to, today]);
  useEffect(() => {
    if (!register.from && !register.to && period !== "all") return;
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
  }, [
    dispatch,
    period,
    register.page,
    needle,
    register.from,
    register.to,
    distributorId,
    productId,
  ]);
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
  usePageExport(
    selectedId
      ? null
      : {
          run: () =>
            saveServerCsv(
              "purchases.csv",
              withQuery("/pharmacy/purchases/export", {
                q: needle || undefined,
                from: register.from || undefined,
                to: register.to || undefined,
                distributorId,
                productId,
              }),
            ),
        },
  );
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

  if (
    !shown &&
    (list.isLoading ||
      (!register.from &&
        !register.to &&
        register.get("period") !== "all" &&
        register.get("period") !== "custom"))
  )
    return <Text className="text-sm text-muted">Loading purchases</Text>;

  return (
    <Box className="mx-auto max-w-[1680px]">
      {list.isError ? (
        <Text className="mb-3 text-13 font-bold text-rose" role="alert">
          {problemMessage(list.error, "Could not load purchases")}
        </Text>
      ) : null}
      {access.create ? (
        <PageActions>
          <Button
            type="button"
            onClick={() => {
              setIssues([]);
              setForm({ distributorId: "", invoiceNo: "", invoiceDate: "", lines: [] });
            }}
          >
            New purchase entry
          </Button>
        </PageActions>
      ) : null}
      {stats ? (
        <StatStrip
          items={[
            {
              label: "This calendar month purchases",
              value: inr2(stats.purchasesThisMonth),
              hint: countLabel(stats.purchaseCount, "bill"),
            },
            {
              label: "Total outstanding payable",
              value: inr(stats.outstanding),
              valueClass: moneyTone(stats.outstanding),
            },
            {
              label: "This calendar month returns",
              value: inr2(stats.returnsThisMonth),
              hint: countLabel(stats.returnCount, "return"),
            },
          ]}
        />
      ) : null}
      <FilterBar label="Purchase filters">
        <SearchField
          label="Search purchases"
          placeholder="Reference, invoice, distributor…"
          value={register.q}
          onChange={(value) => register.setQuery({ q: value })}
        />
        <DateRangePicker
          value={purchasePeriod}
          from={register.from}
          to={register.to}
          choices={purchaseChoices}
          onChoice={(next) => {
            if (next === "custom") {
              register.setQuery({ period: "custom" });
              return;
            }
            if (next === "all") {
              register.setQuery({ period: "all", from: null, to: null });
              return;
            }
            const range = expenseRange(next as (typeof EXPENSE_PRESETS)[number]["key"], today);
            register.setQuery({ period: null, from: range.from, to: range.to });
          }}
          onFrom={(value) => register.setQuery({ period: "custom", from: value })}
          onTo={(value) => register.setQuery({ period: "custom", to: value })}
        />
      </FilterBar>
      <DataTable
        rows={documents}
        rowKey={(row) => row.id}
        empty="No purchases yet."
        onRowActivate={(row) => openPurchase(row.id)}
        columns={[
          {
            key: "type",
            header: "Type",
            render: (row) => (
              <>
                <TonePill tone={row.type === "return" ? "rose" : "green"}>
                  {typeLabel(row.type)}
                </TonePill>
                {row.type === "return" && row.reason ? (
                  <Text className="mt-0.5 text-xs text-muted">{row.reason}</Text>
                ) : null}
              </>
            ),
          },
          {
            key: "id",
            header: "Reference",
            render: (row) => (
              <Button type="button" variant="link" onClick={() => openPurchase(row.id)}>
                {row.id}
              </Button>
            ),
          },
          {
            key: "distributor",
            header: "Distributor",
            render: (row) => (
              <Button variant="link" asChild>
                <Link to={`/distributors?q=${encodeURIComponent(row.distributorName)}`}>
                  {row.distributorName}
                </Link>
              </Button>
            ),
          },
          {
            key: "invoice",
            header: "Invoice no.",
            render: (row) => row.invoiceNo,
          },
          {
            key: "date",
            header: "Date",
            render: (row) => {
              const invoice = displayDate(row.invoiceDate);
              const recorded = row.recordedAt ? displayDate(row.recordedAt) : "";
              return (
                <>
                  {invoice}
                  {recorded && recorded !== invoice ? (
                    <Text className="text-xs text-muted">{recorded}</Text>
                  ) : null}
                </>
              );
            },
          },
          {
            key: "items",
            header: "Items",
            align: "right",
            cellClassName: "tabular-nums",
            render: (row) => (typeof row.units === "number" ? row.units : row.lines.length),
          },
          {
            key: "taxable",
            header: "Taxable",
            align: "right",
            cellClassName: "whitespace-nowrap tabular-nums",
            render: (row) => inr2(row.taxable),
          },
          {
            key: "gst",
            header: "GST",
            align: "right",
            cellClassName: "whitespace-nowrap tabular-nums",
            render: (row) => inr2(row.gst),
          },
          {
            key: "total",
            header: "Total",
            align: "right",
            cellClassName: "font-bold whitespace-nowrap tabular-nums",
            render: (row) => inr(row.ledgerAmount),
          },
        ]}
      />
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
          onReturn={async (payload, key) => {
            setError(null);
            const result = await dispatch(
              createPurchaseReturn({ id: selected.id, body: payload, key }),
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
