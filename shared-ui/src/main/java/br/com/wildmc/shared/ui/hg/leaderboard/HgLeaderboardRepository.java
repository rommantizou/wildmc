package br.com.wildmc.shared.ui.hg.leaderboard;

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
      sql.executeQuery("SELECT id FROM wild_clans WHERE 1=0").close();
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
                  "SELECT p.name,d.payload,p.uuid,s.payload,COALESCE(r.xp,0) FROM wild_players p LEFT JOIN"
                      + " wild_player_data d ON d.player_uuid=p.uuid AND d.namespace='profile' LEFT JOIN wild_player_data s ON"
                      + " s.player_uuid=p.uuid AND s.namespace='skin' LEFT JOIN wild_hg_ranks r ON r.player_uuid=p.uuid WHERE"
                      + " (d.player_uuid IS NOT NULL OR r.player_uuid IS NOT NULL)")) {
        while (rows.next()) {
          YamlConfiguration profile = new YamlConfiguration();
          try {
            profile.loadFromString(Objects.toString(rows.getString(2), ""));
          } catch (InvalidConfigurationException exception) {
            throw new SQLException("Perfil inválido na consulta de rankings do HG.", exception);
          }
          for (String mode : Arrays.asList("hg", "scrim"))
            for (String type : Arrays.asList("xp", "kills", "wins")) {
              long value = mode.equals("hg") && type.equals("xp") ? rows.getLong(5)
                  : profile.getLong("stats.hg." + mode + "-" + type, 0);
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
    }
    Map<String, List<String>> result = new LinkedHashMap<>();
    tops.forEach((key, top) -> result.put(key, top.lines()));
    List<String> clans = readClans();
    result.put("hg.clans", clans);
    result.put("scrim.clans", clans);
    podium = tops.get("hg.xp").players();
    return result;
  }

  List<HgTopPlayer> podium() {
    return podium;
  }

  static final class XpRanking {
    final List<String> lines;
    final List<HgTopPlayer> players;
    XpRanking(Top top) { lines = top.lines(); players = top.players(); }
  }

  XpRanking readHgXp() throws SQLException {
    Top top = new Top();
    try (Connection db = connections.open(); Statement query = db.createStatement();
        ResultSet rows = query.executeQuery("SELECT COALESCE(p.name,r.player_name),r.xp,r.player_uuid,s.payload"
            + " FROM wild_hg_ranks r LEFT JOIN wild_players p ON p.uuid=r.player_uuid"
            + " LEFT JOIN wild_player_data s ON s.player_uuid=r.player_uuid AND s.namespace='skin'"
            + " WHERE r.xp>0 ORDER BY r.xp DESC,COALESCE(p.name,r.player_name),r.player_uuid LIMIT 100")) {
      while (rows.next()) top.add(rows.getString(1), rows.getLong(2), UUID.fromString(rows.getString(3)), rows.getString(4));
    }
    return new XpRanking(top);
  }

  List<String> readClans() throws SQLException {
    List<String> lines = new ArrayList<>();
    try (Connection db = connections.open(); Statement query = db.createStatement();
        ResultSet rows = query.executeQuery("SELECT name FROM wild_clans ORDER BY name_key,id LIMIT 100")) {
      while (rows.next()) lines.add("§7" + rows.getString(1) + " §7- §e0");
    }
    return lines;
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
