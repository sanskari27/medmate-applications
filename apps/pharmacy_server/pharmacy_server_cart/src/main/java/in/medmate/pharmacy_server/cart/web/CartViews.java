package in.medmate.pharmacy_server.cart.web;

import java.util.List;
import java.util.UUID;

public final class CartViews {

    private CartViews() {}

    public record DeliveryCharge(String amount, double distanceKm) {}

    public record Alternative(
            UUID pharmacyId,
            String pharmacyName,
            double distanceKm,
            String onlineMrp,
            String onlinePrice,
            int qtyAvailable,
            DeliveryCharge deliveryCharge) {}

    public record Line(
            String productId,
            String name,
            String image,
            int qty,
            UUID assignedPharmacyId,
            String onlineMrp,
            String onlinePrice,
            String lineTotal,
            boolean available,
            boolean requiresPrescription,
            List<Alternative> alternatives) {}

    public record Coupon(String code, String discount, String problem) {}

    public record StackPharmacy(
            UUID pharmacyId,
            String name,
            Double distanceKm,
            List<String> assignedProductIds,
            String merchandise,
            DeliveryCharge deliveryCharge,
            String discount,
            String problem,
            String payable) {}

    public record Stack(
            int rank, int pharmacyCount, List<StackPharmacy> pharmacies, String estimatedTotal, boolean selected) {}

    public record Pharmacy(
            UUID pharmacyId,
            String name,
            Double distanceKm,
            boolean recommended,
            boolean selected,
            boolean eligible,
            List<String> productIds,
            List<String> assignedProductIds,
            String merchandise,
            DeliveryCharge deliveryCharge,
            String discount,
            String problem,
            String payable) {}

    public record CouponAttachment(String code, String problem) {}

    public record PrescriptionItem(String itemId, String status) {}

    public record Prescription(boolean required, List<PrescriptionItem> items) {}

    public record PaymentMethod(String type, boolean enabled, String reason) {}

    public record DeliveryType(String type, boolean enabled, String fee, String reason) {}

    public record Totals(
            String currency,
            String merchandise,
            String delivery,
            String discount,
            String taxTotal,
            String platformFee,
            String handlingFee,
            String codFee,
            String instantFee,
            String payable) {}

    public record Cart(
            List<Line> lines,
            List<Stack> stacks,
            List<String> unfulfillableItems,
            List<Pharmacy> pharmacies,
            CouponAttachment coupon,
            Prescription prescription,
            Totals totals,
            List<PaymentMethod> paymentMethods,
            List<DeliveryType> deliveryTypes,
            String selectionSource,
            String notice,
            boolean checkoutAllowed,
            List<String> checkoutBlockers,
            String paymentMethod,
            String deliveryType,
            UUID prescriptionUploadId) {}
}
