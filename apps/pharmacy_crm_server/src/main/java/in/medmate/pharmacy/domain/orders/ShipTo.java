package in.medmate.pharmacy.domain.orders;

import in.medmate.pharmacy.domain.customer.DeliveryAddress;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/** The address as it was when the order was placed. */
@Embeddable
public record ShipTo(
    @Column(name = "ship_label", columnDefinition = "text") String label,
    @Column(name = "ship_line1", columnDefinition = "text") String line1,
    @Column(name = "ship_line2", columnDefinition = "text") String line2,
    @Column(name = "ship_landmark", columnDefinition = "text") String landmark,
    @Column(name = "ship_city", columnDefinition = "text") String city,
    @Column(name = "ship_pincode", columnDefinition = "text") String pincode,
    @Column(name = "ship_receiver_name", columnDefinition = "text") String receiverName,
    @Column(name = "ship_receiver_phone", columnDefinition = "text") String receiverPhone) {

  public static ShipTo of(DeliveryAddress address) {
    return new ShipTo(
        address.getLabel(),
        address.getLine1(),
        address.getLine2(),
        address.getLandmark(),
        address.getCity(),
        address.getPincode(),
        address.getReceiverName(),
        address.getReceiverPhone());
  }
}
