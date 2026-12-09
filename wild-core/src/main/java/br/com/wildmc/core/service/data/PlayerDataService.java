package br.com.wildmc.core.service.data;

import br.com.wildmc.core.WildCorePlugin;
import br.com.wildmc.core.database.PlayerDataRepository;
import br.com.wildmc.core.database.PlayerDataStore;
import java.io.*;
import java.sql.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Function;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.*;
import org.bukkit.event.player.*;

public final class PlayerDataService implements Listener, AutoCloseable {
  private final WildCorePlugin plugin;
  private final PlayerDataStore store;
  private final List<Function<org.bukkit.entity.Player, CompletableFuture<Void>>> transferHooks =
      new ArrayList<>();

  public PlayerDataService(WildCorePlugin plugin) throws SQLException {
    this.plugin = plugin;
    try (Connection db = plugin.database().openConnection();
        Statement sql = db.createStatement()) {
      sql.executeUpdate(
          "CREATE TABLE IF NOT EXISTS wild_player_data (player_uuid VARCHAR(36) NOT NULL, namespace"
              + " VARCHAR(32) NOT NULL, payload MEDIUMTEXT NOT NULL, PRIMARY"
              + " KEY(player_uuid,namespace)) ENGINE=InnoDB CHARACTER SET utf8mb4");
    }
    store =
        new PlayerDataStore(
            new PlayerDataRepository(plugin.database()::openConnection),
            (id, exception) -> {
              plugin
                  .getLogger()
                  .log(java.util.logging.Level.SEVERE, "Falha ao salvar dados de " + id, exception);
              if (plugin.isEnabled())
                Bukkit.getScheduler()
                    .runTask(
                        plugin,
                        () -> {
                          org.bukkit.entity.Player player = Bukkit.getPlayer(id);
                          if (player != null)
                            player.kickPlayer("§cNão foi possível salvar seus dados. Reconecte.");
                        });
            });
    for (org.bukkit.entity.Player player : Bukkit.getOnlinePlayers())
      store.load(player.getUniqueId()).join();
    Bukkit.getPluginManager().registerEvents(this, plugin);
  }

  @EventHandler(priority = EventPriority.LOWEST)
  public void login(AsyncPlayerPreLoginEvent event) {
    try {
      store.load(event.getUniqueId()).join();
    } catch (RuntimeException ex) {
      event.disallow(
          AsyncPlayerPreLoginEvent.Result.KICK_OTHER,
          "§cNão foi possível carregar seus dados. Tente novamente.");
    }
  }

  @EventHandler(priority = EventPriority.MONITOR)
  public void rejected(AsyncPlayerPreLoginEvent event) {
    if (event.getLoginResult() != AsyncPlayerPreLoginEvent.Result.ALLOWED)
      store.evict(event.getUniqueId());
  }

  @EventHandler(priority = EventPriority.MONITOR)
  public void rejected(PlayerLoginEvent event) {
    if (event.getResult() != PlayerLoginEvent.Result.ALLOWED)
      store.evict(event.getPlayer().getUniqueId());
  }

  @EventHandler(priority = EventPriority.MONITOR)
  public void quit(PlayerQuitEvent event) {
    store.evict(event.getPlayer().getUniqueId());
  }

  public YamlConfiguration get(UUID id, String namespace) {
    return store.get(id, namespace);
  }

  public void put(UUID id, String namespace, YamlConfiguration yaml) {
    save(id, namespace, yaml);
  }

  public CompletableFuture<Void> save(UUID id, String namespace, YamlConfiguration yaml) {
    String payload = yaml.saveToString();
    return update(
        id,
        namespace,
        data -> {
          for (String key : new ArrayList<>(data.getKeys(false))) data.set(key, null);
          YamlConfiguration replacement = PlayerDataRepository.decode(payload);
          for (Map.Entry<String, Object> entry : replacement.getValues(true).entrySet())
            if (!(entry.getValue() instanceof org.bukkit.configuration.ConfigurationSection))
              data.set(entry.getKey(), entry.getValue());
        });
  }

  public CompletableFuture<Void> update(
      UUID id, String namespace, Consumer<YamlConfiguration> change) {
    return store.update(id, namespace, change);
  }

  public CompletableFuture<Void> set(UUID id, String namespace, String path, Object value) {
    YamlConfiguration snapshot = new YamlConfiguration();
    snapshot.set("value", value);
    String encoded = snapshot.saveToString();
    return update(
        id, namespace, data -> data.set(path, PlayerDataRepository.decode(encoded).get("value")));
  }

  public CompletableFuture<Void> flush() {
    return store.flush();
  }

  public Runnable onTransfer(Function<org.bukkit.entity.Player, CompletableFuture<Void>> hook) {
    transferHooks.add(hook);
    return () -> transferHooks.remove(hook);
  }

  public CompletableFuture<Void> prepareTransfer(org.bukkit.entity.Player player) {
    List<CompletableFuture<Void>> tasks = new ArrayList<>();
    for (Function<org.bukkit.entity.Player, CompletableFuture<Void>> hook :
        new ArrayList<>(transferHooks)) tasks.add(hook.apply(player));
    return CompletableFuture.allOf(tasks.toArray(new CompletableFuture<?>[0]))
        .thenCompose(ignored -> store.flush(player.getUniqueId()));
  }

  public CompletableFuture<Map<String, Long>> academyStatsAsync(UUID id) {
    return store.submit(() -> academyStats(id));
  }

  @Override
  public void close() {
    store.close();
  }

  public void migrate(File file, String namespace) {
    if (!file.isFile()) return;
    YamlConfiguration old = YamlConfiguration.loadConfiguration(file);
    try (Connection db = plugin.database().openConnection();
        PreparedStatement q =
            db.prepareStatement(
                "INSERT IGNORE INTO wild_player_data (player_uuid,namespace,payload) VALUES"
                    + " (?,?,?)")) {
      for (String key : old.getKeys(false)) {
        UUID id;
        try {
          id = UUID.fromString(key);
        } catch (IllegalArgumentException ex) {
          continue;
        }
        YamlConfiguration row = new YamlConfiguration();
        if (old.isConfigurationSection(key))
          for (Map.Entry<String, Object> e :
              old.getConfigurationSection(key).getValues(true).entrySet()) {
            if (!(e.getValue() instanceof org.bukkit.configuration.ConfigurationSection))
              row.set(e.getKey(), e.getValue());
          }
        else row.set("value", old.get(key));
        q.setString(1, id.toString());
        q.setString(2, namespace);
        q.setString(3, row.saveToString());
        q.addBatch();
      }
      q.executeBatch();
    } catch (SQLException ex) {
      throw new IllegalStateException("Falha ao migrar dados locais", ex);
    }
  }

  public Map<String, Long> academyStats(UUID id) {
    Map<String, Long> values = new HashMap<>();
    try (Connection db = plugin.database().openConnection();
        PreparedStatement q =
            db.prepareStatement(
                "SELECT kills,deaths,killstreak,coins FROM wild_academy_stats WHERE"
                    + " player_uuid=?")) {
      q.setString(1, id.toString());
      try (ResultSet row = q.executeQuery()) {
        if (row.next()) {
          values.put("kills", row.getLong(1));
          values.put("deaths", row.getLong(2));
          values.put("killstreak", row.getLong(3));
          values.put("coins", row.getLong(4));
        }
      }
    } catch (SQLException ex) {
      if (ex.getErrorCode() != 1146)
        throw new IllegalStateException("Falha ao consultar estatísticas", ex);
    }
    return values;
  }
}
