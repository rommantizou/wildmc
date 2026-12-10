package br.com.wildmc.core.database;

import java.sql.*;
import java.util.*;

public final class OperatorRepository {
  private final PlayerDataRepository.Connections connections;

  public OperatorRepository(PlayerDataRepository.Connections connections) {
    this.connections = connections;
  }

  public void initialize() throws SQLException {
    try (Connection db = connections.open();
        Statement sql = db.createStatement()) {
      sql.executeUpdate(
          "CREATE TABLE IF NOT EXISTS wild_network_operators (player_uuid VARCHAR(36) PRIMARY KEY,"
              + " player_name VARCHAR(16) NOT NULL, enabled BOOLEAN NOT NULL)");
    }
  }

  public void remember(UUID id, String name) throws SQLException {
    try (Connection db = connections.open();
        PreparedStatement sql =
            db.prepareStatement(
                "INSERT INTO wild_players(uuid,name,first_seen,last_seen) VALUES(?,?,?,?) ON"
                    + " DUPLICATE KEY UPDATE name=VALUES(name),last_seen=VALUES(last_seen)")) {
      sql.setString(1, id.toString());
      sql.setString(2, name);
      long now = System.currentTimeMillis();
      sql.setLong(3, now);
      sql.setLong(4, now);
      sql.executeUpdate();
    }
  }

  public UUID resolve(String name) throws SQLException {
    try (Connection db = connections.open();
        PreparedStatement sql =
            db.prepareStatement(
                "SELECT uuid FROM wild_players WHERE LOWER(name)=? ORDER BY last_seen DESC,uuid"
                    + " LIMIT 1")) {
      sql.setString(1, name.toLowerCase(Locale.ROOT));
      try (ResultSet row = sql.executeQuery()) {
        return row.next() ? UUID.fromString(row.getString(1)) : null;
      }
    }
  }

  public void importLocal(UUID id, String name) throws SQLException {
    remember(id, name);
    try (Connection db = connections.open();
        PreparedStatement sql =
            db.prepareStatement(
                "INSERT INTO wild_network_operators(player_uuid,player_name,enabled)"
                    + " VALUES(?,?,TRUE) ON DUPLICATE KEY UPDATE"
                    + " player_uuid=VALUES(player_uuid)")) {
      sql.setString(1, id.toString());
      sql.setString(2, name);
      sql.executeUpdate();
    }
  }

  public void set(UUID id, String name, boolean enabled) throws SQLException {
    try (Connection db = connections.open();
        PreparedStatement sql =
            db.prepareStatement(
                "INSERT INTO wild_network_operators(player_uuid,player_name,enabled) VALUES(?,?,?)"
                    + " ON DUPLICATE KEY UPDATE"
                    + " player_name=VALUES(player_name),enabled=VALUES(enabled)")) {
      sql.setString(1, id.toString());
      sql.setString(2, name);
      sql.setBoolean(3, enabled);
      sql.executeUpdate();
    }
  }

  public boolean enabled(UUID id) throws SQLException {
    try (Connection db = connections.open();
        PreparedStatement sql =
            db.prepareStatement("SELECT enabled FROM wild_network_operators WHERE player_uuid=?")) {
      sql.setString(1, id.toString());
      try (ResultSet row = sql.executeQuery()) {
        return row.next() && row.getBoolean(1);
      }
    }
  }

  public Map<UUID, Boolean> all() throws SQLException {
    Map<UUID, Boolean> operators = new LinkedHashMap<>();
    try (Connection db = connections.open();
        Statement sql = db.createStatement();
        ResultSet rows =
            sql.executeQuery("SELECT player_uuid,enabled FROM wild_network_operators")) {
      while (rows.next()) operators.put(UUID.fromString(rows.getString(1)), rows.getBoolean(2));
    }
    return operators;
  }
}
