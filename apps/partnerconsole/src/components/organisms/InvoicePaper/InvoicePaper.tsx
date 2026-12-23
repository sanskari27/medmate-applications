import { useState, type ReactNode } from "react";
import { useStoredImage } from "@/libs/utils/storedImage";
import { Box, Heading, Stack, Text } from "@medmate/ui";
import { displayPhone } from "@/libs/utils/phoneUtils";
import { cn } from "@/libs/utils/className";
import {
  FOOTER_NOTE,
  SAMPLE_CUSTOMER,
  SAMPLE_LINES,
  computeInvoice,
  formatInr,
  formatInr2,
  formatWhen,
  invoiceLineNet,
  sampleNumber,
  type InvoiceLine,
  type TaxLine,
} from "@/libs/utils/invoiceSettingsUtils/invoice";
import type { InvoicePharmacy, InvoiceTemplate } from "@/libs/utils/invoiceSettingsUtils/model";

const pageSheet = "flex w-[210mm] min-h-[297mm] flex-col overflow-hidden bg-paper text-13 text-ink";

const paperClass: Record<InvoiceTemplate, string> = {
  classic: cn(pageSheet, "rounded-md border border-line"),
  modern: cn(pageSheet, "rounded-md border border-line"),
  minimal: cn(pageSheet, "rounded-md border border-[#e4e4e4]"),
  thermal: "mx-auto w-[80mm] bg-paper px-3 py-4 text-center text-xs text-ink",
};

export type InvoicePaperProps = {
  template: InvoiceTemplate;
  accent: string;
  title: string;
  prefix: string;
  signatory: string;
  bankLine: string;
  showBank: boolean;
  terms: string;
  showLogo: boolean;
  showStamp: boolean;
  logoUrl: string | null;
  stampUrl: string | null;
  pharmacy: InvoicePharmacy;
  bill?: InvoiceSale | null;
  className?: string;
};

export type InvoiceSale = {
  number: string;
  soldAt: number;
  patientName: string;
  patientPhone: string;
  prescribedBy: string | null;
  tender?: string | null;
  billedBy?: string | null;
  buyerGstin?: string | null;
  /** The buyer is in another state, so the tax is IGST. */
  interstate?: boolean;
  billDiscount?: number;
  charges?: number;
  payable?: number;
  lines: InvoiceLine[];
};

type PaperSale = {
  lines: InvoiceLine[];
  number: string;
  soldAt: number;
  patientName: string;
  phone: string;
  doctor: string;
  address: string | null;
  payment: string;
  who: string;
  billDiscount: number;
  charges: number;
  payable?: number;
};

function paymentLabel(mode: string | null | undefined) {
  if (mode === "udhaar") return "Udhaar";
  if (mode === "upi") return "UPI";
  if (mode === "card") return "Card";
  if (mode === "cod") return "Cash on delivery";
  return "Cash";
}

function paperSale(props: InvoicePaperProps, fallbackSoldAt: number): PaperSale {
  if (!props.bill) {
    return {
      lines: SAMPLE_LINES,
      number: sampleNumber(props.prefix),
      soldAt: fallbackSoldAt,
      patientName: SAMPLE_CUSTOMER.name,
      phone: SAMPLE_CUSTOMER.phone,
      doctor: SAMPLE_CUSTOMER.doctor,
      address: SAMPLE_CUSTOMER.address,
      payment: "UPI",
      who: "Preview",
      billDiscount: 0,
      charges: 0,
    };
  }
  return {
    lines: props.bill.lines,
    number: props.bill.number,
    soldAt: props.bill.soldAt,
    patientName: props.bill.patientName,
    phone: props.bill.patientPhone,
    doctor: props.bill.prescribedBy ?? "—",
    address: null,
    payment: paymentLabel(props.bill.tender),
    who: props.bill.patientName,
    billDiscount: props.bill.billDiscount ?? 0,
    charges: props.bill.charges ?? 0,
    payable: props.bill.payable,
  };
}

export function InvoicePaper(props: InvoicePaperProps) {
  const [soldAt] = useState(() => Date.now());
  if (props.template === "thermal") return <ThermalBill {...props} soldAt={soldAt} />;
  return <PageBill {...props} soldAt={soldAt} />;
}

