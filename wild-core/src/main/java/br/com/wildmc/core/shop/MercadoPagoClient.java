package br.com.wildmc.core.shop;

import com.google.gson.*;
import java.io.*;
import java.math.BigDecimal;
import java.net.*;
import java.nio.charset.StandardCharsets;

final class MercadoPagoClient {
  private final String token;
  private final String baseUrl;
  private Boolean testAccount;
  private final boolean ordersApi;

  MercadoPagoClient(String token) {
    this(token, "https://api.mercadopago.com", true);
  }

  MercadoPagoClient(String token, String baseUrl) {
    this(token, baseUrl, false);
  }

  MercadoPagoClient(String token, String baseUrl, boolean ordersApi) {
    this.token = token;
    this.baseUrl = baseUrl;
    this.ordersApi = ordersApi;
  }

  JsonObject create(
      String reference, ShopProduct product, BigDecimal amount, String email, String expires)
      throws IOException {
    if (ordersApi) {
      JsonObject body = new JsonObject();
      body.addProperty("type", "online");
      body.addProperty("processing_mode", "automatic");
      body.addProperty("external_reference", reference);
      body.addProperty("total_amount", amount.toPlainString());
      JsonObject payer = new JsonObject();
      payer.addProperty("email", email);
      if ("test_payer@example.com".equals(email) && isTestAccount())
        payer.addProperty("first_name", "APRO");
      body.add("payer", payer);
      JsonObject method = new JsonObject();
      method.addProperty("id", "pix");
      method.addProperty("type", "bank_transfer");
      JsonObject payment = new JsonObject();
      payment.addProperty("amount", amount.toPlainString());
      payment.addProperty("expiration_time", "PT35M");
      payment.add("payment_method", method);
      JsonArray payments = new JsonArray();
      payments.add(payment);
      JsonObject transactions = new JsonObject();
      transactions.add("payments", payments);
      body.add("transactions", transactions);
      return normalize(request("POST", "/v1/orders", reference, body));
    }
    JsonObject body = new JsonObject();
    body.addProperty("transaction_amount", amount);
    body.addProperty(
        "description", "WildMC - " + product.name.replaceAll("§.", "") + " (" + product.term + ")");
    body.addProperty("payment_method_id", "pix");
    body.addProperty("external_reference", reference);
    body.addProperty("date_of_expiration", expires);
    JsonObject payer = new JsonObject();
    payer.addProperty("email", email);
    body.add("payer", payer);
    return request("POST", "/v1/payments", reference, body);
  }

  JsonObject get(String id) throws IOException {
    if (id.matches("ORD[A-Z0-9]{1,61}"))
      return normalize(request("GET", "/v1/orders/" + id, null, null));
    if (!id.matches("[0-9]+")) throw new IOException("ID de pagamento inválido");
    return request("GET", "/v1/payments/" + id, null, null);
  }

  boolean isTestAccount() throws IOException {
    if (testAccount == null) {
      JsonObject account = request("GET", "/users/me", null, null);
      testAccount = false;
      if (account.has("tags"))
        for (JsonElement tag : account.getAsJsonArray("tags")) {
          if ("test_user".equals(tag.getAsString())) testAccount = true;
        }
    }
    return testAccount;
  }

  static final class ApiException extends IOException {
    final int status;

    ApiException(int status, String codes) {
      super("Mercado Pago HTTP " + status + (codes.isEmpty() ? "" : " (" + codes + ")"));
      this.status = status;
    }
  }

  private ApiException failure(HttpURLConnection connection, int status) {
    java.util.List<String> codes = new java.util.ArrayList<>();
    InputStream stream = connection.getErrorStream();
    if (stream != null)
      try (Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
        JsonObject error = JsonParser.parseReader(reader).getAsJsonObject();
        if (error.has("error")) {
          String code = error.get("error").getAsString();
          if (code.matches("[a-zA-Z0-9_.-]{1,64}")) codes.add(code);
        }
        if (error.has("cause") && error.get("cause").isJsonArray()) {
          for (JsonElement cause : error.getAsJsonArray("cause")) {
            if (!cause.isJsonObject() || !cause.getAsJsonObject().has("code")) continue;
            String code = cause.getAsJsonObject().get("code").getAsString();
            if (code.matches("[a-zA-Z0-9_.-]{1,64}")) codes.add(code);
          }
        }
      } catch (Exception ignored) {
      }
    return new ApiException(status, String.join(",", codes));
  }

