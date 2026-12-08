package br.com.wildmc.core.database;

import static org.junit.Assert.*;

import java.sql.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.Test;

public class PlayerDataStoreTest {
  private final UUID player = UUID.randomUUID();

  private String database() throws SQLException {
    String url =
        "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=5000";
    try (Connection db = DriverManager.getConnection(url);
        Statement sql = db.createStatement()) {
      sql.execute(
          "CREATE TABLE wild_player_data (player_uuid VARCHAR(36), namespace VARCHAR(32), payload"
              + " CLOB NOT NULL, PRIMARY KEY(player_uuid,namespace))");
    }
    return url;
  }

  private PlayerDataStore store(PlayerDataRepository repository) {
    return new PlayerDataStore(repository, (id, failure) -> {});
  }

  @Test
  public void slowDatabaseDoesNotBlockCallerAndFlushWaitsForCommit() throws Exception {
    String url = database();
    AtomicBoolean slow = new AtomicBoolean();
    CountDownLatch entered = new CountDownLatch(1), release = new CountDownLatch(1);
    PlayerDataRepository repository =
        new PlayerDataRepository(
            () -> {
              if (slow.get()) {
                entered.countDown();
                try {
                  if (!release.await(5, TimeUnit.SECONDS)) throw new SQLException("Timeout");
                } catch (InterruptedException exception) {
                  throw new SQLException(exception);
                }
              }
              return DriverManager.getConnection(url);
            });
    try (PlayerDataStore data = store(repository)) {
      data.load(player).get(5, TimeUnit.SECONDS);
      slow.set(true);
      CompletableFuture<Void> saved = data.update(player, "profile", row -> row.set("chat", false));
      assertTrue(entered.await(5, TimeUnit.SECONDS));
      assertFalse(saved.isDone());
      assertFalse(data.get(player, "profile").getBoolean("chat", true));
      CompletableFuture<Void> flushed = data.flush();
      assertFalse(flushed.isDone());
      release.countDown();
      flushed.get(5, TimeUnit.SECONDS);
      assertTrue(saved.isDone());
      assertFalse(
          PlayerDataRepository.decode(repository.read(player).get("profile"))
              .getBoolean("chat", true));
    } finally {
      release.countDown();
    }
  }

  @Test
  public void separateServersPreserveSettingsAndMaximumRecord() throws Exception {
    String url = database();
    PlayerDataRepository repository =
        new PlayerDataRepository(() -> DriverManager.getConnection(url));
    try (PlayerDataStore first = store(repository);
        PlayerDataStore second = store(repository)) {
      first.load(player).get(5, TimeUnit.SECONDS);
      second.load(player).get(5, TimeUnit.SECONDS);
      List<CompletableFuture<Void>> writes = new ArrayList<>();
      for (int i = 0; i < 30; i++) {
        final long duration = i * 100;
        writes.add(
            first.update(
                player,
                "damage",
                row -> {
                  if (duration > row.getLong("record-millis.0"))
                    row.set("record-millis.0", duration);
                }));
        final int level = i % 6;
        writes.add(second.update(player, "damage", row -> row.set("level", level)));
      }
      CompletableFuture.allOf(writes.toArray(new CompletableFuture<?>[0]))
          .get(10, TimeUnit.SECONDS);
      YamlConfiguration saved = PlayerDataRepository.decode(repository.read(player).get("damage"));
      assertEquals(2900, saved.getLong("record-millis.0"));
      assertEquals(5, saved.getInt("level"));
      second
          .update(
              player,
              "damage",
              row -> {
                row.set("record-millis.0", Math.max(100, row.getLong("record-millis.0")));
              })
          .get(5, TimeUnit.SECONDS);
      assertEquals(
          2900,
          PlayerDataRepository.decode(repository.read(player).get("damage"))
              .getLong("record-millis.0"));
    }
  }

  @Test
  public void reloadWaitsForOlderWritesAndEvictionDoesNotRemoveNewSession() throws Exception {
    String url = database();
    PlayerDataRepository repository =
        new PlayerDataRepository(() -> DriverManager.getConnection(url));
    try (PlayerDataStore data = store(repository)) {
      data.load(player).get(5, TimeUnit.SECONDS);
      data.update(player, "tag", row -> row.set("value", "savage"));
      data.evict(player);
      data.load(player).get(5, TimeUnit.SECONDS);
      data.flush().get(5, TimeUnit.SECONDS);
      assertEquals("savage", data.get(player, "tag").getString("value"));
    }
  }

  @Test
  public void closeDrainsAcceptedWrites() throws Exception {
    String url = database();
    PlayerDataRepository repository =
        new PlayerDataRepository(() -> DriverManager.getConnection(url));
    PlayerDataStore data = store(repository);
    data.load(player).get(5, TimeUnit.SECONDS);
    for (int i = 0; i < 20; i++) {
      final int value = i;
      data.update(player, "profile", row -> row.set("value", value));
    }
    data.close();
    assertEquals(
        19, PlayerDataRepository.decode(repository.read(player).get("profile")).getInt("value"));
    assertTrue(data.flush().isCompletedExceptionally());
  }

  @Test
  public void failedTransactionRollsBackAndReportsFailure() throws Exception {
    String url = database();
    AtomicBoolean fail = new AtomicBoolean();
    AtomicReference<Throwable> reported = new AtomicReference<>();
    PlayerDataRepository repository =
        new PlayerDataRepository(
            () -> {
              if (fail.get()) throw new SQLException("Simulated outage");
              return DriverManager.getConnection(url);
            });
    try (PlayerDataStore data =
        new PlayerDataStore(repository, (id, error) -> reported.set(error))) {
      data.load(player).get(5, TimeUnit.SECONDS);
      data.update(player, "profile", row -> row.set("value", 1)).get(5, TimeUnit.SECONDS);
      fail.set(true);
      try {
        data.update(player, "profile", row -> row.set("value", 2)).get(5, TimeUnit.SECONDS);
        fail("Write should fail");
      } catch (ExecutionException expected) {
        assertTrue(expected.getCause() instanceof SQLException);
      }
      data.flush().get(5, TimeUnit.SECONDS);
      assertNotNull(reported.get());
      try {
        data.flush(player).get(5, TimeUnit.SECONDS);
        fail("Failed writes must prevent transfer acknowledgment");
      } catch (ExecutionException expected) {
        assertTrue(expected.getCause() instanceof IllegalStateException);
      }
      fail.set(false);
      data.load(player).get(5, TimeUnit.SECONDS);
      assertEquals(1, data.get(player, "profile").getInt("value"));
    }
    try {
      repository.update(
          player,
          "profile",
          row -> {
            row.set("value", 9);
            throw new IllegalStateException("abort");
          });
      fail("Transaction should fail");
    } catch (IllegalStateException expected) {
      assertEquals("abort", expected.getMessage());
    }
    assertEquals(
        1, PlayerDataRepository.decode(repository.read(player).get("profile")).getInt("value"));
  }

  @Test
  public void callersReceiveIndependentSnapshots() throws Exception {
    String url = database();
    try (PlayerDataStore data =
        store(new PlayerDataRepository(() -> DriverManager.getConnection(url)))) {
      data.load(player).get(5, TimeUnit.SECONDS);
      data.update(player, "profile", row -> row.set("chat", true)).get(5, TimeUnit.SECONDS);
      data.get(player, "profile").set("chat", false);
      assertTrue(data.get(player, "profile").getBoolean("chat"));
    }
  }
}
