package in.medmate.pharmacy.persistence.identity;

import java.util.UUID;

public interface PharmacyPin {

  UUID getId();

  String getName();

  String getAddress();

  String getCity();

  Double getLatitude();

  Double getLongitude();

  boolean isAcceptOnlineOrders();
}