function PageBill({ soldAt, ...props }: InvoicePaperProps & { soldAt: number }) {
  const sale = paperSale(props, soldAt);
  const totals = invoiceTotals(sale);
  const logo = props.showLogo && props.logoUrl ? props.logoUrl : null;
  const stamp = props.showStamp && props.stampUrl ? props.stampUrl : null;
  const modern = props.template === "modern";
  const minimal = props.template === "minimal";
  return (
    <Box data-template={props.template} className={cn(paperClass[props.template], props.className)}>
      <Stack
        direction="row"
        justify="between"
        align="start"
        gap={4}
        className={cn("px-4 py-3", modern ? "text-white" : "border-b-2")}
        style={
          modern
            ? { background: props.accent }
            : {
                borderBottomColor: minimal ? "#dddddd" : props.accent,
                borderBottomWidth: minimal ? 1 : 2,
              }
        }
      >
        <Stack direction="row" gap={3}>
          {logo ? <SafeImg src={logo} alt="logo" className="h-14 w-14 object-contain" /> : null}
          <Stack gap={1}>
            <Heading level={3} className={cn("text-xl", modern ? "text-white" : "text-dark")}>
              {props.pharmacy.name}
            </Heading>
            <Text variant="caption" className={modern ? "text-white/80" : undefined}>
              {props.pharmacy.address}
            </Text>
            <Text variant="caption" className={modern ? "text-white/80" : undefined}>
              Ph: {displayPhone(props.pharmacy.phone)} · {props.pharmacy.email}
            </Text>
            <Text variant="caption" className={modern ? "text-white/80" : undefined}>
              <Text as="span" variant="caption" className={cn("font-bold", modern && "text-white")}>
                GSTIN:
              </Text>{" "}
              {props.pharmacy.gstin}{" "}
              <Text as="span" variant="caption" className={cn("font-bold", modern && "text-white")}>
                D.L. No:
              </Text>{" "}
              {props.pharmacy.drugLicenceNo}
            </Text>
          </Stack>
        </Stack>
        <Stack align="end" gap={1}>
          <Heading
            level={4}
            className={cn("text-base tracking-[0.05em]", modern && "text-white")}
            style={{ color: modern ? "#ffffff" : minimal ? undefined : props.accent }}
          >
            {props.title}
          </Heading>
          <Text
            as="span"
            variant="caption"
            className={cn("text-right font-bold", modern ? "text-white" : "text-ink")}
          >
            {sale.number}
          </Text>
          <Text variant="caption" className={cn("text-right", modern && "text-white/80")}>
            {formatWhen(sale.soldAt)}
          </Text>
          <Text variant="caption" className={cn("text-right", modern && "text-white/80")}>
            Counter sale
          </Text>
        </Stack>
      </Stack>
      <Box className="flex flex-1 flex-col px-4 py-4">
        <Box className="mb-3 grid grid-cols-1 gap-2 border-b border-[#e4e4e4] pb-3 sm:grid-cols-2">
          <Meta label="Billed to:">{sale.patientName}</Meta>
          <Meta label="Payment:">{sale.payment}</Meta>
          <Meta label="Phone:">{displayPhone(sale.phone)}</Meta>
          <Meta label="Prescribed by:">{sale.doctor}</Meta>
          {props.bill?.buyerGstin ? (
            <Meta label="Buyer GSTIN:">{props.bill.buyerGstin}</Meta>
          ) : null}
          {sale.address ? (
            <Text as="span" className="sm:col-span-2">
              <Text as="span" variant="caption" className="font-bold">
                Address:{" "}
              </Text>
              {sale.address}
            </Text>
          ) : null}
        </Box>
        <table className="w-full border-collapse text-xs">
          <thead>
            <tr>
              {["#", "Item", "HSN", "Batch", "Exp", "Qty", "MRP", "Rate", "GST%", "Amount"].map(
                (label) => (
                  <th
                    key={label}
                    className={cn(
                      "border-b border-[#e4e4e4] px-[9px] py-[7px] text-left text-xs font-bold tracking-[0.03em] uppercase",
                      minimal ? "bg-transparent" : "bg-wash",
                      ["Qty", "MRP", "Rate", "GST%", "Amount"].includes(label) && "text-right",
                    )}
                  >
                    {label}
                  </th>
                ),
              )}
            </tr>
          </thead>
          <tbody>
            {sale.lines.map((item, index) => (
              <LineRow key={`${item.name}-${index}`} item={item} index={index} />
            ))}
          </tbody>
        </table>
        <Box className="mt-auto border-t border-[#e4e4e4] pt-3">
          <Stack align="end">
            <table className="w-72 border-collapse text-xs">
              <tbody>
                <MoneyRow label="Gross (incl. GST)" value={formatInr2(totals.gross)} />
                {totals.discount > 0 ? (
                  <MoneyRow label="Discount" value={formatInr2(totals.discount)} />
                ) : null}
                <MoneyRow label="Taxable value" value={formatInr2(totals.taxable)} />
                {totals.lines.map((line) => (
                  <TaxRow key={line.gst} line={line} interstate={props.bill?.interstate} />
                ))}
                {totals.charges !== 0 ? (
                  <MoneyRow label="Delivery and fees" value={formatInr2(totals.charges)} />
                ) : null}
                <MoneyRow
                  label="Amount payable"
                  value={payableText(totals)}
                  strong
                  color={minimal ? undefined : props.accent}
                />
              </tbody>
            </table>
          </Stack>
        </Box>
        <Stack
          direction="row"
          justify="between"
          align="end"
          gap={4}
          className="mt-4 border-t border-[#e4e4e4] pt-4"
        >
          <Stack gap={1} className="max-w-[56%]">
            {totals.savings > 0 ? (
              <Text as="span">
                <Text as="span" className="font-bold text-dark">
                  You saved {formatInr(totals.savings)}
                </Text>{" "}
                on MRP.
              </Text>
            ) : null}
            {props.terms ? <Text variant="caption">{props.terms}</Text> : null}
            {props.showBank && props.bankLine ? (
              <Text variant="caption">{props.bankLine}</Text>
            ) : null}
            <Text variant="caption">{FOOTER_NOTE}</Text>
          </Stack>
          <Stack align="end" gap={1}>
            <Text as="span">
              For{" "}
              <Text as="span" className="font-bold">
                {props.pharmacy.name}
              </Text>
            </Text>
            {stamp ? <SafeImg src={stamp} alt="" className="h-10 w-auto" /> : null}
            <Text variant="caption">{signerName(props)}</Text>
          </Stack>
        </Stack>
      </Box>
    </Box>
  );
}

