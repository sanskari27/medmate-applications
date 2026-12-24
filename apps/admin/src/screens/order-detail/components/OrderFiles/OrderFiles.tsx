import { Text } from "@medmate/ui";
import { DocumentPages, DocumentPreview } from "@/components/molecules/DocumentPreview";
import { RightHolders } from "@/components/molecules/RightHolders";
import { Section } from "@/components/molecules/Section";
import type { AdminOrderDetail } from "@/libs/types/orders";
import { useAppDispatch } from "@/store";
import { useCan } from "@/store/slices/auth";
import { readOrderPrescriptionFile, readParcelPhoto } from "@/store/slices/orders";

export function OrderFiles({ detail }: { detail: AdminOrderDetail }) {
  const can = useCan();
  const dispatch = useAppDispatch();
  const { order, parcelPhoto } = detail;
  return (
    <>
      <Section title="Prescription">
        {!order.prescriptionContentType || !order.prescriptionFileName ? (
          <Text className="text-[13.5px] text-muted">No prescription file on this order.</Text>
        ) : can("prescriptions:act") ? (
          <div className="grid gap-3">
            <Text className="text-[13px] break-all text-muted">{order.prescriptionFileName}</Text>
            <DocumentPages
              fileKey={order.id}
              name={order.prescriptionFileName}
              contentType={order.prescriptionContentType}
              count={order.prescriptionPages}
              load={(page) => dispatch(readOrderPrescriptionFile({ id: order.id, page })).unwrap()}
            />
          </div>
        ) : (
          <Text className="text-[13.5px] text-muted" asChild>
            <div>
              This order has a prescription.{" "}
              <RightHolders what="The file" right="prescriptions:act" />
            </div>
          </Text>
        )}
      </Section>
      <Section title="Sealed parcel">
        {parcelPhoto ? (
          <div className="grid gap-3">
            <Text className="text-[13px] break-all text-muted">{parcelPhoto.fileName}</Text>
            <DocumentPreview
              fileKey={order.id}
              label={parcelPhoto.fileName}
              contentType={parcelPhoto.contentType}
              failed="Could not open the sealed parcel photo"
              load={() => dispatch(readParcelPhoto(order.id)).unwrap()}
            />
          </div>
        ) : (
          <Text className="text-[13.5px] text-muted">No sealed parcel photo on this order.</Text>
        )}
      </Section>
    </>
  );
}
