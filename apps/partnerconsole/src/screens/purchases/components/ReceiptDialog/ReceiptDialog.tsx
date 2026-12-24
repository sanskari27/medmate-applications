import { useState } from "react";
import { Link } from "react-router-dom";
import { Box, Button, Heading, Stack, Text } from "@medmate/ui";
import { LabelsDialog } from "@/components/organisms/LabelsDialog";
import { displayDate } from "@/libs/utils/dateUtils";
import {
  canReturn,
  discountLabel,
  formatWhen,
  inr2,
  type PurchaseDocument,
  typeLabel,
} from "@/libs/utils/purchasesUtils/model";

export function ReceiptDialog({
  document,
  canCreateReturn,
  onClose,
  onCreateReturn,
}: {
  document: PurchaseDocument;
  canCreateReturn: boolean;
  onClose: () => void;
  onCreateReturn: () => void;
}) {
  const showReturn = document.type === "purchase" && canCreateReturn && canReturn(document);
  const [labelling, setLabelling] = useState(false);

  if (labelling) {
    return <LabelsDialog items={receivedLabels(document)} onClose={() => setLabelling(false)} />;
  }
  return (
    <Box className="fixed inset-0 z-40 grid place-items-center bg-black/40 p-4" onClick={onClose}>
      <Box
        role="dialog"
        aria-label={`${document.id} receipt`}
        className="max-h-[90vh] w-full max-w-[800px] overflow-y-auto rounded-md border border-line bg-paper p-5 shadow-sm"
        onClick={(event) => event.stopPropagation()}
      >
        <Stack direction="row" align="center" className="mb-3 justify-between">
          <Heading level={3}>
            {document.id} · {document.distributorName}
          </Heading>
          <Stack direction="row" align="center" gap={2}>
            {document.type === "purchase" ? (
              <Button
                type="button"
                size="sm"
                variant="secondary"
                onClick={() => setLabelling(true)}
              >
                Print labels
              </Button>
            ) : null}
            {showReturn ? (
              <Button type="button" size="sm" onClick={onCreateReturn}>
                Create return
              </Button>
            ) : null}
            <Button type="button" variant="ghost" size="sm" aria-label="Close" onClick={onClose}>
              Close
            </Button>
          </Stack>
        </Stack>
        <Text className="mb-3 text-13 text-muted">
          {typeLabel(document.type)} · Invoice {document.invoiceNo} ·{" "}
          {displayDate(document.invoiceDate)} · Entered {formatWhen(document.recordedAt)}
        </Text>
        {document.type === "return" && document.reason ? (
          <Text className="mb-3 text-13">Reason · {document.reason}</Text>
        ) : null}
        <Box className="overflow-x-auto">
          <table className="w-full border-separate border-spacing-0 text-13">
            <thead>
              <tr>
                {[
                  "Item",
                  "Batch",
                  "Exp",
                  "Qty",
                  "Free",
                  "Rate",
                  "Disc",
                  "MRP",
                  "GST",
                  "Amount",
                  ...(document.type === "return" ? ["Reason"] : []),
                ].map((heading) => (
                  <th
                    key={heading}
                    className="bg-wash-2 px-2 py-2 text-left text-xs font-bold text-muted uppercase"
                  >
                    {heading}
                  </th>
                ))}
              </tr>
            </thead>
            <tbody>
              {document.lines.map((line) => (
                <tr key={line.position}>
                  <td className="border-t border-line px-2 py-2 font-bold">
                    <Button variant="link" asChild>
                      <Link to={`/inventory?q=${encodeURIComponent(line.productId || line.name)}`}>
                        {line.name}
                      </Link>
                    </Button>
                  </td>
                  <td className="border-t border-line px-2 py-2">{line.batchNo}</td>
                  <td className="border-t border-line px-2 py-2">{line.expiry}</td>
                  <td className="border-t border-line px-2 py-2">{line.qty}</td>
                  <td className="border-t border-line px-2 py-2">{line.freeQty || "—"}</td>
                  <td className="border-t border-line px-2 py-2 text-right whitespace-nowrap tabular-nums">
                    {inr2(line.rate)}
                  </td>
                  <td className="border-t border-line px-2 py-2">{discountLabel(line.discount)}</td>
                  <td className="border-t border-line px-2 py-2 text-right whitespace-nowrap tabular-nums">
                    {inr2(line.mrp)}
                  </td>
                  <td className="border-t border-line px-2 py-2">{line.gst}%</td>
                  <td className="border-t border-line px-2 py-2 text-right font-bold whitespace-nowrap tabular-nums">
                    {inr2(line.amount)}
                  </td>
                  {document.type === "return" ? (
                    <td className="border-t border-line px-2 py-2">{line.reason || "—"}</td>
                  ) : null}
                </tr>
              ))}
            </tbody>
          </table>
        </Box>
        <Text className="mt-3 text-13 text-muted tabular-nums">
          Taxable {inr2(document.taxable)} · {document.interstate ? "IGST" : "CGST + SGST"}{" "}
          {inr2(document.gst)}
        </Text>
        <Text className="mt-1 font-bold whitespace-nowrap tabular-nums">
          Bill total ({document.units} units stocked) {inr2(document.total)}
        </Text>
      </Box>
    </Box>
  );
}

/** One label for each pack kept. Batches of one product share a row. */
function receivedLabels(document: PurchaseDocument) {
  const items = new Map<string, { productId: string; name: string; copies: number }>();
  for (const line of document.lines) {
    const kept = line.qty + line.freeQty - line.returnedQty - line.returnedFree;
    const key = line.productId || line.name;
    const item = items.get(key) ?? { productId: line.productId, name: line.name, copies: 0 };
    items.set(key, { ...item, copies: item.copies + kept });
  }
  return [...items.values()];
}
