package br.com.wildmc.core.shop;

import com.google.gson.JsonObject;
import java.math.BigDecimal;

final class PaymentRules {
  private PaymentRules() {}

  static boolean allowDelivery(JsonObject payment, boolean allowTest) {
    try {
      return payment.get("live_mode").getAsBoolean() || allowTest;
    } catch (RuntimeException ex) {
      return false;
    }
  }

  static boolean matches(
      JsonObject payment, String reference, String id, BigDecimal amount, boolean allowTest) {
    try {
      return reference.equals(payment.get("external_reference").getAsString())
          && id.equals(payment.get("id").getAsString())
          && "BRL".equals(payment.get("currency_id").getAsString())
          && "pix".equals(payment.get("payment_method_id").getAsString())
          && amount.compareTo(payment.get("transaction_amount").getAsBigDecimal()) == 0
          && (payment.get("live_mode").getAsBoolean() || allowTest);
    } catch (RuntimeException ex) {
      return false;
    }
  }
}
