package br.com.wildmc.core.shop;

import static org.junit.Assert.*;

import com.google.gson.*;
import java.math.BigDecimal;
import org.junit.Test;

public class PaymentRulesTest {
  private JsonObject payment() {
    return JsonParser.parseString(
            "{\"id\":123,\"external_reference\":\"order-1\",\"currency_id\":\"BRL\",\"payment_method_id\":\"pix\",\"transaction_amount\":14.99,\"live_mode\":true}")
        .getAsJsonObject();
  }

  private boolean accepts(JsonObject payment) {
    return PaymentRules.matches(payment, "order-1", "123", new BigDecimal("14.99"), false);
  }

  @Test
  public void acceptsMatchingProductionPayment() {
    assertTrue(accepts(payment()));
  }

  @Test
  public void rejectsDifferentOrderOrAmount() {
    JsonObject payment = payment();
    payment.addProperty("external_reference", "other");
    assertFalse(accepts(payment));
    payment = payment();
    payment.addProperty("transaction_amount", 1);
    assertFalse(accepts(payment));
    payment = payment();
    payment.addProperty("id", 456);
    assertFalse(accepts(payment));
  }

  @Test
  public void rejectsDifferentCurrencyOrMethod() {
    JsonObject payment = payment();
    payment.addProperty("currency_id", "USD");
    assertFalse(accepts(payment));
    payment = payment();
    payment.addProperty("payment_method_id", "credit_card");
    assertFalse(accepts(payment));
  }

  @Test
  public void testPaymentsRequireExplicitOptIn() {
    JsonObject payment = payment();
    payment.addProperty("live_mode", false);
    assertFalse(accepts(payment));
    assertTrue(PaymentRules.matches(payment, "order-1", "123", new BigDecimal("14.99"), true));
    payment.remove("live_mode");
    assertFalse(accepts(payment));
  }

  @Test
  public void rejectsMalformedResponse() {
    assertFalse(accepts(new JsonObject()));
  }

  @Test
  public void testDeliveryIsDisabledUnlessExplicitlyEnabled() {
    JsonObject payment = payment();
    assertTrue(PaymentRules.allowDelivery(payment, false));
    payment.addProperty("live_mode", false);
    assertFalse(PaymentRules.allowDelivery(payment, false));
    assertTrue(PaymentRules.allowDelivery(payment, true));
    payment.remove("live_mode");
    assertFalse(PaymentRules.allowDelivery(payment, false));
  }
}