function ThermalBill({ soldAt, ...props }: InvoicePaperProps & { soldAt: number }) {
  const sale = paperSale(props, soldAt);
  const totals = invoiceTotals(sale);
  const logo = props.showLogo && props.logoUrl ? props.logoUrl : null;
  const stamp = props.showStamp && props.stampUrl ? props.stampUrl : null;
  return (
    <Stack data-template="thermal" gap={1} className={cn(paperClass.thermal, props.className)}>
      {logo ? <SafeImg src={logo} alt="logo" className="mx-auto h-10 w-auto" /> : null}
      <Heading level={4}>{props.pharmacy.name}</Heading>
      <Text variant="caption">{props.pharmacy.address}</Text>
      <Text variant="caption">Ph {displayPhone(props.pharmacy.phone)}</Text>
      <Text variant="caption">
        GSTIN {props.pharmacy.gstin} · DL {props.pharmacy.drugLicenceNo}
      </Text>
      <Text as="span" className="py-1 font-extrabold">
        {props.title}
      </Text>
      <Stack direction="row" justify="between">
        <Text as="span">{sale.number}</Text>
        <Text as="span">{formatWhen(sale.soldAt)}</Text>
      </Stack>
      <Stack direction="row" justify="between">
        <Text as="span">{sale.who}</Text>
        <Text as="span">{sale.payment}</Text>
      </Stack>
      {props.bill?.buyerGstin ? (
        <Text variant="caption">Buyer GSTIN {props.bill.buyerGstin}</Text>
      ) : null}
      <Box className="my-1 h-px w-full border-t border-dashed border-line" />
      {sale.lines.map((item, index) => (
        <Stack key={`${item.name}-${index}`} gap={0} className="py-1 text-left">
          <Text as="span" className="font-bold">
            {index + 1}. {item.name}{" "}
            <Text as="span" variant="caption">
              · HSN {item.hsn || "—"} · B:{item.batchNo}
            </Text>
          </Text>
          <Stack direction="row" justify="between">
            <Text as="span">
              {qtyText(item)} × {formatInr2(item.price)}
            </Text>
            <Text as="span">{formatInr2(invoiceLineNet(item))}</Text>
          </Stack>
        </Stack>
      ))}
      <Box className="my-1 h-px w-full border-t border-dashed border-line" />
      {totals.discount > 0 ? (
        <Stack direction="row" justify="between">
          <Text as="span">Discount</Text>
          <Text as="span">{formatInr2(totals.discount)}</Text>
        </Stack>
      ) : null}
      <Stack direction="row" justify="between">
        <Text as="span">Taxable</Text>
        <Text as="span">{formatInr2(totals.taxable)}</Text>
      </Stack>
      {totals.lines.map((line) => (
        <Stack key={line.gst} direction="row" justify="between">
          <Text as="span">{`${props.bill?.interstate ? "IGST" : "GST"} ${line.gst}%`}</Text>
          <Text as="span">{formatInr2(line.cgst + line.sgst)}</Text>
        </Stack>
      ))}
      {totals.charges !== 0 ? (
        <Stack direction="row" justify="between">
          <Text as="span">Delivery and fees</Text>
          <Text as="span">{formatInr2(totals.charges)}</Text>
        </Stack>
      ) : null}
      <Stack direction="row" justify="between" className="font-extrabold">
        <Text as="span" className="font-extrabold" style={{ color: props.accent }}>
          TOTAL
        </Text>
        <Text as="span" className="font-extrabold" style={{ color: props.accent }}>
          {payableText(totals)}
        </Text>
      </Stack>
      {totals.savings > 0 ? (
        <Text variant="caption">You saved {formatInr(totals.savings)} on MRP</Text>
      ) : null}
      {props.terms ? <Text variant="caption">{props.terms}</Text> : null}
      {props.showBank && props.bankLine ? <Text variant="caption">{props.bankLine}</Text> : null}
      <Text variant="caption">{FOOTER_NOTE}</Text>
      {stamp ? <SafeImg src={stamp} alt="" className="mx-auto h-10 w-auto" /> : null}
      <Text variant="caption">{signerName(props)}</Text>
    </Stack>
  );
}

