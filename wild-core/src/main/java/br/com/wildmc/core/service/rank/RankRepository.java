package br.com.wildmc.core.service.rank;

import br.com.wildmc.core.database.PlayerDataRepository;
import java.sql.*;
import java.util.*;

public final class RankRepository {
  public enum Mode {
    HG("wild_hg_ranks", "xp"), ACADEMY("wild_academy_leaderboard", "ranking");
    final String table, column;
    Mode(String table, String column) { this.table = table; this.column = column; }
    public static Mode parse(String value) {
      if (value.equalsIgnoreCase("hg")) return HG;
      if (value.equalsIgnoreCase("academy")) return ACADEMY;
      throw new IllegalArgumentException("Use hg ou academy.");
    }
  }
  public static final class Value {
    public final long xp, position;
    Value(long xp, long position) { this.xp = Math.max(0, xp); this.position = xp > 0 ? position : 0; }
  }
  private final PlayerDataRepository.Connections connections;
  public RankRepository(PlayerDataRepository.Connections connections) { this.connections = connections; }

  public void initialize() throws SQLException {
    try (Connection db = connections.open(); Statement query = db.createStatement()) {
      query.executeUpdate("CREATE TABLE IF NOT EXISTS wild_hg_ranks (player_uuid VARCHAR(36) PRIMARY KEY,"
          + " player_name VARCHAR(16) NOT NULL,xp BIGINT NOT NULL DEFAULT 0)");
      query.executeUpdate("CREATE TABLE IF NOT EXISTS wild_academy_leaderboard (player_uuid VARCHAR(36) PRIMARY KEY,"
          + " player_name VARCHAR(16) NOT NULL,ranking BIGINT NOT NULL DEFAULT 0,max_streak BIGINT NOT NULL DEFAULT 0)");
      query.executeUpdate("CREATE TABLE IF NOT EXISTS wild_rank_migrations (id VARCHAR(48) PRIMARY KEY,complete BOOLEAN NOT NULL)");
    }
  }

  public void migrateHgProfiles() throws SQLException {
    try (Connection db = connections.open()) {
      db.setAutoCommit(false);
      try (Statement query = db.createStatement()) {
        query.executeUpdate("INSERT INTO wild_rank_migrations(id,complete) VALUES('hg-profile-v1',FALSE)"
            + " ON DUPLICATE KEY UPDATE id=VALUES(id)");
        boolean complete;
        try (ResultSet row = query.executeQuery("SELECT complete FROM wild_rank_migrations WHERE id='hg-profile-v1' FOR UPDATE")) {
          row.next(); complete = row.getBoolean(1);
        }
        if (!complete) {
          try (ResultSet profiles = query.executeQuery("SELECT d.player_uuid,p.name,d.payload FROM wild_player_data d"
              + " LEFT JOIN wild_players p ON p.uuid=d.player_uuid WHERE d.namespace='profile'");
              PreparedStatement insert = db.prepareStatement("INSERT INTO wild_hg_ranks(player_uuid,player_name,xp)"
                  + " VALUES(?,?,?) ON DUPLICATE KEY UPDATE player_uuid=VALUES(player_uuid)")) {
            while (profiles.next()) {
              long xp = PlayerDataRepository.decode(profiles.getString(3)).getLong("stats.hg.hg-xp", 0);
              if (xp <= 0) continue;
              String name = profiles.getString(2);
              insert.setString(1, profiles.getString(1));
              insert.setString(2, name == null ? profiles.getString(1).substring(0, 8) : name);
              insert.setLong(3, xp); insert.executeUpdate();
            }
          }
          query.executeUpdate("UPDATE wild_rank_migrations SET complete=TRUE WHERE id='hg-profile-v1'");
        }
        db.commit();
      } catch (SQLException | RuntimeException error) { db.rollback(); throw error; }
    }
  }

  public void set(Mode mode, UUID player, String name, long xp) throws SQLException {
    if (xp < 0) throw new IllegalArgumentException("O XP não pode ser negativo.");
    try (Connection db = connections.open(); PreparedStatement query = db.prepareStatement(
        "INSERT INTO " + mode.table + "(player_uuid,player_name," + mode.column + ") VALUES(?,?,?)"
            + " ON DUPLICATE KEY UPDATE player_name=VALUES(player_name)," + mode.column + "=VALUES(" + mode.column + ")")) {
      query.setString(1, player.toString()); query.setString(2, name); query.setLong(3, xp); query.executeUpdate();
    }
  }

