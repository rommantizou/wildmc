package br.com.wildmc.core.database;

import java.sql.*;
import java.util.*;
import java.util.function.Consumer;
import org.bukkit.configuration.file.YamlConfiguration;

public final class PlayerDataRepository {
  @FunctionalInterface
  public interface Connections {
    Connection open() throws SQLException;
  }

  private final Connections connections;

  public PlayerDataRepository(Connections connections) {
    this.connections = connections;
  }

  public Map<String, String> read(UUID player) throws SQLException {
    Map<String, String> values = new HashMap<>();
    try (Connection db = connections.open();
        PreparedStatement query =
            db.prepareStatement(
                "SELECT namespace,payload FROM wild_player_data WHERE player_uuid=?")) {
      query.setString(1, player.toString());
      try (ResultSet rows = query.executeQuery()) {
        while (rows.next()) values.put(rows.getString(1), rows.getString(2));
      }
    }
    return values;
  }

  public String update(UUID player, String namespace, Consumer<YamlConfiguration> change)
      throws SQLException {
    try (Connection db = connections.open()) {
      db.setAutoCommit(false);
      try {
        try (PreparedStatement insert =
            db.prepareStatement(
                "INSERT INTO wild_player_data (player_uuid,namespace,payload) VALUES (?,?,'')"
                    + " ON DUPLICATE KEY UPDATE player_uuid=VALUES(player_uuid)")) {
          insert.setString(1, player.toString());
          insert.setString(2, namespace);
          insert.executeUpdate();
        }
        YamlConfiguration data;
        try (PreparedStatement query =
            db.prepareStatement(
                "SELECT payload FROM wild_player_data WHERE player_uuid=? AND namespace=? FOR"
                    + " UPDATE")) {
          query.setString(1, player.toString());
          query.setString(2, namespace);
          try (ResultSet row = query.executeQuery()) {
            if (!row.next()) throw new SQLException("Dados do jogador não encontrados.");
            data = decode(row.getString(1));
          }
        }
        change.accept(data);
        String payload = data.saveToString();
        try (PreparedStatement update =
            db.prepareStatement(
                "UPDATE wild_player_data SET payload=? WHERE player_uuid=? AND namespace=?")) {
          update.setString(1, payload);
          update.setString(2, player.toString());
          update.setString(3, namespace);
          update.executeUpdate();
        }
        db.commit();
        return payload;
      } catch (SQLException | RuntimeException exception) {
        try {
          db.rollback();
        } catch (SQLException rollback) {
          exception.addSuppressed(rollback);
        }
        throw exception;
      }
    }
  }

  public static YamlConfiguration decode(String payload) {
    YamlConfiguration data = new YamlConfiguration();
    if (payload != null) {
      try {
        data.loadFromString(payload);
      } catch (Exception exception) {
        throw new IllegalStateException("Dados compartilhados inválidos", exception);
      }
    }
    return data;
  }
}
