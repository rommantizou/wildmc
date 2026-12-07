package br.com.wildmc.core.shop;

import static org.junit.Assert.*;

import com.google.gson.*;
import com.sun.net.httpserver.*;
import java.io.*;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.junit.*;

public class OrdersClientTest {
  private HttpServer server;
  private MercadoPagoClient client;
  private JsonObject response, submitted;
  private String key;

  @Before
  public void start() throws Exception {
    response =
        JsonParser.parseString(
                "{\"id\":\"ORD123\",\"currency\":\"BRL\",\"external_reference\":\"order-1\",\"total_amount\":\"14.99\",\"total_paid_amount\":\"14.99\",\"status\":\"processed\",\"transactions\":{\"payments\":[{\"amount\":\"14.99\",\"status\":\"processed\",\"status_detail\":\"accredited\",\"payment_method\":{\"id\":\"pix\",\"qr_code\":\"pix-test-code\",\"ticket_url\":\"https://www.mercadopago.com.br/sandbox/payments/test\"}}]}}")
            .getAsJsonObject();
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/users/me", exchange -> send(exchange, "{\"tags\":[\"test_user\"]}"));
    server.createContext(
        "/v1/orders",
        exchange -> {
          if (exchange.getRequestMethod().equals("POST")) {
            key = exchange.getRequestHeaders().getFirst("X-Idempotency-Key");
            try (Reader reader =
                new InputStreamReader(exchange.getRequestBody(), StandardCharsets.UTF_8)) {
              submitted = JsonParser.parseReader(reader).getAsJsonObject();
            }
          }
          if (exchange.getRequestURI().getQuery() != null)
            send(exchange, "{\"data\":[{\"id\":\"ORD123\"}]}");
          else send(exchange, response.toString());
        });
    server.start();
    client =
        new MercadoPagoClient(
            "test-token", "http://127.0.0.1:" + server.getAddress().getPort(), true);
  }

  private void send(HttpExchange exchange, String body) throws IOException {
    byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
    exchange.sendResponseHeaders(200, bytes.length);
    try (OutputStream out = exchange.getResponseBody()) {
      out.write(bytes);
    }
  }

  @After
  public void stop() {
    server.stop(0);
  }

  @Test
  public void createsSandboxOrderWithStableReferenceAndExactAmount() throws Exception {
    ShopProduct product =
        new ShopProduct(
            "native-mensal",
            "native",
            "Native",
            "Mensal",
            30,
            new BigDecimal("14.99"),
            Collections.emptyList());
    JsonObject normalized =
        client.create("order-1", product, product.price, "test_payer@example.com", "unused");
    assertEquals("order-1", key);
    assertEquals("14.99", submitted.get("total_amount").getAsString());
    assertEquals("APRO", submitted.getAsJsonObject("payer").get("first_name").getAsString());
    assertEquals(
        "PT35M",
        submitted
            .getAsJsonObject("transactions")
            .getAsJsonArray("payments")
            .get(0)
            .getAsJsonObject()
            .get("expiration_time")
            .getAsString());
    assertEquals(
        "pix-test-code",
        normalized
            .getAsJsonObject("point_of_interaction")
            .getAsJsonObject("transaction_data")
            .get("qr_code")
            .getAsString());
  }

  @Test
  public void paidSandboxOrderDoesNotAuthorizeProductionDelivery() throws Exception {
    JsonObject payment = client.get("ORD123");
    assertEquals("approved", payment.get("status").getAsString());
    assertFalse(payment.get("live_mode").getAsBoolean());
    assertFalse(PaymentRules.allowDelivery(payment, false));
    assertTrue(PaymentRules.allowDelivery(payment, true));
    assertTrue(PaymentRules.matches(payment, "order-1", "ORD123", new BigDecimal("14.99"), true));
  }

  @Test
  public void underpaidOrderNeverBecomesApproved() throws Exception {
    response.addProperty("total_paid_amount", "14.98");
    assertEquals("pending", client.get("ORD123").get("status").getAsString());
  }

  @Test
  public void recoversOrderByExternalReference() throws Exception {
    response.addProperty("external_reference", "12345678-1234-1234-1234-123456789012");
    assertEquals(
        "ORD123", client.find("12345678-1234-1234-1234-123456789012").get("id").getAsString());
  }
}
