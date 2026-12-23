import { useDebounced } from "@/libs/hooks/useDebounced";
import { asyncView } from "@/libs/types/asyncState";
import {
  addProduct,
  billDiscountProblem,
  canCharge,
  chargeBlockReason,
  chargeReady,
  chooseBatch,
  cleanDiscount,
  collectedAmount,
  lineDiscountProblem,
  priceAfterOffer,
  round2,
  phoneReady,
  purchaseLine,
  sellableBatches,
  setLineDiscount,
  setLineRate,
  setPart,
  setQuantity,
  settleBlockReason,
  stockWarning,
  WALK_IN_NAME,
  WALK_IN_PHONE,
  type CartLine,
} from "@/libs/utils/billingUtils/model";
import type { InventoryProduct } from "@/libs/utils/inventoryUtils/model";
import { problemMessage } from "@/libs/utils/problemMessage";
import { readBillCustomer, type CounterCustomer, type Tender } from "@/services/billing";
import { useAppDispatch, useAppSelector } from "@/store/hooks";
import { useAuthState } from "@/store/slices/auth";
import {
  billFailed,
  billPosted,
  discountSet,
  linesReplaced,
  patientSet,
  walkInSet,
  postBill,
  prescriptionSet,
  saleCleared,
  saleHasData,
  selectBilling,
  selectPosting,
} from "@/store/slices/billing";
import { loadHospitals, selectHospitalRows } from "@/store/slices/hospitals";
import { findInventory, loadInventory } from "@/store/slices/inventory";
import { loadInvoiceSettings, selectInvoiceSettings } from "@/store/slices/invoiceSettings";
import { loadOffers, selectOffers } from "@/store/slices/offers";
import { Box } from "@medmate/ui";
import { useEffect, useRef, useState, type KeyboardEvent } from "react";
import { useSearchParams } from "react-router-dom";
import { billTotals } from "./billingView";
import { BillingCart } from "./components/BillingCart";
import { BillingSearch } from "./components/BillingSearch";
import { BillingSettlement } from "./components/BillingSettlement";
import { PostedInvoice } from "./components/PostedInvoice";

