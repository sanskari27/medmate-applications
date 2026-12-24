import { useState } from "react";
import { Button } from "@medmate/ui";
import { FilterTabs, SearchField } from "@/components/molecules/Filters";
import { ListTable, Page, paymentColumns } from "@/components/organisms";
import { useAction } from "@/libs/hooks/useAction";
import { useListView } from "@/libs/hooks/useListView";
import { useLoad } from "@/libs/hooks/useLoad";
import { downloadCsv } from "@/libs/utils/downloadCsv";
import { PAYMENT_TABS } from "@/libs/utils/payouts/model";
import { payoutsService } from "@/services/payouts";
import { useAppDispatch, useAppSelector } from "@/store";
import { fetchPayments, selectPayments } from "@/store/slices/payouts";

const PAGE_SIZE = 25;

export function PaymentsPage() {
  const dispatch = useAppDispatch();
  const list = useAppSelector(selectPayments);
  const view = useListView({ status: "", pharmacyId: "" }, ["status"]);
  // A reference can hold a phone number, so it stays out of the page address.
  const [reference, setReference] = useState("");
  const filters = { ...view.filters, reference };
  const query = { ...filters, page: view.page, size: PAGE_SIZE };
  const reload = useLoad(() => dispatch(fetchPayments(query)), query);
  const csv = useAction("Could not export the payments");

  function exportList() {
    void csv.run(async () => {
      downloadCsv("pharmacy-payments.csv", await payoutsService.paymentsCsv(filters));
    });
  }

  return (
    <Page
      title="Pharmacy payments"
      sub={
        view.filters.pharmacyId
          ? "Only the payments of one pharmacy are shown, the newest first."
          : "Every payment to a pharmacy, the newest first."
      }
      error={csv.error}
      actions={
        <Button type="button" variant="line" disabled={csv.busy} onClick={exportList}>
          Export CSV
        </Button>
      }
    >
      <ListTable
        noun={["payment", "payments"]}
        state={list}
        arg={query}
        rows={(data) => data.rows}
        total={(data) => data.total}
        size={PAGE_SIZE}
        view={{
          page: view.page,
          setPage: view.setPage,
          changed: view.changed || reference !== "",
          clear: () => {
            setReference("");
            view.clear();
          },
        }}
        columns={paymentColumns}
        rowKey={(row) => row.id}
        rowTo={(row) => `/payouts/payments/${row.id}`}
        failed="Could not load payments"
        empty={{ title: "No payment here", body: "Prepare payments on the page Payouts." }}
        onRefresh={reload}
        tabs={
          <FilterTabs
            label="State"
            value={view.filters.status}
            options={PAYMENT_TABS}
            onChange={(status) => view.set({ status })}
          />
        }
        filters={
          <SearchField
            label="Search by reference"
            hint="Any part of the reference of the bank"
            value={reference}
            onSearch={(value) => {
              setReference(value);
              view.setPage(1);
            }}
          />
        }
      />
    </Page>
  );
}
