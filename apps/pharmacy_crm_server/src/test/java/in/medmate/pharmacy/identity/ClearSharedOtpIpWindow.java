package in.medmate.pharmacy.identity;

import org.springframework.core.Ordered;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestContext;
import org.springframework.test.context.support.AbstractTestExecutionListener;

/**
 * shortcut: one test method that sends more than {@code AuthRules.IP_SEND_CAP} codes still trips
 * the cap; raise the cap or stop sharing 127.0.0.1 when that happens.
 */
public class ClearSharedOtpIpWindow extends AbstractTestExecutionListener {

  @Override
  public int getOrder() {
    return Ordered.HIGHEST_PRECEDENCE;
  }

  @Override
  public void beforeTestMethod(TestContext testContext) {
    if (!testContext.getApplicationContext().getEnvironment().matchesProfiles("it")) {
      return;
    }
    testContext
        .getApplicationContext()
        .getBean(JdbcTemplate.class)
        .update("delete from otp_dispatch where scope_key like '%ip:%'");
  }
}
