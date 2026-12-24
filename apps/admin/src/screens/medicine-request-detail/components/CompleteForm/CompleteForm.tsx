import { useState } from "react";
import { Button, Field, Input, Text } from "@medmate/ui";

export function CompleteForm({
  busy,
  onComplete,
}: {
  busy: boolean;
  onComplete: (productId: string, expiresOn: string) => void;
}) {
  const [productId, setProductId] = useState("");
  const [expiresOn, setExpiresOn] = useState("");
  return (
    // Not a <form>: Enter, which a barcode scanner also sends, must not complete the request.
    <div className="grid gap-4">
      <Text className="text-[13px] text-muted">
        Enter a stocked product id. The customer is told that the medicine is available.
      </Text>
      <Field label="Product id" htmlFor="request-product">
        <Input
          id="request-product"
          value={productId}
          onChange={(event) => setProductId(event.target.value)}
        />
      </Field>
      <Field label="Expiry" htmlFor="request-expiry">
        <Input
          id="request-expiry"
          type="date"
          value={expiresOn}
          onChange={(event) => setExpiresOn(event.target.value)}
        />
      </Field>
      <Button
        type="button"
        disabled={!productId.trim() || !expiresOn || busy}
        onClick={() => onComplete(productId.trim(), expiresOn)}
      >
        Complete
      </Button>
    </div>
  );
}
