package in.medmate.pharmacy_server.cart.web;

import in.medmate.pharmacy_server.cart.cashfree.CashfreeOptions;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration
@Profile({"local", "prod", "identity-it"})
@EnableConfigurationProperties({CartOptions.class, CashfreeOptions.class})
public class CartConfiguration {}
