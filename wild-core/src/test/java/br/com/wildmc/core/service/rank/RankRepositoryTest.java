package br.com.wildmc.core.service.rank;

import static org.junit.Assert.*;
import java.sql.*;
import java.util.*;
import org.junit.Before;
import org.junit.Test;
import br.com.wildmc.core.service.rank.RankRepository.Mode;

public class RankRepositoryTest {
  private String url;
  private RankRepository repository;
  private final UUID player = UUID.randomUUID();
  @Before public void setup() throws Exception {
    url = "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1";
    try (Connection db = DriverManager.getConnection(url); Statement query = db.createStatement()) {
      query.execute("CREATE TABLE wild_players(uuid VARCHAR(36) PRIMARY KEY,name VARCHAR(16))");
      query.execute("CREATE TABLE wild_player_data(player_uuid VARCHAR(36),namespace VARCHAR(32),payload TEXT)");
      query.execute("INSERT INTO wild_players VALUES('" + player + "','Player')");
    }
    repository = new RankRepository(() -> DriverManager.getConnection(url)); repository.initialize();
  }

  @Test public void hgAndAcademyHaveIndependentTablesAndUpdatesNeverCrossModes() throws Exception {
    repository.set(Mode.HG, player, "Player", 1000);
    repository.set(Mode.ACADEMY, player, "Player", 30);
    assertEquals(1000, repository.read(Mode.HG, player).xp);
    assertEquals(30, repository.read(Mode.ACADEMY, player).xp);
    repository.set(Mode.HG, player, "Player", 0);
    assertEquals(0, repository.read(Mode.HG, player).xp);
    assertEquals(30, repository.read(Mode.ACADEMY, player).xp);
    assertEquals(0, repository.read(Mode.HG, player).position);
    RankRepository another = new RankRepository(() -> DriverManager.getConnection(url));
    assertEquals(30, another.read(Mode.ACADEMY, player).xp);
  }

  @Test public void academySetPreservesStreakAndSubsequentKillXpIsAddedToNewValue() throws Exception {
    repository.set(Mode.ACADEMY, player, "Player", 100);
    try (Connection db = DriverManager.getConnection(url); Statement query = db.createStatement()) {
      query.executeUpdate("UPDATE wild_academy_leaderboard SET max_streak=17 WHERE player_uuid='" + player + "'");
    }
    repository.set(Mode.ACADEMY, player, "Player", 400);
    try (Connection db = DriverManager.getConnection(url); Statement query = db.createStatement()) {
      query.executeUpdate("UPDATE wild_academy_leaderboard SET ranking=ranking+10 WHERE player_uuid='" + player + "'");
      try (ResultSet row = query.executeQuery("SELECT ranking,max_streak FROM wild_academy_leaderboard")) {
        row.next(); assertEquals(410, row.getLong(1)); assertEquals(17, row.getLong(2));
      }
    }
  }

  @Test public void oldHgXpMigratesOnceWithoutOverwritingExplicitAssignments() throws Exception {
    try (Connection db = DriverManager.getConnection(url); PreparedStatement insert = db.prepareStatement("INSERT INTO wild_player_data VALUES(?,'profile',?)")) {
      insert.setString(1, player.toString()); insert.setString(2, "stats:\n  hg:\n    hg-xp: 750\n"); insert.executeUpdate();
    }
    repository.migrateHgProfiles();
    assertEquals(750, repository.read(Mode.HG, player).xp);
    assertEquals(0, repository.read(Mode.ACADEMY, player).xp);
    repository.set(Mode.HG, player, "Player", 0);
    repository.migrateHgProfiles();
    assertEquals(0, repository.read(Mode.HG, player).xp);
  }

  @Test public void migrationPreservesNewXpEvenIfItRanBeforeMigration() throws Exception {
    try (Connection db = DriverManager.getConnection(url); PreparedStatement insert = db.prepareStatement("INSERT INTO wild_player_data VALUES(?,'profile',?)")) {
      insert.setString(1, player.toString()); insert.setString(2, "stats:\n  hg:\n    hg-xp: 750\n"); insert.executeUpdate();
    }
    repository.set(Mode.HG, player, "Player", 1234);
    repository.migrateHgProfiles();
    assertEquals(1234, repository.read(Mode.HG, player).xp);
  }

