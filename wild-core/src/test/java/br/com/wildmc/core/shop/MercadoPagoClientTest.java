package br.com.wildmc.core.shop;

import static org.junit.Assert.*;

import com.google.gson.*;
import com.sun.net.httpserver.*;
import java.io.*;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.junit.Test;

public class MercadoPagoClientTest {
  @Test
  public void recognizesVerifiedTestAccount() throws Exception {
    HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext(
        "/users/me",
        exchange -> {
          byte[] response = "{\"tags\":[\"test_user\"]}".getBytes(StandardCharsets.UTF_8);
          exchange.sendResponseHeaders(200, response.length);
          try (OutputStream out = exchange.getResponseBody()) {
            out.write(response);
          }
        });
    server.start();
    try {
      MercadoPagoClient client =
          new MercadoPagoClient("test-token", "http://127.0.0.1:" + server.getAddress().getPort());
      assertTrue(client.isTestAccount());
    } finally {
      server.stop(0);
    }
  }

  @Test
  public void reportsApiCodeWithoutExposingResponseOrCredentials() throws Exception {
    HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext(
        "/v1/payments/123",
        exchange -> {
          byte[] response =
              "{\"error\":\"unauthorized\",\"message\":\"private-token buyer@example.com\",\"cause\":[{\"code\":7}]}"
                  .getBytes(StandardCharsets.UTF_8);
          exchange.sendResponseHeaders(401, response.length);
          try (OutputStream out = exchange.getResponseBody()) {
            out.write(response);
          }
        });
    server.start();
    try {
      MercadoPagoClient client =
          new MercadoPagoClient(
              "private-token", "http://127.0.0.1:" + server.getAddress().getPort());
      try {
        client.get("123");
        fail("Expected authentication failure");
      } catch (MercadoPagoClient.ApiException ex) {
        assertEquals(401, ex.status);
        assertTrue(ex.getMessage().contains("unauthorized,7"));
        assertFalse(ex.getMessage().contains("private-token"));
        assertFalse(ex.getMessage().contains("buyer@example.com"));
      }
    } finally {
      server.stop(0);
    }
  }

  @Test
  public void checksAccountBeforeAllowingTestPayerData() throws Exception {
    HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext(
        "/users/me",
        exchange -> {
          byte[] response = "{\"tags\":[\"normal\"]}".getBytes(StandardCharsets.UTF_8);
          exchange.sendResponseHeaders(200, response.length);
          try (OutputStream out = exchange.getResponseBody()) {
            out.write(response);
          }
        });
    server.start();
    try {
      MercadoPagoClient client =
          new MercadoPagoClient("test-token", "http://127.0.0.1:" + server.getAddress().getPort());
      assertFalse(client.isTestAccount());
    } finally {
      server.stop(0);
    }
  }

  @Test
  public void sendsExactPriceAndStableIdempotencyKey() throws Exception {
    HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    List<String> keys = new ArrayList<>();
    List<JsonObject> bodies = new ArrayList<>();
    server.createContext(
        "/v1/payments",
        exchange -> {
          keys.add(exchange.getRequestHeaders().getFirst("X-Idempotency-Key"));
          assertEquals("Bearer test-token", exchange.getRequestHeaders().getFirst("Authorization"));
          try (Reader reader =
              new InputStreamReader(exchange.getRequestBody(), StandardCharsets.UTF_8)) {
            bodies.add(JsonParser.parseReader(reader).getAsJsonObject());
          }
          byte[] response = "{\"id\":123}".getBytes(StandardCharsets.UTF_8);
          exchange.sendResponseHeaders(201, response.length);
          try (OutputStream out = exchange.getResponseBody()) {
            out.write(response);
          }
        });
    server.start();
    try {
      MercadoPagoClient client =
          new MercadoPagoClient("test-token", "http://127.0.0.1:" + server.getAddress().getPort());
      ShopProduct product =
          new ShopProduct(
              "native-mensal",
              "native",
              "§aNative",
              "Mensal",
              30,
              new BigDecimal("14.99"),
              Collections.emptyList());
      client.create(
          "same-order", product, product.price, "buyer@example.com", "2027-01-01T12:30:00Z");
      client.create(
          "same-order", product, product.price, "buyer@example.com", "2027-01-01T12:30:00Z");
      assertEquals(bodies.get(0), bodies.get(1));
      assertEquals(Arrays.asList("same-order", "same-order"), keys);
      assertEquals(
          new BigDecimal("14.99"), bodies.get(0).get("transaction_amount").getAsBigDecimal());
      assertEquals("pix", bodies.get(0).get("payment_method_id").getAsString());
      assertEquals("same-order", bodies.get(0).get("external_reference").getAsString());
      assertEquals(
          "buyer@example.com", bodies.get(0).getAsJsonObject("payer").get("email").getAsString());
    } finally {
      server.stop(0);
    }
  }
}
