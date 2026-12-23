package in.medmate.pharmacy.feature.customer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.application.customer.AccountErasure;
import in.medmate.pharmacy.application.customer.CustomerAddressService;
import in.medmate.pharmacy.application.customer.CustomerAddressService.AddressBody;
import in.medmate.pharmacy.application.customer.CustomerAddressService.AddressList;
import in.medmate.pharmacy.application.customer.CustomerAddressService.AddressView;
import in.medmate.pharmacy.application.customer.CustomerProfileService;
import in.medmate.pharmacy.application.customer.CustomerProfileService.Consents;
import in.medmate.pharmacy.application.customer.CustomerProfileService.Flags;
import in.medmate.pharmacy.application.customer.CustomerProfileService.PartnerBody;
import in.medmate.pharmacy.application.customer.CustomerProfileService.PrivacyBody;
import in.medmate.pharmacy.application.customer.CustomerProfileService.PrivacyView;
import in.medmate.pharmacy.application.customer.CustomerProfileService.ProfileBody;
import in.medmate.pharmacy.application.customer.CustomerProfileService.ProfileView;
import in.medmate.pharmacy.application.customer.CustomerShopService;
import in.medmate.pharmacy.application.customer.CustomerShopService.Item;
import in.medmate.pharmacy.application.customer.CustomerShopService.NearbyList;
import in.medmate.pharmacy.application.customer.CustomerShopService.NearbyPharmacy;
import in.medmate.pharmacy.application.customer.CustomerShopService.Shelf;
import in.medmate.pharmacy.application.customer.CustomerWalletService;
import in.medmate.pharmacy.application.customer.CustomerWalletService.WalletBody;
import in.medmate.pharmacy.application.customer.CustomerWalletService.WalletView;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class CustomerControllerTest {

  private final CustomerProfileService profiles = mock(CustomerProfileService.class);
  private final AccountErasure erasure = mock(AccountErasure.class);
  private final CustomerAddressService addresses = mock(CustomerAddressService.class);
  private final CustomerWalletService wallets = mock(CustomerWalletService.class);
  private final CustomerShopService shop = mock(CustomerShopService.class);
  private final CustomerController controller =
      new CustomerController(profiles, erasure, addresses, wallets, shop);

  @Test
  void routesDelegateToTheServices() throws Exception {
    var node = new ObjectMapper().readTree("{\"displayName\":\"Asha\"}");
    UUID id = UUID.randomUUID();
    Instant now = Instant.parse("2026-12-13T04:30:00Z");
    ProfileBody profile =
        new ProfileBody(
            new ProfileView("Asha", null, null, null, null, List.of(), null, null, null));
    PrivacyBody privacy =
        new PrivacyBody(
            new PrivacyView(
                new Flags(false, false, false), new Consents(false, false, false, false)));
    PartnerBody partner = new PartnerBody(id);
    AddressView address =
        new AddressView(
            id,
            "home",
            "12 Sample Street",
            "Sample Layout",
            null,
            "Bengaluru",
            "560001",
            12.9716,
            77.5946,
            "Asha Rao",
            "+919800011122",
            false,
            false,
            false,
            false,
            null,
            true,
            now,
            now);
    AddressBody addressBody = new AddressBody(address);
    AddressList addressList = new AddressList(List.of(address));
    WalletBody wallet = new WalletBody(new WalletView(0, "AB23CD45", null));
    NearbyList nearby =
        new NearbyList(
            List.of(
                new NearbyPharmacy(
                    id,
                    "Sample",
                    null,
                    "Bengaluru",
                    12.9716,
                    77.5946,
                    new BigDecimal("0.000"),
                    true,
                    false,
                    "21:00",
                    null,
                    false)));
    Shelf shelf =
        new Shelf(
            List.of(new Item("DR1", "Display", null, null, false, "20.00", "18.00", "Pain", null)),
            1,
            25,
            1);
    when(profiles.get()).thenReturn(profile);
    when(profiles.save(node)).thenReturn(profile);
    when(profiles.partner(node)).thenReturn(partner);
    when(profiles.privacy()).thenReturn(privacy);
    when(profiles.savePrivacy(node)).thenReturn(privacy);
    when(addresses.list()).thenReturn(addressList);
    when(addresses.create(node)).thenReturn(addressBody);
    when(addresses.update(id, node)).thenReturn(addressBody);
    when(wallets.get()).thenReturn(wallet);
    when(wallets.refer(node)).thenReturn(wallet);
    when(shop.nearby()).thenReturn(nearby);
    when(shop.shelf(id, "1", "25")).thenReturn(shelf);

    assertThat(controller.profile().getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(controller.profile().getBody().data().profile().displayName()).isEqualTo("Asha");
    assertThat(controller.saveProfile(node).getBody().success()).isTrue();
    assertThat(controller.erase().getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(controller.erase().getBody().data()).isNull();
    assertThat(controller.partner(node).getBody().data().id()).isEqualTo(id);
    assertThat(controller.privacy().getBody().data().privacy().permissions().location()).isFalse();
    assertThat(controller.savePrivacy(node).getBody().data().privacy().consents().payments())
        .isFalse();
    assertThat(controller.addresses().getBody().data().addresses()).containsExactly(address);
    assertThat(controller.createAddress(node).getStatusCode()).isEqualTo(HttpStatus.CREATED);
    assertThat(controller.updateAddress(id, node).getBody().data().address().pincode())
        .isEqualTo("560001");
    assertThat(controller.deleteAddress(id).getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(controller.wallet().getBody().data().wallet().referralCode()).isEqualTo("AB23CD45");
    assertThat(controller.refer(node).getBody().data().wallet().balance()).isZero();
    assertThat(controller.nearby().getBody().data().pharmacies()).hasSize(1);
    assertThat(controller.shelf(id, "1", "25").getBody().data().items().get(0).onlinePrice())
        .isEqualTo("18.00");
  }
}