  @Test public void positionsAndBatchValuesUseOnlyChosenMode() throws Exception {
    UUID another = UUID.randomUUID();
    repository.set(Mode.HG, player, "Player", 100);
    repository.set(Mode.HG, another, "Another", 200);
    repository.set(Mode.ACADEMY, player, "Player", 900);
    assertEquals(2, repository.read(Mode.HG, player).position);
    assertEquals(1, repository.read(Mode.ACADEMY, player).position);
    assertEquals(Long.valueOf(100), repository.values(Mode.HG, Arrays.asList(player, another)).get(player));
    assertEquals(0, repository.read(Mode.ACADEMY, another).xp);
  }

  @Test(expected = IllegalArgumentException.class) public void negativeSetIsRejected() throws Exception {
    repository.set(Mode.HG, player, "Player", -1);
  }

  @Test public void killXpAddsToAssignedValueWithoutCrossingModesOrOverflowing() throws Exception {
    repository.set(Mode.HG, player, "Player", 1000);
    repository.set(Mode.ACADEMY, player, "Player", 400);
    repository.add(Mode.HG, player, "Player", 10);
    assertEquals(1010, repository.read(Mode.HG, player).xp);
    assertEquals(400, repository.read(Mode.ACADEMY, player).xp);
    repository.set(Mode.HG, player, "Player", Long.MAX_VALUE - 1);
    repository.add(Mode.HG, player, "Player", 10);
    assertEquals(Long.MAX_VALUE, repository.read(Mode.HG, player).xp);
  }

  @Test(expected = IllegalArgumentException.class) public void modeCannotInjectTableNames() {
    Mode.parse("hg; DROP TABLE wild_players");
  }

  @Test public void removalSubtractsOnlyChosenModeAndClampsAtZero() throws Exception {
    repository.set(Mode.HG, player, "Player", 100);
    repository.set(Mode.ACADEMY, player, "Player", 400);
    assertEquals(70, repository.remove(Mode.HG, player, 30));
    assertEquals(70, repository.read(Mode.HG, player).xp);
    assertEquals(400, repository.read(Mode.ACADEMY, player).xp);
    assertEquals(0, repository.remove(Mode.HG, player, Long.MAX_VALUE));
    assertEquals(0, repository.read(Mode.HG, player).position);
    assertEquals(250, repository.remove(Mode.ACADEMY, player, 150));
    assertEquals(0, repository.remove(Mode.HG, UUID.randomUUID(), 100));
  }

  @Test public void concurrentGainAndRemovalDoNotLoseEachOther() throws Exception {
    repository.set(Mode.HG, player, "Player", 100);
    RankRepository otherServer = new RankRepository(() -> DriverManager.getConnection(url));
    java.util.concurrent.ExecutorService threads = java.util.concurrent.Executors.newFixedThreadPool(2);
    java.util.concurrent.CountDownLatch start = new java.util.concurrent.CountDownLatch(1);
    try {
      java.util.concurrent.Future<?> add = threads.submit(() -> { start.await(); repository.add(Mode.HG, player, "Player", 10); return null; });
      java.util.concurrent.Future<?> remove = threads.submit(() -> { start.await(); otherServer.remove(Mode.HG, player, 20); return null; });
      start.countDown(); add.get(5, java.util.concurrent.TimeUnit.SECONDS); remove.get(5, java.util.concurrent.TimeUnit.SECONDS);
      assertEquals(90, repository.read(Mode.HG, player).xp);
    } finally { threads.shutdownNow(); }
  }

  @Test(expected = IllegalArgumentException.class) public void negativeRemovalIsRejected() throws Exception {
    repository.remove(Mode.HG, player, -10);
  }
}
