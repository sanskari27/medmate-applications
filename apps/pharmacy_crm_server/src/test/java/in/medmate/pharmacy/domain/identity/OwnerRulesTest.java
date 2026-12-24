package in.medmate.pharmacy.domain.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class OwnerRulesTest {

  @Test
  void noFilterIsEmptyAndTheOrderIsByName() {
    assertThat(OwnerRules.query(null, null, " ", null))
        .isEqualTo(new OwnerRules.Query("", "", "", "", "name"));
  }

  @Test
  void searchEscapesWildcards() {
    assertThat(OwnerRules.query("50%_", null, null, null).text()).isEqualTo("%50\\%\\_%");
  }

  @Test
  void aTypedPhoneMatchesTheStoredForm() {
    assertThat(phone("+91 98765 43210")).isEqualTo("%9876543210%");
    assertThat(phone("91 98765-43210")).isEqualTo("%9876543210%");
    assertThat(phone("91234")).isEqualTo("%91234%");
    assertThat(phone("987654321012")).isEqualTo("%987654321012%");
    assertThat(phone("+91")).isEqualTo("%+91%");
    assertThat(phone("Sri 24")).isEqualTo("%sri 24%");
  }

  @Test
  void anUnknownValueIsRefused() {
    assertThatThrownBy(() -> OwnerRules.query(null, null, null, "oldest"))
        .isInstanceOf(OwnerRules.Invalid.class)
        .hasMessage("Sort is not recognised");
  }

  private static String phone(String typed) {
    return OwnerRules.query(typed, null, null, null).phone();
  }
}
