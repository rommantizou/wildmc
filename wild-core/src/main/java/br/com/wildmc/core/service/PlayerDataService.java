package br.com.wildmc.core.service;

import br.com.wildmc.core.WildCorePlugin;
import java.io.*;
import java.sql.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.*;
import org.bukkit.event.player.*;

public final class PlayerDataService implements Listener {
  private final WildCorePlugin plugin;
  private final Map<UUID, Map<String, String>> cache = new ConcurrentHashMap<>();

  public PlayerDataService(WildCorePlugin plugin) throws SQLException {
    this.plugin = plugin;
    try (Connection db = plugin.database().openConnection();
        Statement sql = db.createStatement()) {
      sql.executeUpdate(
          "CREATE TABLE IF NOT EXISTS wild_player_data (player_uuid VARCHAR(36) NOT NULL, namespace"
              + " VARCHAR(32) NOT NULL, payload MEDIUMTEXT NOT NULL, PRIMARY"
              + " KEY(player_uuid,namespace)) CHARACTER SET utf8mb4");
    }
    Bukkit.getPluginManager().registerEvents(this, plugin);
  }

  private Map<String, String> read(UUID id) {
    Map<String, String> rows = new ConcurrentHashMap<>();
    try (Connection db = plugin.database().openConnection();
        PreparedStatement q =
            db.prepareStatement(
                "SELECT namespace,payload FROM wild_player_data WHERE player_uuid=?")) {
      q.setString(1, id.toString());
      try (ResultSet rs = q.executeQuery()) {
        while (rs.next()) rows.put(rs.getString(1), rs.getString(2));
      }
    } catch (SQLException ex) {
      throw new IllegalStateException("Falha ao carregar dados compartilhados", ex);
    }
    return rows;
  }

  @EventHandler(priority = EventPriority.LOWEST)
  public void login(AsyncPlayerPreLoginEvent event) {
    try {
      cache.put(event.getUniqueId(), read(event.getUniqueId()));
    } catch (RuntimeException ex) {
      event.disallow(
          AsyncPlayerPreLoginEvent.Result.KICK_OTHER,
          "§cNão foi possível carregar seus dados. Tente novamente.");
    }
  }

  @EventHandler
  public void quit(PlayerQuitEvent event) {
    cache.remove(event.getPlayer().getUniqueId());
  }

  public YamlConfiguration get(UUID id, String namespace) {
    String payload = cache.computeIfAbsent(id, this::read).get(namespace);
    YamlConfiguration yaml = new YamlConfiguration();
    if (payload != null)
      try {
        yaml.loadFromString(payload);
      } catch (Exception ex) {
        throw new IllegalStateException("Dados compartilhados inválidos", ex);
      }
    return yaml;
  }

  public void put(UUID id, String namespace, YamlConfiguration yaml) {
    String payload = yaml.saveToString();
    try (Connection db = plugin.database().openConnection();
        PreparedStatement q =
            db.prepareStatement(
                "INSERT INTO wild_player_data (player_uuid,namespace,payload) VALUES (?,?,?) ON"
                    + " DUPLICATE KEY UPDATE payload=VALUES(payload)")) {
      q.setString(1, id.toString());
      q.setString(2, namespace);
      q.setString(3, payload);
      q.executeUpdate();
      cache.computeIfAbsent(id, k -> new ConcurrentHashMap<>()).put(namespace, payload);
    } catch (SQLException ex) {
      throw new IllegalStateException("Falha ao salvar dados compartilhados", ex);
    }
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
      cache.clear();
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
