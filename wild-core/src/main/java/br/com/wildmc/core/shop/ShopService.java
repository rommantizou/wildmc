package br.com.wildmc.core.shop;

import br.com.wildmc.core.WildCorePlugin;
import com.google.gson.JsonObject;
import java.io.*;
import java.math.*;
import java.nio.charset.StandardCharsets;
import java.sql.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.BiConsumer;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.*;

public final class ShopService implements Listener {
  private final WildCorePlugin plugin;
  private final Map<String, ShopProduct> products = new LinkedHashMap<>();
  private final Map<String, BigDecimal> supporters = new HashMap<>();
  private final Map<UUID, String> customerEmails = new HashMap<>();
  private final String testPayerEmail;
  private final Map<UUID, Set<String>> ranks = new ConcurrentHashMap<>();
  private final Set<UUID> busy = ConcurrentHashMap.newKeySet();
  private final java.util.concurrent.atomic.AtomicBoolean polling =
      new java.util.concurrent.atomic.AtomicBoolean();
  private final ExecutorService worker =
      Executors.newSingleThreadExecutor(
          r -> {
            Thread thread = new Thread(r, "wild-shop");
            thread.setDaemon(true);
            return thread;
          });
  private final MercadoPagoClient client;
  private final boolean enabled;
  private final boolean clanTagsEnabled;