function signerName(props: InvoicePaperProps) {
  const billed = props.bill?.billedBy?.trim();
  if (billed) return billed;
  const pharmacist = props.pharmacy.pharmacistName?.trim() ?? "";
  if (pharmacist) return pharmacist;
  return props.signatory;
}

function invoiceTotals(sale: PaperSale) {
  return computeInvoice(sale.lines, sale.billDiscount, {
    charges: sale.charges,
    payable: sale.payable,
  });
}

function qtyText(item: InvoiceLine) {
  const loose = item.looseQty ?? 0;
  return loose > 0 ? `${item.qty} + ${loose}` : String(item.qty);
}

function payableText(totals: ReturnType<typeof computeInvoice>) {
  return totals.exact ? formatInr2(totals.payable) : formatInr(totals.payable);
}

function LineRow({ item, index }: { item: InvoiceLine; index: number }) {
  return (
    <tr>
      <Cell>{index + 1}</Cell>
      <Cell>
        <b className="font-bold">{item.name}</b>
      </Cell>
      <Cell>{item.hsn || "—"}</Cell>
      <Cell>{item.batchNo}</Cell>
      <Cell>{item.expiry}</Cell>
      <Cell align="right">{qtyText(item)}</Cell>
      <Cell align="right">{formatInr2(item.mrp)}</Cell>
      <Cell align="right">{formatInr2(item.price)}</Cell>
      <Cell align="right">{item.gst}%</Cell>
      <Cell align="right">{formatInr2(invoiceLineNet(item))}</Cell>
    </tr>
  );
}

function Cell({ children, align = "left" }: { children: ReactNode; align?: "left" | "right" }) {
  return (
    <td
      className={cn(
        "border-b border-[#e4e4e4] px-[9px] py-[7px]",
        align === "right" && "text-right",
      )}
    >
      {children}
    </td>
  );
}

function Meta({ label, children }: { label: string; children: string }) {
  return (
    <Text as="span">
      <Text as="span" variant="caption" className="font-bold">
        {label}{" "}
      </Text>
      <Text as="span" className="font-bold">
        {children}
      </Text>
    </Text>
  );
}

function MoneyRow({
  label,
  value,
  strong,
  color,
}: {
  label: string;
  value: string;
  strong?: boolean;
  color?: string;
}) {
  return (
    <tr className={strong ? "border-t-2 border-[#e4e4e4] font-extrabold text-dark" : undefined}>
      <td
        className={cn("py-1.5", !strong && "border-b border-[#e4e4e4]", strong && "font-extrabold")}
        style={color ? { color } : undefined}
      >
        {label}
      </td>
      <td
        className={cn(
          "py-1.5 text-right",
          !strong && "border-b border-[#e4e4e4]",
          strong && "font-extrabold",
        )}
        style={color ? { color } : undefined}
      >
        {value}
      </td>
    </tr>
  );
}

function TaxRow({ line, interstate }: { line: TaxLine; interstate?: boolean }) {
  return (
    <MoneyRow
      label={interstate ? `IGST ${line.gst}%` : `CGST ${line.gst / 2}% + SGST ${line.gst / 2}%`}
      value={formatInr2(line.cgst + line.sgst)}
    />
  );
}

function SafeImg({ src, alt, className }: { src: string; alt: string; className?: string }) {
  const resolved = useStoredImage(src);
  const [ok, setOk] = useState(true);
  if (!resolved || !ok) return null;
  return <img src={resolved} alt={alt} className={className} onError={() => setOk(false)} />;
}