  JsonObject find(String reference) throws IOException {
    if (!reference.matches("[0-9a-f-]{36}")) throw new IOException("Referência inválida");
    if (ordersApi) {
      java.time.OffsetDateTime now =
          java.time.OffsetDateTime.now(java.time.ZoneOffset.UTC).withNano(0);
      String begin = URLEncoder.encode(now.minusDays(29).toString(), "UTF-8");
      String end = URLEncoder.encode(now.toString(), "UTF-8");
      JsonObject response =
          request(
              "GET",
              "/v1/orders?begin_date="
                  + begin
                  + "&end_date="
                  + end
                  + "&external_reference="
                  + reference,
              null,
              null);
      JsonArray data = response.getAsJsonArray("data");
      if (data.size() == 0) return null;
      JsonObject recovered = get(data.get(0).getAsJsonObject().get("id").getAsString());
      return reference.equals(recovered.get("external_reference").getAsString()) ? recovered : null;
    }
    JsonObject response =
        request("GET", "/v1/payments/search?external_reference=" + reference, null, null);
    return response.getAsJsonArray("results").size() == 0
        ? null
        : response.getAsJsonArray("results").get(0).getAsJsonObject();
  }

  private JsonObject normalize(JsonObject order) throws IOException {
    try {
      JsonArray payments = order.getAsJsonObject("transactions").getAsJsonArray("payments");
      if (payments.size() != 1)
        throw new IOException("Order com quantidade de pagamentos inesperada");
      JsonObject payment = payments.get(0).getAsJsonObject();
      JsonObject method = payment.getAsJsonObject("payment_method");
      JsonObject result = new JsonObject();
      result.add("id", order.get("id"));
      result.add("external_reference", order.get("external_reference"));
      result.add("transaction_amount", order.get("total_amount"));
      result.add("currency_id", order.get("currency"));
      result.add("payment_method_id", method.get("id"));
      String status = order.get("status").getAsString();
      boolean paid =
          "processed".equals(status)
              && "processed".equals(payment.get("status").getAsString())
              && "accredited".equals(payment.get("status_detail").getAsString())
              && order
                      .get("total_paid_amount")
                      .getAsBigDecimal()
                      .compareTo(order.get("total_amount").getAsBigDecimal())
                  >= 0
              && payment
                      .get("amount")
                      .getAsBigDecimal()
                      .compareTo(order.get("total_amount").getAsBigDecimal())
                  == 0;
      result.addProperty(
          "status",
          paid
              ? "approved"
              : "expired".equals(status) || "canceled".equals(status)
                  ? "cancelled"
                  : "failed".equals(status) ? "rejected" : "pending");
      String url =
          method.has("ticket_url") && !method.get("ticket_url").isJsonNull()
              ? method.get("ticket_url").getAsString()
              : "";
      result.addProperty(
          "live_mode",
          !isTestAccount() && !url.startsWith("https://www.mercadopago.com.br/sandbox/"));
      JsonObject transaction = new JsonObject();
      transaction.addProperty("ticket_url", url);
      transaction.addProperty(
          "qr_code",
          method.has("qr_code") && !method.get("qr_code").isJsonNull()
              ? method.get("qr_code").getAsString()
              : "");
      JsonObject interaction = new JsonObject();
      interaction.add("transaction_data", transaction);
      result.add("point_of_interaction", interaction);
      return result;
    } catch (RuntimeException ex) {
      throw new IOException("Resposta de Orders inválida", ex);
    }
  }

  private JsonObject request(String method, String path, String key, JsonObject body)
      throws IOException {
    HttpURLConnection connection = (HttpURLConnection) new URL(baseUrl + path).openConnection();
    connection.setRequestMethod(method);
    connection.setConnectTimeout(10000);
    connection.setReadTimeout(15000);
    connection.setInstanceFollowRedirects(false);
    connection.setRequestProperty("Authorization", "Bearer " + token);
    connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
    if (key != null) connection.setRequestProperty("X-Idempotency-Key", key);
    try {
      if (body != null) {
        connection.setDoOutput(true);
        try (OutputStream out = connection.getOutputStream()) {
          out.write(body.toString().getBytes(StandardCharsets.UTF_8));
        }
      }
      int status = connection.getResponseCode();
      if (status < 200 || status >= 300) throw failure(connection, status);
      try (Reader reader =
          new InputStreamReader(connection.getInputStream(), StandardCharsets.UTF_8)) {
        return JsonParser.parseReader(reader).getAsJsonObject();
      } catch (RuntimeException ex) {
        throw new IOException("Resposta inválida do Mercado Pago", ex);
      }
    } finally {
      connection.disconnect();
    }
  }
}
