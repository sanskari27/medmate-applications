package in.medmate.pharmacy.domain.billing;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class BillBuyerTest {

  @Test
  void onlyASaleToAnotherStateIsInterstate() {
    Bill bill = new Bill();
    bill.registeredBuyer("27ABCDE1234F1Z9", "29ABCDE1234F1Z5");
    assertThat(bill.isInterstate()).isTrue();
    assertThat(bill.getBuyerGstin()).isEqualTo("27ABCDE1234F1Z9");
    bill.registeredBuyer("29ABCDE1234F1Z9", "29ABCDE1234F1Z5");
    assertThat(bill.isInterstate()).isFalse();
    bill.registeredBuyer("27ABCDE1234F1Z9", null);
    assertThat(bill.isInterstate()).isFalse();
    bill.registeredBuyer(null, "29ABCDE1234F1Z5");
    assertThat(bill.isInterstate()).isFalse();
  }
}