  public Value read(Mode mode, UUID player) throws SQLException {
    try (Connection db = connections.open(); PreparedStatement query = db.prepareStatement(
        "SELECT a." + mode.column + ",(SELECT COUNT(*)+1 FROM " + mode.table + " b WHERE b." + mode.column
            + ">a." + mode.column + ") FROM " + mode.table + " a WHERE a.player_uuid=?")) {
      query.setString(1, player.toString());
      try (ResultSet row = query.executeQuery()) { return row.next() ? new Value(row.getLong(1), row.getLong(2)) : new Value(0, 0); }
    }
  }

  public void add(Mode mode, UUID player, String name, long amount) throws SQLException {
    if (amount < 0) throw new IllegalArgumentException("O ganho de XP não pode ser negativo.");
    if (amount == 0) return;
    try (Connection db = connections.open()) {
      db.setAutoCommit(false);
      try {
        try (PreparedStatement insert = db.prepareStatement("INSERT INTO " + mode.table
            + "(player_uuid,player_name," + mode.column + ") VALUES(?,?,0) ON DUPLICATE KEY UPDATE player_name=VALUES(player_name)")) {
          insert.setString(1, player.toString()); insert.setString(2, name); insert.executeUpdate();
        }
        long current;
        try (PreparedStatement query = db.prepareStatement("SELECT " + mode.column + " FROM " + mode.table + " WHERE player_uuid=? FOR UPDATE")) {
          query.setString(1, player.toString());
          try (ResultSet row = query.executeQuery()) { row.next(); current = Math.max(0, row.getLong(1)); }
        }
        long next = current > Long.MAX_VALUE - amount ? Long.MAX_VALUE : current + amount;
        try (PreparedStatement update = db.prepareStatement("UPDATE " + mode.table + " SET " + mode.column + "=? WHERE player_uuid=?")) {
          update.setLong(1, next); update.setString(2, player.toString()); update.executeUpdate();
        }
        db.commit();
      } catch (SQLException | RuntimeException error) { db.rollback(); throw error; }
    }
  }

  public Map<UUID, Long> values(Mode mode, Collection<UUID> players) throws SQLException {
    Map<UUID, Long> values = new HashMap<>();
    if (players.isEmpty()) return values;
    String parameters = String.join(",", Collections.nCopies(players.size(), "?"));
    try (Connection db = connections.open(); PreparedStatement query = db.prepareStatement(
        "SELECT player_uuid," + mode.column + " FROM " + mode.table + " WHERE player_uuid IN (" + parameters + ")")) {
      int i = 1; for (UUID player : players) query.setString(i++, player.toString());
      try (ResultSet rows = query.executeQuery()) {
        while (rows.next()) values.put(UUID.fromString(rows.getString(1)), Math.max(0, rows.getLong(2)));
      }
    }
    return values;
  }

  public long remove(Mode mode, UUID player, long amount) throws SQLException {
    if (amount < 0) throw new IllegalArgumentException("A quantidade removida não pode ser negativa.");
    try (Connection db = connections.open()) {
      db.setAutoCommit(false);
      try {
        long previous = 0;
        try (PreparedStatement query = db.prepareStatement("SELECT " + mode.column + " FROM " + mode.table + " WHERE player_uuid=? FOR UPDATE")) {
          query.setString(1, player.toString());
          try (ResultSet row = query.executeQuery()) { if (row.next()) previous = Math.max(0, row.getLong(1)); }
        }
        long next = previous <= amount ? 0 : previous - amount;
        try (PreparedStatement query = db.prepareStatement("UPDATE " + mode.table + " SET " + mode.column + "=? WHERE player_uuid=?")) {
          query.setLong(1, next); query.setString(2, player.toString()); query.executeUpdate();
        }
        db.commit(); return next;
      } catch (SQLException | RuntimeException error) { db.rollback(); throw error; }
    }
  }
}
