package br.com.wildmc.hg.leaderboard;

import br.com.wildmc.core.service.skin.SkinTexture;
import java.sql.*;
import java.util.*;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

final class HgLeaderboardRepository {
  interface Connections {
    Connection open() throws SQLException;
  }

  private final Connections connections;
  private List<HgTopPlayer> podium = Collections.emptyList();
  static final List<String> TYPES =
      Collections.unmodifiableList(Arrays.asList("clans", "xp", "kills", "wins"));

  HgLeaderboardRepository(Connections connections) {
    this.connections = connections;
  }

  void initialize() throws SQLException {
    try (Connection db = connections.open();
        Statement sql = db.createStatement()) {
      sql.executeUpdate(
          "CREATE TABLE IF NOT EXISTS wild_hg_clan_ranking (clan_id VARCHAR(36) NOT NULL, clan_name"
              + " VARCHAR(32) NOT NULL, mode VARCHAR(8) NOT NULL, points BIGINT NOT NULL DEFAULT 0,"
              + " PRIMARY KEY(clan_id,mode))");
    }
  }

  Map<String, List<String>> readTop() throws SQLException {
    Map<String, Top> tops = new LinkedHashMap<>();
    for (String mode : Arrays.asList("hg", "scrim"))
      for (String type : TYPES) tops.put(mode + "." + type, new Top());
    try (Connection db = connections.open()) {
      try (Statement query = db.createStatement();
          ResultSet rows =
              query.executeQuery(
                  "SELECT p.name,d.payload,p.uuid,s.payload FROM wild_player_data d JOIN"
                      + " wild_players p ON p.uuid=d.player_uuid LEFT JOIN wild_player_data s ON"
                      + " s.player_uuid=p.uuid AND s.namespace='skin' WHERE"
                      + " d.namespace='profile'")) {
        while (rows.next()) {
          YamlConfiguration profile = new YamlConfiguration();
          try {
            profile.loadFromString(rows.getString(2));
          } catch (InvalidConfigurationException exception) {
            throw new SQLException("Perfil inválido na consulta de rankings do HG.", exception);
          }
          for (String mode : Arrays.asList("hg", "scrim"))
            for (String type : Arrays.asList("xp", "kills", "wins")) {
              long value = profile.getLong("stats.hg." + mode + "-" + type, 0);
              if (mode.equals("hg") && type.equals("xp"))
                tops.get("hg.xp")
                    .add(
                        rows.getString(1),
                        value,
                        UUID.fromString(rows.getString(3)),
                        rows.getString(4));
              else tops.get(mode + "." + type).add(rows.getString(1), value);
            }
        }
      }
      try (Statement query = db.createStatement();
          ResultSet rows =
              query.executeQuery(
                  "SELECT clan_name,mode,points FROM wild_hg_clan_ranking WHERE points>0")) {
        while (rows.next()) {
          Top top = tops.get(rows.getString(2) + ".clans");
          if (top != null) top.add(rows.getString(1), rows.getLong(3));
        }
      }
    }
    Map<String, List<String>> result = new LinkedHashMap<>();
    tops.forEach((key, top) -> result.put(key, top.lines()));
    podium = tops.get("hg.xp").players();
    return result;
  }

  List<HgTopPlayer> podium() {
    return podium;
  }

  static final class Top {
    private static final Comparator<Row> BEST =
        Comparator.comparingLong((Row row) -> row.points)
            .reversed()
            .thenComparing(row -> row.name)
            .thenComparing(row -> row.id == null ? "" : row.id.toString());
    private final PriorityQueue<Row> rows = new PriorityQueue<>(101, BEST.reversed());

    void add(String name, long points) {
      add(name, points, null, null);
    }

    void add(String name, long points, UUID id, String skin) {
      if (name == null || name.isEmpty() || points <= 0) return;
      rows.add(new Row(name, points, id, skin));
      if (rows.size() > 100) rows.poll();
    }

    List<HgTopPlayer> players() {
      List<Row> sorted = new ArrayList<>(rows);
      sorted.sort(BEST);
      List<HgTopPlayer> players = new ArrayList<>();
      for (Row row : sorted.subList(0, Math.min(3, sorted.size()))) {
        if (row.id == null) continue;
        SkinTexture skin = null;
        if (row.skin != null) {
          YamlConfiguration data = new YamlConfiguration();
          try {
            data.loadFromString(row.skin);
            for (String path : Arrays.asList("custom.", "initial.", "")) {
              String value = data.getString(path + "value", "");
              String signature = data.getString(path + "signature", "");
              if (!value.isEmpty() && !signature.isEmpty()) {
                skin = new SkinTexture(value, signature);
                break;
              }
            }
          } catch (InvalidConfigurationException exception) {
            skin = null;
          }
        }
        players.add(new HgTopPlayer(row.id, row.name, row.points, skin));
      }
      return Collections.unmodifiableList(players);
    }

    List<String> lines() {
      List<Row> sorted = new ArrayList<>(rows);
      sorted.sort(BEST);
      List<String> lines = new ArrayList<>();
      for (Row row : sorted)
        lines.add("§7" + row.name + " §7- §e" + String.format(Locale.US, "%,d", row.points));
      return lines;
    }
  }

  private static final class Row {
    final String name;
    final long points;
    final UUID id;
    final String skin;

    Row(String name, long points, UUID id, String skin) {
      this.name = name;
      this.points = points;
      this.id = id;
      this.skin = skin;
    }
  }
}
