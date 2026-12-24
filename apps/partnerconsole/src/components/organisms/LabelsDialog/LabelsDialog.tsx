import { useState } from "react";
import { Box, Button, Heading, Input, Modal, Text } from "@medmate/ui";
import { IconPrint } from "@/components/atoms/Icon";
import { countLabel } from "@/libs/utils/countLabel";
import {
  canPrintLabel,
  PrintedLabels,
  type LabelProduct,
} from "@/components/organisms/ProductDialog/ProductLabel";

// shortcut: every label is drawn in the page before it prints, split the job on the server for more
const MAX_LABELS = 500;

export function LabelsDialog({
  items,
  onClose,
}: {
  items: (LabelProduct & { copies: number })[];
  onClose: () => void;
}) {
  const [rows, setRows] = useState(() =>
    items.map(({ copies, ...product }) => ({ product, copies: String(copies) })),
  );
  const labels = rows
    .filter((row) => canPrintLabel(row.product.productId))
    .map((row) => ({ product: row.product, copies: Number(row.copies) }));
  const total = labels.reduce((sum, label) => sum + label.copies, 0);
  const tooMany = total > MAX_LABELS;

  return (
    <Modal label="Print labels" onClose={onClose} panelClassName="max-w-[620px]">
      <Box className="flex items-center justify-between border-b border-line px-5 py-4">
        <Heading level={3} className="text-base">
          Print labels
        </Heading>
        <Button type="button" variant="ghost" size="sm" onClick={onClose}>
          Close
        </Button>
      </Box>
      <Box className="overflow-y-auto px-5 py-2">
        {rows.length === 0 ? (
          <Text className="py-6 text-center text-13 text-muted">No products left to print.</Text>
        ) : null}
        {rows.map((row) => {
          const { productId, name } = row.product;
          return (
            <Box
              key={productId || name}
              className="flex items-center gap-3 border-b border-line py-2.5 last:border-b-0"
            >
              <Box className="min-w-0 flex-1">
                <Text className="text-13 font-semibold break-words">{name}</Text>
                <Text className="text-xs break-all text-muted">{productId || "No code"}</Text>
              </Box>
              {canPrintLabel(productId) ? (
                <Box className="w-20 shrink-0">
                  <Input
                    inputMode="numeric"
                    controlSize="sm"
                    className="text-right tabular-nums"
                    aria-label={`Copies of ${name}`}
                    value={row.copies}
                    onChange={(event) => {
                      const copies = event.target.value.replace(/\D/g, "");
                      setRows((current) =>
                        current.map((item) =>
                          item.product === row.product ? { ...item, copies } : item,
                        ),
                      );
                    }}
                  />
                </Box>
              ) : (
                <Text className="text-xs text-rose">Code cannot be printed</Text>
              )}
              <Button
                type="button"
                variant="ghost"
                size="sm"
                aria-label={`Remove ${name}`}
                onClick={() =>
                  setRows((current) => current.filter((item) => item.product !== row.product))
                }
              >
                Remove
              </Button>
            </Box>
          );
        })}
      </Box>
      <Box className="flex items-center justify-end gap-3 border-t border-line px-5 py-3.5">
        {tooMany ? (
          <Text role="alert" className="flex-1 text-13 text-rose">
            {total} labels is too many for one job. Print {MAX_LABELS} or fewer at a time.
          </Text>
        ) : null}
        <Button type="button" disabled={total === 0 || tooMany} onClick={() => window.print()}>
          <IconPrint size={15} /> Print {countLabel(total, "label")}
        </Button>
      </Box>
      <PrintedLabels labels={tooMany ? [] : labels} />
    </Modal>
  );
}