  public ShopService(WildCorePlugin plugin) throws Exception {
    this.plugin = plugin;
    File file = new File(plugin.getDataFolder(), "shop.yml");
    if (!file.exists()) plugin.saveResource("shop.yml", false);
    YamlConfiguration config;
    try (Reader reader = new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8)) {
      config = YamlConfiguration.loadConfiguration(reader);
    }
    try (Reader reader =
        new InputStreamReader(plugin.getResource("shop.yml"), StandardCharsets.UTF_8)) {
      YamlConfiguration defaults = YamlConfiguration.loadConfiguration(reader);
      boolean changed = false;
      for (String key : defaults.getKeys(true)) {
        if (!defaults.isConfigurationSection(key) && !config.contains(key)) {
          config.set(key, defaults.get(key));
          changed = true;
        }
      }
      if (changed)
        java.nio.file.Files.write(
            file.toPath(), config.saveToString().getBytes(StandardCharsets.UTF_8));
    }
    String token =
        System.getenv(
            config.getString("mercado-pago.token-environment", "WILD_MERCADO_PAGO_TOKEN"));
    if (token == null || token.trim().isEmpty())
      token = config.getString("mercado-pago.access-token", "");
    enabled = config.getBoolean("enabled", false) && !token.trim().isEmpty();
    clanTagsEnabled = config.getBoolean("clan-tags-enabled", false);
    testPayerEmail = config.getString("mercado-pago.test-payer-email", "");
    ConfigurationSection customers = config.getConfigurationSection("customer-emails");
    if (customers != null)
      for (String id : customers.getKeys(false))
        customerEmails.put(UUID.fromString(id), customers.getString(id));
    client =
        new MercadoPagoClient(
            token,
            "https://api.mercadopago.com",
            "orders".equals(config.getString("mercado-pago.api", "orders")));
    ConfigurationSection catalog = config.getConfigurationSection("products");
    if (catalog != null)
      for (String id : catalog.getKeys(false)) {
        ConfigurationSection entry = catalog.getConfigurationSection(id);
        String rank = entry.getString("rank", "");
        if (!Arrays.asList(
                "native",
                "wild",
                "savage",
                "clan:emerald",
                "clan:sapphire",
                "clan:diamond",
                "clan:ruby",
                "clan:amethyst")
            .contains(rank)) throw new IllegalArgumentException("Rank da loja inválido: " + id);
        BigDecimal price =
            new BigDecimal(entry.getString("price")).setScale(2, RoundingMode.UNNECESSARY);
        int days = entry.getInt("days");
        if (price.signum() <= 0 || days < 0)
          throw new IllegalArgumentException("Produto inválido: " + id);
        List<String> benefits = new ArrayList<>();
        for (String line : entry.getStringList("benefits")) benefits.add(color(line));
        products.put(
            id,
            new ShopProduct(
                id,
                rank,
                color(entry.getString("name")),
                entry.getString("term"),
                days,
                price,
                benefits));
      }
    ConfigurationSection codes = config.getConfigurationSection("supporters");
    if (codes != null)
      for (String code : codes.getKeys(false)) {
        BigDecimal discount = new BigDecimal(codes.getString(code));
        if (discount.signum() < 0 || discount.compareTo(new BigDecimal("99")) > 0)
          throw new IllegalArgumentException("Desconto inválido");
        supporters.put(code.toLowerCase(Locale.ROOT), discount);
      }
    try (Connection db = plugin.database().openConnection();
        Statement statement = db.createStatement()) {
      statement.executeUpdate(
          "CREATE TABLE IF NOT EXISTS wild_shop_orders (reference VARCHAR(36) PRIMARY KEY,"
              + " player_uuid VARCHAR(36) NOT NULL, product VARCHAR(64) NOT NULL, rank_id"
              + " VARCHAR(16) NOT NULL, days INT NOT NULL, amount DECIMAL(10,2) NOT NULL, supporter"
              + " VARCHAR(32) NOT NULL, payment_id VARCHAR(64), status VARCHAR(24) NOT NULL,"
              + " fulfilled BOOLEAN NOT NULL DEFAULT FALSE, created_at BIGINT NOT NULL)");
      statement.executeUpdate(
          "CREATE TABLE IF NOT EXISTS wild_shop_ranks (player_uuid VARCHAR(36) NOT NULL, rank_id"
              + " VARCHAR(16) NOT NULL, expires_at BIGINT NOT NULL, PRIMARY KEY(player_uuid,"
              + " rank_id))");
      try {
        statement.executeUpdate(
            "ALTER TABLE wild_shop_orders ADD COLUMN origin_port INT NOT NULL DEFAULT 0");
      } catch (SQLException ex) {
        if (ex.getErrorCode() != 1060) throw ex;
      }
    }
  }

  public void start() {
    Bukkit.getPluginManager().registerEvents(this, plugin);
    Bukkit.getScheduler()
        .runTaskTimer(
            plugin,
            () -> {
              if (!polling.compareAndSet(false, true)) return;
              List<UUID> online = new ArrayList<>();
              for (Player player : Bukkit.getOnlinePlayers()) online.add(player.getUniqueId());
              worker.execute(
                  () -> {
                    try {
                      if (enabled) {
                        recover();
                        poll();
                      }
                      for (UUID id : online) refresh(id);
                    } finally {
                      polling.set(false);
                    }
                  });
            },
            20L,
            300L);
  }

  public Collection<ShopProduct> products() {
    return Collections.unmodifiableCollection(products.values());
  }

  public ShopProduct product(String id) {
    return products.get(id);
  }

  public boolean enabled() {
    return enabled;
  }

  public boolean available(String productId) {
    ShopProduct product = products.get(productId);
    return enabled && product != null && (!product.isClanTag() || clanTagsEnabled);
  }

  public boolean validSupporter(String code) {
    return supporters.containsKey(code.toLowerCase(Locale.ROOT));
  }

  public BigDecimal amount(ShopProduct product, String supporter) {
    BigDecimal discount =
        supporters.getOrDefault(supporter.toLowerCase(Locale.ROOT), BigDecimal.ZERO);
    return product
        .price
        .multiply(BigDecimal.ONE.subtract(discount.movePointLeft(2)))
        .setScale(2, RoundingMode.HALF_UP);
  }

  public boolean hasRank(UUID player, String rank) {
    Set<String> owned = ranks.getOrDefault(player, Collections.emptySet());
    return owned.contains(rank)
        || (rank.equals("native") && (owned.contains("wild") || owned.contains("savage")))
        || (rank.equals("wild") && owned.contains("savage"));
  }

  public boolean hasClanTag(UUID player, String tag) {
    return ranks
        .getOrDefault(player, Collections.emptySet())
        .contains("clan:" + tag.toLowerCase(Locale.ROOT));
  }

  public void orders(UUID player, int page, BiConsumer<List<Order>, String> callback) {
    if (page < 0 || page > 100000) throw new IllegalArgumentException("Página inválida");
    worker.execute(
        () -> {
          List<Order> orders = new ArrayList<>();
          String error = null;
          try (Connection db = plugin.database().openConnection();
              PreparedStatement query =
                  db.prepareStatement(
                      "SELECT reference,product,amount,status,created_at FROM wild_shop_orders"
                          + " WHERE player_uuid=? ORDER BY created_at DESC,reference LIMIT 28"
                          + " OFFSET ?")) {
            query.setString(1, player.toString());
            query.setInt(2, page * 27);
            try (ResultSet result = query.executeQuery()) {
              while (result.next())
                orders.add(
                    new Order(
                        result.getString(1),
                        result.getString(2),
                        result.getBigDecimal(3),
                        result.getString(4),
                        result.getLong(5)));
            }
          } catch (SQLException ex) {
            error = "§cNão foi possível carregar seus pedidos.";
          }
          String message = error;
          if (plugin.isEnabled())
            Bukkit.getScheduler().runTask(plugin, () -> callback.accept(orders, message));
        });
  }

  public static final class Order {
    public final String reference, product, status;
    public final BigDecimal amount;
    public final long createdAt;

    Order(String reference, String product, BigDecimal amount, String status, long createdAt) {
      this.reference = reference;
      this.product = product;
      this.amount = amount;
      this.status = status;
      this.createdAt = createdAt;
    }
  }

  public void checkout(
      Player player, String productId, String supporter, BiConsumer<Payment, String> callback) {
    if (!available(productId)) {
      callback.accept(null, "§cA loja está temporariamente indisponível.");
      return;
    }
    ShopProduct product = products.get(productId);
    if (!supporter.isEmpty() && !validSupporter(supporter)) {
      callback.accept(null, "§cCódigo de apoiador inválido.");
      return;
    }
    UUID uuid = player.getUniqueId();
    if (!busy.add(uuid)) {
      callback.accept(null, "§eAguarde a geração do seu pagamento.");
      return;
    }
    BigDecimal amount = amount(product, supporter);
    worker.execute(
        () -> {
          Payment result = null;
          String error = null;
          String reference = UUID.randomUUID().toString();
          try {
            String email = customerEmails.getOrDefault(uuid, "");
            if (email.isEmpty() && !testPayerEmail.isEmpty() && client.isTestAccount())
              email = testPayerEmail;
            if (email.length() > 254
                || !email.matches("[^\\s@]{1,64}@[^\\s@]{1,189}\\.[^\\s@]{2,20}")) {
              throw new IllegalStateException(
                  "Dados do comprador ausentes; configure customer-emails ou o pagador de"
                      + " homologação para uma conta de teste");
            }
            try (Connection db = plugin.database().openConnection();
                PreparedStatement insert =
                    db.prepareStatement(
                        "INSERT INTO wild_shop_orders"
                            + " (reference,player_uuid,product,rank_id,days,amount,supporter,status,created_at,origin_port)"
                            + " VALUES (?,?,?,?,?,?,?,'creating',?,?)")) {
              insert.setString(1, reference);
              insert.setString(2, uuid.toString());
              insert.setString(3, product.id);
              insert.setString(4, product.rank);
              insert.setInt(5, product.days);
              insert.setBigDecimal(6, amount);
              insert.setString(7, supporter);
              insert.setLong(8, System.currentTimeMillis());
              insert.setInt(9, Bukkit.getPort());
              insert.executeUpdate();
            }
            JsonObject response = null;
            IOException failure = null;
            String expires =
                java.time.OffsetDateTime.now(java.time.ZoneOffset.UTC).plusMinutes(35).toString();
            for (int attempt = 0; attempt < 2 && response == null; attempt++) {
              try {
                response = client.create(reference, product, amount, email, expires);
              } catch (IOException ex) {
                failure = ex;
                if (ex instanceof MercadoPagoClient.ApiException
                    && ((MercadoPagoClient.ApiException) ex).status < 500) break;
              }
            }
            if (response == null) throw failure;
            String paymentId = response.get("id").getAsString();
            try (Connection db = plugin.database().openConnection();
                PreparedStatement update =
                    db.prepareStatement(
                        "UPDATE wild_shop_orders SET payment_id=?,status='pending' WHERE"
                            + " reference=?")) {
              update.setString(1, paymentId);
              update.setString(2, reference);
              update.executeUpdate();
            }
            JsonObject transaction =
                response
                    .getAsJsonObject("point_of_interaction")
                    .getAsJsonObject("transaction_data");
            result =
                new Payment(
                    paymentId,
                    transaction.get("qr_code").getAsString(),
                    transaction.get("ticket_url").getAsString(),
                    product,
                    amount);
          } catch (Exception ex) {
            plugin
                .getLogger()
                .warning(
                    "Falha ao gerar Pix (pedido "
                        + reference
                        + "): "
                        + (ex instanceof MercadoPagoClient.ApiException
                                || ex instanceof IllegalStateException
                            ? ex.getMessage()
                            : ex.getClass().getSimpleName()));
            if (ex instanceof MercadoPagoClient.ApiException
                && ((MercadoPagoClient.ApiException) ex).status < 500) {
              try (Connection db = plugin.database().openConnection();
                  PreparedStatement update =
                      db.prepareStatement(
                          "UPDATE wild_shop_orders SET status='failed' WHERE reference=? AND"
                              + " payment_id IS NULL")) {
                update.setString(1, reference);
                update.executeUpdate();
              } catch (SQLException ignored) {
              }
            }
            error = "§cNão foi possível gerar o Pix. Tente novamente mais tarde.";
            if (ex instanceof MercadoPagoClient.ApiException
                && ((MercadoPagoClient.ApiException) ex).status == 401)
              error = "§cA loja está com um problema de autenticação. Avise a equipe.";
          } finally {
            busy.remove(uuid);
          }
          Payment payment = result;
          String message = error;
          if (plugin.isEnabled())
            Bukkit.getScheduler()
                .runTask(
                    plugin,
                    () -> {
                      if (player.isOnline()) callback.accept(payment, message);
                    });
        });
  }

  private void poll() {
    try (Connection db = plugin.database().openConnection();
        PreparedStatement select =
            db.prepareStatement(
                "SELECT reference,payment_id FROM wild_shop_orders WHERE payment_id IS NOT NULL AND"
                    + " fulfilled=FALSE AND (origin_port=0 OR origin_port="
                    + Bukkit.getPort()
                    + ") AND status IN ('pending','approved') ORDER BY created_at"
                    + " LIMIT 30");
        ResultSet rows = select.executeQuery()) {
      while (rows.next()) {
        try {
          JsonObject response = client.get(rows.getString("payment_id"));
          settle(rows.getString("reference"), response);
        } catch (Exception ex) {
          plugin
              .getLogger()
              .warning(
                  "Não foi possível consultar um pagamento da loja: "
                      + ex.getClass().getSimpleName());
        }
      }
    } catch (SQLException ex) {
      plugin.getLogger().warning("Falha ao consultar pedidos da loja.");
    }
  }

  private void recover() {
    try (Connection db = plugin.database().openConnection();
        PreparedStatement select =
            db.prepareStatement(
                "SELECT reference FROM wild_shop_orders WHERE status='creating' AND payment_id IS"
                    + " NULL AND created_at<? ORDER BY created_at LIMIT 10")) {
      select.setLong(1, System.currentTimeMillis() - 60000);
      try (ResultSet rows = select.executeQuery()) {
        while (rows.next()) {
          String reference = rows.getString(1);
          try {
            JsonObject payment = client.find(reference);
            if (payment == null) continue;
            try (PreparedStatement update =
                db.prepareStatement(
                    "UPDATE wild_shop_orders SET payment_id=?,status='pending' WHERE reference=?"
                        + " AND payment_id IS NULL")) {
              update.setString(1, payment.get("id").getAsString());
              update.setString(2, reference);
              update.executeUpdate();
            }
          } catch (IOException ex) {
            plugin.getLogger().warning("Não foi possível recuperar o pedido " + reference);
          }
        }
      }
    } catch (SQLException ex) {
      plugin.getLogger().warning("Falha ao recuperar pedidos da loja.");
    }
  }

  private void settle(String reference, JsonObject payment) throws SQLException {
    String status = payment.get("status").getAsString();
    try (Connection db = plugin.database().openConnection()) {
      db.setAutoCommit(false);
      try (PreparedStatement select =
          db.prepareStatement("SELECT * FROM wild_shop_orders WHERE reference=? FOR UPDATE")) {
        select.setString(1, reference);
        try (ResultSet order = select.executeQuery()) {
          if (!order.next() || order.getBoolean("fulfilled")) {
            db.rollback();
            return;
          }
          if (!PaymentRules.matches(
              payment,
              reference,
              order.getString("payment_id"),
              order.getBigDecimal("amount"),
              true)) {
            db.rollback();
            return;
          }
          UUID uuid = UUID.fromString(order.getString("player_uuid"));
          String productName =
              products.get(order.getString("product")) == null
                  ? order.getString("product")
                  : products.get(order.getString("product")).name;
          int planDays = order.getInt("days");
          boolean clanTag = order.getString("rank_id").startsWith("clan:");
          boolean deliver =
              PaymentRules.allowDelivery(
                  payment, plugin.getConfig().getBoolean("shop-allow-test-delivery", false));
          if (status.equals("approved") && deliver) {
            try (PreparedStatement grant =
                db.prepareStatement(
                    "INSERT INTO wild_shop_ranks (player_uuid,rank_id,expires_at) VALUES (?,?,?) ON"
                        + " DUPLICATE KEY UPDATE expires_at=IF(expires_at=0 OR"
                        + " VALUES(expires_at)=0,0,GREATEST(expires_at,?)+?)")) {
              long duration = order.getInt("days") * 86400000L;
              grant.setString(1, order.getString("player_uuid"));
              grant.setString(2, order.getString("rank_id"));
              grant.setLong(3, duration == 0 ? 0 : System.currentTimeMillis() + duration);
              grant.setLong(4, System.currentTimeMillis());
              grant.setLong(5, duration);
              grant.executeUpdate();
            }
          }
          try (PreparedStatement update =
              db.prepareStatement(
                  "UPDATE wild_shop_orders SET status=?,fulfilled=? WHERE reference=?")) {
            update.setString(1, status.equals("approved") && !deliver ? "test_approved" : status);
            update.setBoolean(2, status.equals("approved") && deliver);
            update.setString(3, reference);
            update.executeUpdate();
          }
          db.commit();
          if (status.equals("approved") && deliver) {
            refresh(uuid);
            if (plugin.isEnabled())
              Bukkit.getScheduler()
                  .runTask(
                      plugin,
                      () -> {
                        Player player = Bukkit.getPlayer(uuid);
                        Bukkit.getPluginManager().callEvent(new PaymentApprovedEvent(uuid));
                        if (player != null) {
                          String[] receipt = {
                            "",
                            "§a_____________________________________________________",
                            "§a§lCOMPRA APROVADA!",
                            "",
                            "§fObrigado por apoiar a §2§lWILD§f!",
                            "§fProduto: §a" + productName,
                            "§fPlano: §e" + (planDays == 0 ? "Vitalício" : planDays + " dias"),
                            "",
                            clanTag
                                ? "§aSua clan tag foi desbloqueada!"
                                : "§aSua tag foi liberada!",
                            clanTag ? "" : "§fSelecione usando §e/tag§f.",
                            "§a_____________________________________________________",
                            ""
                          };
                          for (String line : receipt) player.sendMessage(centerChat(line));
                          for (int delay : new int[] {0, 8, 16}) {
                            Bukkit.getScheduler()
                                .runTaskLater(
                                    plugin,
                                    () -> {
                                      for (Player viewer : Bukkit.getOnlinePlayers()) {
                                        viewer.playSound(
                                            viewer.getLocation(),
                                            org.bukkit.Sound.FIREWORK_BLAST,
                                            0.7f,
                                            1.0f);
                                        viewer.playSound(
                                            viewer.getLocation(),
                                            org.bukkit.Sound.FIREWORK_TWINKLE,
                                            0.5f,
                                            1.2f);
                                      }
                                    },
                                    delay);
                          }
                        }
                      });
          }
        }
      } catch (SQLException | RuntimeException ex) {
        db.rollback();
        throw ex;
      }
    }
  }

  private void refresh(UUID player) {
    Set<String> active = new HashSet<>();
    try (Connection db = plugin.database().openConnection();
        PreparedStatement query =
            db.prepareStatement(
                "SELECT rank_id FROM wild_shop_ranks WHERE player_uuid=? AND (expires_at=0 OR"
                    + " expires_at>?)")) {
      query.setString(1, player.toString());
      query.setLong(2, System.currentTimeMillis());
      try (ResultSet result = query.executeQuery()) {
        while (result.next()) active.add(result.getString(1));
      }
      ranks.put(player, active);
    } catch (SQLException ex) {
      ranks.remove(player);
      plugin.getLogger().warning("Falha ao consultar ranks da loja.");
    }
  }

  @EventHandler
  public void join(PlayerJoinEvent event) {
    UUID id = event.getPlayer().getUniqueId();
    worker.execute(() -> refresh(id));
  }

  @EventHandler
  public void quit(PlayerQuitEvent event) {
    ranks.remove(event.getPlayer().getUniqueId());
  }

  public void close() {
    worker.shutdownNow();
    ranks.clear();
  }

  private static String color(String text) {
    return ChatColor.translateAlternateColorCodes('&', text);
  }

  private static String centerChat(String text) {
    int width = 0;
    boolean bold = false;
    for (int i = 0; i < text.length(); i++) {
      char c = text.charAt(i);
      if (c == '§' && i + 1 < text.length()) {
        char code = Character.toLowerCase(text.charAt(++i));
        if (code == 'l') bold = true;
        else if (code == 'r' || "0123456789abcdef".indexOf(code) >= 0) bold = false;
        continue;
      }
      int glyph = 5;
      if ("il.,:;!|'".indexOf(c) >= 0) glyph = 1;
      else if ("It[]() \"".indexOf(c) >= 0) glyph = 3;
      else if ("fk<>".indexOf(c) >= 0) glyph = 4;
      else if ("@~".indexOf(c) >= 0) glyph = 6;
      width += glyph + 1 + (bold && c != ' ' ? 1 : 0);
    }
    int spaces = Math.max(0, (320 - width) / 8);
    StringBuilder centered = new StringBuilder();
    for (int i = 0; i < spaces; i++) centered.append(' ');
    return centered.append(text).toString();
  }

  public static final class PaymentApprovedEvent extends org.bukkit.event.Event {
    private static final org.bukkit.event.HandlerList HANDLERS = new org.bukkit.event.HandlerList();
    public final UUID playerId;

    public PaymentApprovedEvent(UUID playerId) {
      this.playerId = playerId;
    }

    @Override
    public org.bukkit.event.HandlerList getHandlers() {
      return HANDLERS;
    }

    public static org.bukkit.event.HandlerList getHandlerList() {
      return HANDLERS;
    }
  }

  public static final class Payment {
    public final String id, code, url;
    public final ShopProduct product;
    public final BigDecimal amount;

    Payment(String id, String code, String url, ShopProduct product, BigDecimal amount) {
      this.id = id;
      this.code = code;
      this.url = url;
      this.product = product;
      this.amount = amount;
    }
  }
}
