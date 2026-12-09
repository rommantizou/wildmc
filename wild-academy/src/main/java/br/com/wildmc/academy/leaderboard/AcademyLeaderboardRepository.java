package br.com.wildmc.academy.leaderboard;

import br.com.wildmc.core.database.DatabaseManager;
import java.sql.*;
import java.util.*;

final class AcademyLeaderboardRepository {
  private final DatabaseManager database;

  AcademyLeaderboardRepository(DatabaseManager database) {
    this.database = database;
  }

  void initialize() throws SQLException {
    try (Connection db = database.openConnection();
        Statement sql = db.createStatement()) {
      sql.executeUpdate(
          "CREATE TABLE IF NOT EXISTS wild_academy_leaderboard (player_uuid VARCHAR(36) PRIMARY"
              + " KEY, player_name VARCHAR(16) NOT NULL, ranking BIGINT NOT NULL DEFAULT 0,"
              + " max_streak BIGINT NOT NULL DEFAULT 0)");
      sql.executeUpdate(
          "INSERT IGNORE INTO wild_academy_leaderboard (player_uuid,player_name,max_streak)"
              + " SELECT player_uuid,LEFT(player_uuid,8),killstreak FROM wild_academy_stats");
    }
  }

  void record(UUID id, String name, long streak) throws SQLException {
    try (Connection db = database.openConnection();
        PreparedStatement query =
            db.prepareStatement(
                "INSERT INTO wild_academy_leaderboard (player_uuid,player_name,max_streak) VALUES"
                    + " (?,?,?) ON DUPLICATE KEY UPDATE"
                    + " player_name=VALUES(player_name),max_streak=GREATEST(max_streak,VALUES(max_streak))")) {
      query.setString(1, id.toString());
      query.setString(2, name);
      query.setLong(3, streak);
      query.executeUpdate();
    }
  }

  void addXp(UUID id, String name, long amount) throws SQLException {
    try (Connection db = database.openConnection();
        PreparedStatement query =
            db.prepareStatement(
                "INSERT INTO wild_academy_leaderboard (player_uuid,player_name,ranking) VALUES"
                    + " (?,?,?) ON DUPLICATE KEY UPDATE"
                    + " player_name=VALUES(player_name),ranking=ranking+VALUES(ranking)")) {
      query.setString(1, id.toString());
      query.setString(2, name);
      query.setLong(3, amount);
      query.executeUpdate();
    }
  }

  Map<String, List<String>> readTop() throws SQLException {
    Map<String, List<String>> results = new LinkedHashMap<>();
    try (Connection db = database.openConnection()) {
      for (String type : Arrays.asList("ranking", "kills", "maxstreak")) {
        String value =
            type.equals("kills")
                ? "s.kills"
                : type.equals("ranking")
                    ? "l.ranking"
                    : "GREATEST(l.max_streak,COALESCE(s.killstreak,0))";
        List<String> lines = new ArrayList<>();
        try (Statement query = db.createStatement();
            ResultSet rows =
                query.executeQuery(
                    "SELECT l.player_name,"
                        + value
                        + " AS points FROM wild_academy_leaderboard l LEFT JOIN wild_academy_stats"
                        + " s ON s.player_uuid=l.player_uuid WHERE "
                        + value
                        + ">0 ORDER BY points DESC,l.player_name ASC LIMIT 100")) {
          while (rows.next())
            lines.add(
                "§7"
                    + rows.getString(1)
                    + " §7- §e"
                    + String.format(Locale.US, "%,d", rows.getLong(2)));
        }
        results.put(type, lines);
      }
    }
    return results;
  }
}