export function BillingPage({ mode = "counter" }: { mode?: "counter" | "hospital" }) {
  const dispatch = useAppDispatch();
  const { session } = useAuthState();
  const cart = useAppSelector(selectBilling);
  const [query, setQuery] = useState("");
  const needle = useDebounced(query.trim());
  const offers = asyncView(useAppSelector(selectOffers));
  const settings = asyncView(useAppSelector(selectInvoiceSettings));
  const chargeState = asyncView(useAppSelector(selectPosting));
  const [searchHits, setSearchHits] = useState<InventoryProduct[]>([]);
  const [searchTotal, setSearchTotal] = useState(0);
  const [searching, setSearching] = useState(false);
  const [highlight, setHighlight] = useState(0);
  const [notice, setNotice] = useState<string | null>(null);
  const [discountFault, setDiscountFault] = useState<{ source: string; tick: number } | null>(null);
  const [cashReceived, setCashReceived] = useState("");
  const [params] = useSearchParams();
  const [hospitalId, setHospitalId] = useState(params.get("hospital") ?? "");
  const cost = mode === "hospital";
  const hideDiscount =
    cost && (cart.lines.length === 0 || cart.lines.some((line) => line.rate !== "mrp"));
  const hospitalRows = useAppSelector(selectHospitalRows);
  const [tender, setTender] = useState<Tender>("cash");
  const [customer, setCustomer] = useState<CounterCustomer | null>(null);
  const filledName = useRef<string | null>(null);
  const nameRef = useRef(cart.patientName);
  nameRef.current = cart.patientName;
  const [qtyDraft, setQtyDraft] = useState<Record<string, string>>({});
  const [focusTick, setFocusTick] = useState(0);
  const scanRef = useRef<HTMLInputElement>(null);
  const focusTarget = useRef<{ key: string; col: string } | null>(null);
  const linesRef = useRef(cart.lines);
  linesRef.current = cart.lines;
  const seen = useRef(new Map<string, InventoryProduct>());
  const [restored, setRestored] = useState<InventoryProduct[]>([]);
  const [restoring, setRestoring] = useState(false);
  for (const item of restored) seen.current.set(item.productId, item);
  for (const item of searchHits) seen.current.set(item.productId, item);
  const products = [...seen.current.values()];
  const results = needle.length === 0 ? [] : searchHits;
  const activeOffers = cost ? [] : (offers.data?.offers ?? []);
  const hospital = hospitalRows.find((row) => row.id === hospitalId) ?? null;
  const interstate = cost && otherState(hospital?.gstin, settings.data?.pharmacy.gstin);
  const walkIn = !cost && cart.walkIn;
  const partyName = cost ? (hospital?.name ?? "") : walkIn ? WALK_IN_NAME : cart.patientName;
  const partyPhone = cost ? (hospital?.phone ?? "") : walkIn ? WALK_IN_PHONE : cart.patientPhone;
  const chargeAllowed = canCharge(session?.account.pharmacyRole, session?.account.permissions);
  const needsRx = cart.lines.some((line) => {
    const product = products.find((item) => item.productId === line.productId);
    return product?.prescriptionRequired === true;
  });
  const totals = billTotals(
    cart.lines,
    products,
    activeOffers,
    {
      type: hideDiscount ? "none" : cart.discountType,
      value: hideDiscount ? 0 : cart.discountValue,
    },
    cost ? "cost" : "mrp",
    cost,
  );
  const blockReason = chargeBlockReason({
    lines: cart.lines,
    products,
    patientName: partyName,
    patientPhone: partyPhone,
    basis: cost ? "cost" : "mrp",
  });
  const settleHint = cost
    ? null
    : settleBlockReason({
        walkIn,
        tender,
        cashReceived,
        payable: totals.payable,
      });
  const doctorHint =
    !cost && needsRx && !cart.prescribedBy.trim()
      ? "Enter the doctor for the prescription medicine."
      : null;
  const ready =
    chargeAllowed &&
    !cart.posted &&
    doctorHint == null &&
    settleHint == null &&
    chargeReady({
      lines: cart.lines,
      products,
      patientName: partyName,
      patientPhone: partyPhone,
      basis: cost ? "cost" : "mrp",
    });

  const role = session?.account.pharmacyRole;

  function refuseLineDiscount(line: CartLine, type: CartLine["discountType"], value: number) {
    const product = products.find((item) => item.productId === line.productId);
    const batch =
      product && line.batchNo
        ? sellableBatches(product).find((item) => item.batchNo === line.batchNo)
        : null;
    if (purchaseLine(line, cost)) return false;
    const mrp = Number(batch?.mrp);
    const rate = Number(batch?.rate);
    const problem = lineDiscountProblem(
      role,
      type,
      value,
      priceAfterOffer(activeOffers, line.productId, Number.isFinite(mrp) ? mrp : 0),
      Number.isFinite(rate) ? rate : 0,
    );
    if (!problem) return false;
    setNotice(problem);
    setDiscountFault((current) => ({ source: line.key, tick: (current?.tick ?? 0) + 1 }));
    return true;
  }

  function refuseBillDiscount(type: CartLine["discountType"], value: number) {
    const problem = billDiscountProblem(
      role,
      type,
      value,
      round2(totals.payable + totals.billOff),
      totals.costFloor,
      false,
      totals.lineExtra,
    );
    if (!problem) return false;
    setNotice(problem);
    setDiscountFault((current) => ({ source: "bill", tick: (current?.tick ?? 0) + 1 }));
    return true;
  }

  const received = Number(cashReceived);
  const change =
    Number.isFinite(received) && received > totals.payable ? round2(received - totals.payable) : 0;

  function focusScan() {
    scanRef.current?.focus();
    scanRef.current?.select();
  }

  function clearQtyDraft(key: string) {
    setQtyDraft((current) => {
      if (!(key in current)) return current;
      const next = { ...current };
      delete next[key];
      return next;
    });
  }

  function writeQty(line: CartLine, raw: string) {
    const digits = raw.replace(/\D/g, "");
    const next = setQuantity(cart.lines, line.key, digits === "" ? 0 : Number(digits));
    const stored = next.find((item) => item.key === line.key)!;
    setQtyDraft((current) => ({
      ...current,
      [line.key]: digits === "" ? "" : String(stored.qty),
    }));
    dispatch(linesReplaced(next));
    refuseLineDiscount(stored, stored.discountType, stored.discountValue);
  }

  function writeLoose(line: CartLine, raw: string) {
    const digits = raw.replace(/\D/g, "");
    const product = products.find((item) => item.productId === line.productId);
    const next = setPart(
      cart.lines,
      line.key,
      line.qty,
      digits === "" ? 0 : Number(digits),
      product?.unitsPerPack ?? 0,
    );
    dispatch(linesReplaced(next));
    const stored = next.find((item) => item.key === line.key)!;
    refuseLineDiscount(stored, stored.discountType, stored.discountValue);
  }

  function focusCell(key: string, col: string) {
    focusTarget.current = { key, col };
    setFocusTick((tick) => tick + 1);
  }

  useEffect(() => {
    if (needle.length === 0) {
      setSearchHits([]);
      setSearchTotal(0);
      setSearching(false);
      return;
    }
    let cancelled = false;
    setSearching(true);
    void dispatch(loadInventory({ page: 1, size: 8, q: needle }))
      .unwrap()
      .then((list) => {
        if (cancelled) return;
        setSearchHits(list.products);
        setSearchTotal(list.total ?? list.products.length);
      })
      .catch(() => {
        if (cancelled) return;
        setSearchHits([]);
        setSearchTotal(0);
      })
      .finally(() => {
        if (!cancelled) setSearching(false);
      });
    return () => {
      cancelled = true;
    };
  }, [dispatch, needle]);

  useEffect(() => {
    if (!cost) void dispatch(loadOffers());
    void dispatch(loadInvoiceSettings());
    if (cost) void dispatch(loadHospitals(""));
  }, [dispatch, cost]);

  useEffect(() => {
    if (cost || walkIn || !phoneReady(cart.patientPhone)) {
      setCustomer(null);
      return;
    }
    const phone = cart.patientPhone;
    let cancelled = false;
    setCustomer(null);
    void readBillCustomer(phone)
      .then((body) => {
        if (cancelled) return;
        setCustomer(body.customer);
        if (body.customer.known && body.customer.name) {
          if (!nameRef.current.trim() || nameRef.current === filledName.current) {
            dispatch(patientSet({ name: body.customer.name, phone }));
            filledName.current = body.customer.name;
          }
          return;
        }
        if (filledName.current && nameRef.current === filledName.current) {
          dispatch(patientSet({ name: "", phone }));
        }
        filledName.current = null;
      })
      .catch(() => {
        if (!cancelled) setCustomer(null);
      });
    return () => {
      cancelled = true;
    };
  }, [cart.patientPhone, cost, dispatch, walkIn]);

  useEffect(() => {
    const ids = [...new Set(linesRef.current.map((line) => line.productId))].filter(
      (id) => !seen.current.has(id),
    );
    if (ids.length === 0) return;
    let cancelled = false;
    setRestoring(true);
    void Promise.all(
      ids.map((id) =>
        dispatch(findInventory({ page: 1, size: 8, q: id }))
          .unwrap()
          .then(
            (list) =>
              list.products.find((item) => item.productId.toLowerCase() === id.toLowerCase()) ??
              null,
          )
          .catch(() => null),
      ),
    ).then((found) => {
      if (cancelled) return;
      const productsFound = found.filter((item): item is InventoryProduct => item != null);
      if (productsFound.length > 0) setRestored((current) => mergeProducts(current, productsFound));
      if (productsFound.length < ids.length) {
        setDiscountFault(null);
        setNotice("A saved item could not be restored. Search for it again, or remove the row.");
      }
      setRestoring(false);
    });
    return () => {
      cancelled = true;
    };
  }, [cart.lines, dispatch]);

  useEffect(() => {
    if (cart.posted) return;
    focusTarget.current = null;
    scanRef.current?.focus();
  }, [cart.posted]);

  const saleEmpty = !saleHasData(cart);
  useEffect(() => {
    if (!saleEmpty) return;
    setQuery("");
    setHighlight(0);
    setNotice(null);
    setDiscountFault(null);
    setCashReceived("");
    setTender("cash");
    setCustomer(null);
    filledName.current = null;
    setQtyDraft({});
  }, [saleEmpty]);

  useEffect(() => {
    const target = focusTarget.current;
    if (!target) return;
    const el = document.querySelector<HTMLElement>(
      `[data-line-key="${target.key}"][data-col="${target.col}"]`,
    );
    el?.focus();
    if (el instanceof HTMLInputElement && document.activeElement === el) el.select();
  }, [focusTick]);

  const chargeRef = useRef(charge);
  chargeRef.current = charge;
  const removeRef = useRef(removeLine);
  removeRef.current = removeLine;
  const focusCellRef = useRef(focusCell);
  focusCellRef.current = focusCell;

  useEffect(() => {
    function onKey(event: globalThis.KeyboardEvent) {
      if (cartPosted()) return;
      if ((event.ctrlKey || event.metaKey) && event.key === "Enter") {
        event.preventDefault();
        void chargeRef.current();
        return;
      }
      if (event.altKey && event.key === "Backspace") {
        const key = document.activeElement?.closest("tr")?.getAttribute("data-line-key");
        if (!key) return;
        event.preventDefault();
        removeRef.current(key);
        return;
      }
      const typing = isTypingTarget(document.activeElement);
      if (event.key === "/" && !typing) {
        event.preventDefault();
        scanRef.current?.focus();
        scanRef.current?.select();
        return;
      }
      if (event.key === "Escape") {
        event.preventDefault();
        setQuery("");
        scanRef.current?.focus();
        scanRef.current?.select();
        return;
      }
      if (event.key === "F2") {
        event.preventDefault();
        const key =
          document.activeElement?.closest("tr")?.getAttribute("data-line-key") ??
          linesRef.current.at(-1)?.key;
        if (key) {
          const line = linesRef.current.find((item) => item.key === key);
          focusCellRef.current(key, cost && line?.rate !== "mrp" ? "rate" : "special");
        }
        return;
      }
      if (event.key === "F3") {
        event.preventDefault();
        scanRef.current?.focus();
        scanRef.current?.select();
        return;
      }
      if (event.key === "F4") {
        event.preventDefault();
        document.getElementById("patient-phone")?.focus();
      }
    }
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [cost]);

  function add(product: InventoryProduct) {
    const next = addProduct(cart.lines, product);
    setDiscountFault(null);
    setNotice(next.error);
    if (next.lines !== cart.lines) {
      dispatch(
        linesReplaced(
          cost
            ? next.lines.map((line) => (line.rate ? line : { ...line, rate: "purchase" }))
            : next.lines,
        ),
      );
      const touched = next.lines.find((line) => {
        const prev = cart.lines.find((item) => item.key === line.key);
        return !prev || prev.qty !== line.qty;
      })!;
      focusCell(touched.key, "qty");
    }
    setQuery("");
    setHighlight(0);
  }

  function removeLine(key: string) {
    const lines = linesRef.current;
    const index = lines.findIndex((line) => line.key === key);
    const next = lines.filter((line) => line.key !== key);
    dispatch(linesReplaced(next));
    const focus = next[Math.min(index, next.length - 1)];
    if (focus) focusCell(focus.key, "qty");
    else scanRef.current?.focus();
  }

  function onScanKey(event: KeyboardEvent<HTMLInputElement>) {
    if (event.key === "ArrowDown") {
      event.preventDefault();
      if (results.length === 0) {
        const first = cart.lines[0];
        if (first) focusCell(first.key, "qty");
        return;
      }
      setHighlight((index) => Math.min(index + 1, Math.max(results.length - 1, 0)));
      return;
    }
    if (event.key === "ArrowUp") {
      event.preventDefault();
      setHighlight((index) => Math.max(index - 1, 0));
      return;
    }
    if (event.key === "Escape") {
      event.preventDefault();
      setQuery("");
      return;
    }
    if (event.key !== "Enter" || event.ctrlKey || event.metaKey) return;
    event.preventDefault();
    const exact = results.find(
      (product) => product.productId.toLowerCase() === query.trim().toLowerCase(),
    );
    const picked = exact ?? results[highlight];
    if (picked) add(picked);
  }

  function onQtyKey(event: KeyboardEvent<HTMLInputElement>, line: CartLine) {
    if (event.key === "Enter" && event.shiftKey) {
      event.preventDefault();
      focusScan();
      return;
    }
    if (event.key === "Enter" && !event.ctrlKey && !event.metaKey) {
      event.preventDefault();
      focusNext(event.currentTarget);
      return;
    }
    if (event.key === "+" || event.key === "=") {
      event.preventDefault();
      clearQtyDraft(line.key);
      const next = setQuantity(cart.lines, line.key, line.qty + 1);
      dispatch(linesReplaced(next));
      const stored = next.find((item) => item.key === line.key)!;
      refuseLineDiscount(stored, stored.discountType, stored.discountValue);
      return;
    }
    if (event.key === "-" || event.key === "_") {
      event.preventDefault();
      clearQtyDraft(line.key);
      const next = setQuantity(cart.lines, line.key, line.qty - 1);
      dispatch(linesReplaced(next));
      const stored = next.find((item) => item.key === line.key)!;
      refuseLineDiscount(stored, stored.discountType, stored.discountValue);
      return;
    }
    if (event.key === "ArrowUp") {
      event.preventDefault();
      const index = cart.lines.findIndex((item) => item.key === line.key);
      const previous = cart.lines[index - 1];
      if (previous) focusCell(previous.key, "qty");
      else focusScan();
      return;
    }
    if (event.key === "ArrowDown") {
      event.preventDefault();
      const index = cart.lines.findIndex((item) => item.key === line.key);
      const next = cart.lines[index + 1];
      if (next) focusCell(next.key, "qty");
      else document.getElementById("patient-phone")?.focus();
    }
  }

  async function charge() {
    if (!ready || chargeState.isLoading) return;
    for (const line of cart.lines) {
      if (refuseLineDiscount(line, line.discountType, line.discountValue)) return;
    }
    if (!hideDiscount && refuseBillDiscount(cart.discountType, cart.discountValue)) return;
    try {
      const response = await dispatch(
        postBill({
          patientName: partyName.trim(),
          patientPhone: partyPhone,
          prescribedBy: needsRx ? cart.prescribedBy.trim() : "",
          prescriptionNumber: needsRx ? cart.prescriptionNumber.trim() : "",
          tender: cost ? "udhaar" : tender,
          ...(!cost && tender !== "udhaar"
            ? { paid: collectedAmount(cashReceived, totals.payable).toFixed(2) }
            : {}),
          ...(cost ? { hospitalId } : {}),
          discount: hideDiscount
            ? { type: "none", value: "0.00" }
            : { type: cart.discountType, value: scale2(cart.discountValue) },
          lines: cart.lines.map((line) => ({
            productId: line.productId,
            batchNo: line.batchNo!,
            qty: line.qty,
            ...(line.looseQty ? { looseQty: line.looseQty } : {}),
            ...(cost ? { rate: line.rate === "mrp" ? "mrp" : "purchase" } : {}),
            discount: purchaseLine(line, cost)
              ? { type: "none", value: "0.00" }
              : { type: line.discountType, value: scale2(line.discountValue) },
          })),
        }),
      ).unwrap();
      dispatch(billPosted(response.bill));
      setCashReceived("");
    } catch (error) {
      const message = problemMessage(error, "The bill could not be saved");
      dispatch(billFailed(message));
      setNotice(message);
    }
  }

  const collected = collectedAmount(cashReceived, totals.payable);
  const balance =
    tender === "udhaar" ? totals.payable : Math.max(0, round2(totals.payable - collected));
  const stock = stockWarning(cart.lines, products);

  function applySplit() {
    dispatch(linesReplaced(stock!.lines!));
    setQtyDraft({});
  }

  return (
    <Box className="flex h-auto min-h-[32rem] flex-col gap-3 min-[1100px]:h-[calc(100dvh-122px)] min-[1100px]:min-h-0">
      <BillingSearch
        query={query}
        highlight={highlight}
        results={results}
        total={searchTotal || results.length}
        scanRef={scanRef}
        onQuery={(value) => {
          setQuery(value);
          setHighlight(0);
        }}
        onKeyDown={onScanKey}
        onClear={() => {
          setQuery("");
          focusScan();
        }}
        onPick={add}
      />
      <BillingCart
        lines={cart.lines}
        products={products}
        offers={activeOffers}
        qtyDraft={qtyDraft}
        units={totals.units}
        loading={searching || restoring}
        notice={notice}
        discountFault={discountFault}
        stock={stock}
        onSplit={applySplit}
        onChooseBatch={(line, batchNo) => {
          const product = products.find((item) => item.productId === line.productId);
          if (!product) return;
          const next = chooseBatch(cart.lines, line.key, batchNo, product);
          dispatch(linesReplaced(next));
          const stored = next.find((item) => item.key === line.key)!;
          refuseLineDiscount(stored, stored.discountType, stored.discountValue);
        }}
        onQtyChange={writeQty}
        onQtyBlur={clearQtyDraft}
        onQtyKey={onQtyKey}
        onLooseChange={writeLoose}
        onDiscountType={(line, type) => {
          if (refuseLineDiscount(line, type, line.discountValue)) return;
          setNotice(null);
          setDiscountFault(null);
          dispatch(linesReplaced(setLineDiscount(cart.lines, line.key, type, line.discountValue)));
          if (type !== "none") focusCell(line.key, "special-value");
        }}
        onDiscountValue={(line, value) => {
          if (refuseLineDiscount(line, line.discountType, value)) return;
          setNotice(null);
          setDiscountFault(null);
          dispatch(linesReplaced(setLineDiscount(cart.lines, line.key, line.discountType, value)));
        }}
        onRate={(line, rate) => {
          dispatch(linesReplaced(setLineRate(cart.lines, line.key, rate)));
          if (rate === "purchase") dispatch(discountSet({ type: "none", value: 0 }));
        }}
        onRemove={removeLine}
        cost={cost}
        interstate={interstate}
      />
      <BillingSettlement
        interstate={interstate}
        patientName={cart.patientName}
        patientPhone={cart.patientPhone}
        prescribedBy={cart.prescribedBy}
        prescriptionNumber={cart.prescriptionNumber}
        needsRx={needsRx}
        discountType={cart.discountType}
        discountValue={cart.discountValue}
        discountFault={discountFault?.source === "bill" ? discountFault : null}
        discountError={discountFault?.source === "bill" ? notice : null}
        cashReceived={cashReceived}
        totals={totals}
        change={change}
        balance={balance}
        chargeAllowed={chargeAllowed}
        ready={ready}
        chargeHint={blockReason ?? doctorHint ?? settleHint}
        charging={chargeState.isLoading}
        error={cart.error}
        walkIn={walkIn}
        onWalkIn={(next) => {
          dispatch(walkInSet(next));
          if (next && tender === "udhaar") setTender("cash");
        }}
        onPatient={(name, phone) => dispatch(patientSet({ name, phone }))}
        onPrescription={(doctor, number) => dispatch(prescriptionSet({ doctor, number }))}
        onDiscountType={(type) => {
          if (refuseBillDiscount(type, cart.discountValue)) return;
          setNotice(null);
          setDiscountFault(null);
          dispatch(discountSet(cleanDiscount(type, cart.discountValue)));
        }}
        onDiscountValue={(value) => {
          if (refuseBillDiscount(cart.discountType, value)) return;
          setNotice(null);
          setDiscountFault(null);
          dispatch(discountSet(cleanDiscount(cart.discountType, value)));
        }}
        onCash={setCashReceived}
        tender={tender}
        onTender={setTender}
        onCharge={() => void charge()}
        cost={cost}
        hideDiscount={hideDiscount}
        purchaseSummary={cost && cart.lines.every((line) => line.rate !== "mrp")}
        hospitals={hospitalRows}
        hospitalId={hospitalId}
        onHospital={setHospitalId}
        customer={cost || walkIn ? null : customer}
      />
      {cart.posted ? (
        <PostedInvoice
          posted={cart.posted}
          settings={settings.data}
          onNew={() => dispatch(saleCleared())}
        />
      ) : null}
    </Box>
  );
}

/** The server's rule: a buyer whose GSTIN starts with another state code pays IGST. */
function otherState(buyer: string | null | undefined, shop: string | undefined) {
  return Boolean(buyer && shop && buyer.slice(0, 2) !== shop.slice(0, 2));
}

function mergeProducts(current: InventoryProduct[], incoming: InventoryProduct[]) {
  const next = [...current];
  for (const product of incoming) {
    const index = next.findIndex((item) => item.productId === product.productId);
    if (index >= 0) next[index] = product;
    else next.push(product);
  }
  return next;
}

function scale2(value: number) {
  return value.toFixed(2);
}

function cartPosted() {
  return document.querySelector("[data-posted-bill]") !== null;
}

function isTypingTarget(target: EventTarget | null) {
  return (
    target instanceof HTMLInputElement ||
    target instanceof HTMLTextAreaElement ||
    target instanceof HTMLSelectElement
  );
}

function focusNext(current: HTMLElement) {
  const nodes = [...document.querySelectorAll<HTMLElement>("input, select, button")].filter(
    (el) => !el.matches(":disabled") && el.tabIndex >= 0,
  );
  const next = nodes[nodes.indexOf(current) + 1];
  next?.focus();
  if (next instanceof HTMLInputElement) next.select();
}
