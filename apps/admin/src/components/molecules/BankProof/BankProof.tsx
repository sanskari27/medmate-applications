import { useState } from "react";
import { Button } from "@medmate/ui";
import { DocumentPreview } from "@/components/molecules/DocumentPreview";
import { shopName } from "@/libs/utils/payouts/model";
import { payoutsService } from "@/services/payouts";

/** The proof of bank details. It loads only on a press, because the server writes down each view. */
export function BankProof({
  pharmacyId,
  bankId,
  pharmacy,
  onOpen,
}: {
  pharmacyId: string;
  bankId: string;
  pharmacy: string | null;
  /** When the file has arrived. */
  onOpen?: () => void;
}) {
  const [open, setOpen] = useState(false);
  const [failed, setFailed] = useState(false);
  const [turn, setTurn] = useState(0);
  if (!open) {
    return (
      <Button type="button" size="sm" variant="line" onClick={() => setOpen(true)}>
        Show proof
      </Button>
    );
  }
  return (
    <div className="grid w-full justify-items-start gap-2 [&>:first-child]:w-full">
      <DocumentPreview
        fileKey={`${bankId}/${turn}`}
        label={`Proof of the bank details of ${shopName(pharmacy)}`}
        load={async () => {
          try {
            const file = await payoutsService.proof(pharmacyId, bankId);
            onOpen?.();
            return file;
          } catch (error) {
            setFailed(true);
            throw error;
          }
        }}
      />
      {failed ? (
        <Button
          type="button"
          size="sm"
          variant="line"
          onClick={() => {
            setFailed(false);
            setTurn(turn + 1);
          }}
        >
          Try again
        </Button>
      ) : null}
    </div>
  );
}
