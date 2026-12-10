package br.com.wildmc.shared.ui.hg.leaderboard;

import static org.junit.Assert.*;
import br.com.wildmc.core.service.clan.ClanRepository;
import java.sql.*;
import java.util.*;
import org.junit.Test;

public class ClanRankingTest {
  @Test public void hgXpRankingUsesRankTableAndIncludesPlayersWithoutProfile() throws Exception {
    String url = "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1";
    try (Connection db = DriverManager.getConnection(url); Statement query = db.createStatement()) {
      query.execute("CREATE TABLE wild_players(uuid VARCHAR(36) PRIMARY KEY,name VARCHAR(16),last_seen BIGINT)");
      query.execute("CREATE TABLE wild_player_data(player_uuid VARCHAR(36),namespace VARCHAR(32),payload TEXT)");
    }
    new ClanRepository(() -> DriverManager.getConnection(url), 20, 600000).initialize();
    br.com.wildmc.core.service.rank.RankRepository ranks = new br.com.wildmc.core.service.rank.RankRepository(() -> DriverManager.getConnection(url));
    ranks.initialize();
    UUID id = UUID.randomUUID();
    try (Connection db = DriverManager.getConnection(url); PreparedStatement insert = db.prepareStatement("INSERT INTO wild_players VALUES(?,'Offline',0)")) {
      insert.setString(1, id.toString()); insert.executeUpdate();
    }
    ranks.set(br.com.wildmc.core.service.rank.RankRepository.Mode.HG, id, "Offline", 1000);
    HgLeaderboardRepository ranking = new HgLeaderboardRepository(() -> DriverManager.getConnection(url));
    assertEquals(Collections.singletonList("§7Offline §7- §e1,000"), ranking.readTop().get("hg.xp"));
    assertEquals(Collections.singletonList("§7Offline §7- §e1,000"), ranking.readHgXp().lines);
    ranks.set(br.com.wildmc.core.service.rank.RankRepository.Mode.ACADEMY, id, "Offline", 9000);
    assertEquals(Collections.singletonList("§7Offline §7- §e1,000"), ranking.readTop().get("hg.xp"));
    ranks.remove(br.com.wildmc.core.service.rank.RankRepository.Mode.HG, id, 250);
    assertEquals(Collections.singletonList("§7Offline §7- §e750"), ranking.readHgXp().lines);
    assertEquals(750, ranking.readHgXp().players.get(0).xp);
    ranks.remove(br.com.wildmc.core.service.rank.RankRepository.Mode.HG, id, 1000);
    assertTrue(ranking.readTop().get("hg.xp").isEmpty());
    assertTrue(ranking.readHgXp().lines.isEmpty());
    assertTrue(ranking.readHgXp().players.isEmpty());
    ranks.set(br.com.wildmc.core.service.rank.RankRepository.Mode.HG, id, "Offline", 300);
    try (Connection db = DriverManager.getConnection(url); PreparedStatement insert = db.prepareStatement("INSERT INTO wild_player_data VALUES(?,'profile',?)")) {
      insert.setString(1, id.toString()); insert.setString(2, "malformed: ["); insert.executeUpdate();
    }
    assertEquals(Collections.singletonList("§7Offline §7- §e300"), ranking.readHgXp().lines);
  }

  @Test public void everyClanAppearsWithZeroRegardlessOfMembersXpAndDeletedClansDisappear() throws Exception {
    String url = "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1";
    try (Connection db = DriverManager.getConnection(url); Statement query = db.createStatement()) {
      query.execute("CREATE TABLE wild_players(uuid VARCHAR(36) PRIMARY KEY,name VARCHAR(16),last_seen BIGINT)");
      query.execute("CREATE TABLE wild_player_data(player_uuid VARCHAR(36),namespace VARCHAR(32),payload TEXT)");
    }
    ClanRepository clans = new ClanRepository(() -> DriverManager.getConnection(url), 20, 600000);
    clans.initialize();
    new br.com.wildmc.core.service.rank.RankRepository(() -> DriverManager.getConnection(url)).initialize();
    UUID first = player(url, "First", 100), member = player(url, "Member", 200), second = player(url, "Second", 500);
    clans.create(first, "First", "Alpha", "AA"); clans.create(second, "Second", "Beta", "BB");
    clans.invite(first, member); clans.answer(member, "Member", "AA", true);
    HgLeaderboardRepository ranking = new HgLeaderboardRepository(() -> DriverManager.getConnection(url));
    ranking.initialize();
    assertEquals(Arrays.asList("§7Alpha §7- §e0", "§7Beta §7- §e0"), ranking.readTop().get("hg.clans"));
    clans.leave(member); clans.invite(second, member); clans.answer(member, "Member", "BB", true);
    assertEquals(Arrays.asList("§7Alpha §7- §e0", "§7Beta §7- §e0"), ranking.readClans());
    UUID fresh = UUID.randomUUID();
    clans.create(fresh, "Fresh", "NewClan", "NC");
    assertTrue(ranking.readClans().contains("§7NewClan §7- §e0"));
    assertEquals(ranking.readTop().get("hg.clans"), ranking.readTop().get("scrim.clans"));
    clans.disband(fresh);
    clans.disband(first);
    assertEquals(Collections.singletonList("§7Beta §7- §e0"), ranking.readTop().get("hg.clans"));
  }

  private UUID player(String url, String name, long xp) throws Exception {
    UUID id = UUID.randomUUID();
    try (Connection db = DriverManager.getConnection(url)) {
      try (PreparedStatement query = db.prepareStatement("INSERT INTO wild_players VALUES(?,?,0)")) {
        query.setString(1, id.toString()); query.setString(2, name); query.executeUpdate();
      }
      try (PreparedStatement query = db.prepareStatement("INSERT INTO wild_player_data VALUES(?,'profile',?)")) {
        query.setString(1, id.toString()); query.setString(2, "stats:\n  hg:\n    hg-xp: " + xp + "\n"); query.executeUpdate();
      }
    }
    return id;
  }
}
