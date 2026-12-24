import { memo } from "react";
import { createPortal } from "react-dom";
import { Box, Button, Text } from "@medmate/ui";
import { IconPrint } from "@/components/atoms/Icon";
import { code128Bars } from "@/libs/utils/barcodeUtils";

// No page size here: the label roll chosen in the printer settings decides it.
// Everything else leaves the page, or the hidden screen would feed blank labels.
const labelPrint = `
@media print {
  @page { margin: 0; }
  body > :not(.product-label-print) { display: none !important; }
}
`;

// shortcut: fits a 50 mm label with bars 2 dots wide at 203 dpi, print wider labels for longer codes
const MODULE_MM = 0.25;
const PRINTABLE_CODE = /^[\x20-\x7e]{1,13}$/;

export type LabelProduct = { productId: string; name: string };

export function canPrintLabel(productId: string) {
  return PRINTABLE_CODE.test(productId);
}

export function ProductLabel({ product }: { product: LabelProduct }) {
  if (!canPrintLabel(product.productId)) {
    return (
      <Text className="text-13 text-muted">
        Product code {product.productId} is too long or has characters a barcode cannot hold.
      </Text>
    );
  }
  return (
    <Box className="flex flex-wrap items-center justify-between gap-3">
      <Box className="rounded-sm border border-line bg-white">
        <LabelFace product={product} />
      </Box>
      <Button type="button" size="md" variant="secondary" onClick={() => window.print()}>
        <IconPrint size={15} /> Print label
      </Button>
      <PrintedLabels labels={[{ product, copies: 1 }]} />
    </Box>
  );
}

/** The labels on paper only, one to a sticker. window.print() prints them. */
export function PrintedLabels({ labels }: { labels: { product: LabelProduct; copies: number }[] }) {
  return createPortal(
    <Box className="product-label-print print-area hidden !static !p-0 print:block">
      <style>{labelPrint}</style>
      {labels.flatMap(({ product, copies }) =>
        Array.from({ length: copies }, (_, copy) => (
          <Box
            key={`${product.productId} ${copy}`}
            className="break-inside-avoid break-after-page last:break-after-auto"
          >
            <LabelFace product={product} />
          </Box>
        )),
      )}
    </Box>,
    document.body,
  );
}

const LabelFace = memo(function LabelFace({ product }: { product: LabelProduct }) {
  const bars = code128Bars(product.productId);
  const total = bars[0].total;
  return (
    <Box className="mx-auto w-[50mm] py-[1.5mm] text-center text-black">
      <svg
        role="img"
        aria-label={`Barcode ${product.productId}`}
        viewBox={`0 0 ${total} 44`}
        shapeRendering="crispEdges"
        className="mx-auto block"
        style={{ width: `${total * MODULE_MM}mm`, height: "11mm" }}
      >
        {bars.map((bar) => (
          <rect key={bar.x} x={bar.x} y="0" width={bar.width} height="44" fill="#000000" />
        ))}
      </svg>
      <Text className="text-[2.8mm] leading-[3.6mm] font-bold text-black">{product.productId}</Text>
      <Text className="line-clamp-2 px-[2mm] text-[2.6mm] leading-[3.2mm] font-bold break-words text-black">
        {product.name}
      </Text>
    </Box>
  );
});
