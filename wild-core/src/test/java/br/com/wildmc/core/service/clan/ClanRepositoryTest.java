package br.com.wildmc.core.service.clan;

import static org.junit.Assert.*;
import br.com.wildmc.core.service.clan.ClanRepository.*;
import java.sql.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.Before;
import org.junit.Test;

public class ClanRepositoryTest {
  private String url;
  private ClanRepository repository;
  private final AtomicLong clock = new AtomicLong(100000);
  private UUID owner, member, other;

  @Before public void setup() throws Exception {
    url = "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=5000";
    try (Connection db = DriverManager.getConnection(url); Statement query = db.createStatement()) {
      query.execute("CREATE TABLE wild_players(uuid VARCHAR(36) PRIMARY KEY,name VARCHAR(16),last_seen BIGINT)");
    }
    repository = new ClanRepository(() -> DriverManager.getConnection(url), 3, 1000, clock::get);
    repository.initialize(); owner = player("Owner"); member = player("Member"); other = player("Other");
  }

  private UUID player(String name) throws Exception {
    UUID id = UUID.randomUUID();
    try (Connection db = DriverManager.getConnection(url); PreparedStatement insert = db.prepareStatement("INSERT INTO wild_players VALUES(?,?,?)")) {
      insert.setString(1, id.toString()); insert.setString(2, name); insert.setLong(3, clock.get()); insert.executeUpdate();
    }
    return id;
  }
  private void create() throws Exception { repository.create(owner, "Owner", "Example", "Ex"); }
  private void join(UUID id, String name) throws Exception { repository.invite(owner, id); repository.answer(id, name, "EX", true); }
  private interface Action { void run() throws Exception; }
  private void rejected(Action action) throws Exception {
    try { action.run(); fail("Expected rejected clan operation"); } catch (Rejected expected) { assertNotNull(expected.getMessage()); }
  }

  @Test public void creationAndMembershipSurviveIndependentServerInstances() throws Exception {
    create();
    ClanRepository second = new ClanRepository(() -> DriverManager.getConnection(url), 3, 1000, clock::get);
    Clan clan = second.view(owner, null);
    assertEquals("Example", clan.name); assertEquals("EX", clan.tag);
    assertEquals(owner, clan.owner); assertEquals(Role.LEADER, clan.members.get(0).role);
    assertEquals(owner, repository.resolvePlayer("OWNER"));
    assertEquals(clan.id, second.view(other, "example").id);
    assertEquals("EX", second.memberships(Arrays.asList(owner, member)).get(owner).tag);
    assertFalse(second.memberships(Arrays.asList(owner, member)).containsKey(member));
  }

  @Test public void duplicateTagsAndNamesRollbackWholeCreation() throws Exception {
    create();
    rejected(() -> repository.create(member, "Member", "Another", "ex"));
    rejected(() -> repository.create(member, "Member", "EXAMPLE", "ZZ"));
    rejected(() -> repository.view(member, null));
    assertEquals("Example", repository.view(member, "EX").name);
    repository.create(member, "Member", "Another", "ZZ");
    assertEquals("ZZ", repository.view(member, null).tag);
  }

  @Test public void invalidInputAndDoubleMembershipAreRejected() throws Exception {
    rejected(() -> repository.create(owner, "Owner", "bad name", "AB"));
    rejected(() -> repository.create(owner, "Owner", "Valid", "toolong"));
    rejected(() -> repository.create(owner, "Owner", "Valid", "§aX"));
    create(); rejected(() -> repository.create(owner, "Owner", "OtherName", "YY"));
    rejected(() -> repository.resolvePlayer("not/valid"));
    rejected(() -> repository.resolvePlayer("Missing"));
  }

  @Test public void invitationsCanBeAcceptedDeniedAndExpire() throws Exception {
    create(); repository.invite(owner, member);
    assertEquals(1, repository.invites(member).size());
    rejected(() -> repository.invite(owner, member));
    repository.answer(member, "Member", "example", false);
    assertTrue(repository.invites(member).isEmpty());
    repository.invite(owner, member); clock.addAndGet(1001);
    assertTrue(repository.invites(member).isEmpty());
    rejected(() -> repository.answer(member, "Member", "EX", true));
    repository.invite(owner, member); repository.answer(member, "Member", "EX", true);
    assertEquals(2, repository.view(owner, null).members.size());
    assertTrue(repository.invites(member).isEmpty());
    rejected(() -> repository.answer(other, "Other", "EX", true));
  }

  @Test public void memberCannotInviteManageOrDeleteAndAdminCannotKickAnotherAdmin() throws Exception {
    create(); join(member, "Member");
    rejected(() -> repository.invite(member, other));
    rejected(() -> repository.manage(member, owner, "expulsar"));
    rejected(() -> repository.disband(member));
    repository.manage(owner, member, "promover");
    repository.invite(member, other); repository.answer(other, "Other", "EX", true);
    repository.manage(owner, other, "promover");
    rejected(() -> repository.manage(member, other, "expulsar"));
    rejected(() -> repository.manage(member, other, "rebaixar"));
    rejected(() -> repository.manage(member, owner, "transferir"));
    repository.manage(owner, other, "rebaixar");
    repository.manage(member, other, "expulsar");
    rejected(() -> repository.view(other, null));
  }

  @Test public void transferIsAtomicAndPreviousLeaderLosesOwnership() throws Exception {
    create(); join(member, "Member");
    rejected(() -> repository.manage(owner, owner, "transferir"));
    rejected(() -> repository.manage(owner, other, "transferir"));
    repository.manage(owner, member, "transferir");
    Clan clan = repository.view(owner, null);
    assertEquals(member, clan.owner);
    assertEquals(1, clan.members.stream().filter(m -> m.role == Role.LEADER).count());
    rejected(() -> repository.disband(owner)); rejected(() -> repository.leave(member));
    repository.leave(owner); assertEquals(1, repository.view(member, null).members.size());
  }

  @Test public void disbandCascadesMembershipsAndInvitesWithoutDeletingOtherClans() throws Exception {
    create(); join(member, "Member"); repository.invite(owner, other);
    UUID unrelated = player("Unrelated"); repository.create(unrelated, "Unrelated", "OtherClan", "OC");
    repository.disband(owner);
    rejected(() -> repository.view(owner, "EX")); rejected(() -> repository.view(member, null));
    assertTrue(repository.invites(other).isEmpty());
    assertEquals("OC", repository.view(unrelated, null).tag);
    repository.create(owner, "Owner", "Example", "EX");
  }

  @Test public void staleServerSnapshotCannotAuthorizeDemotedAdminOrExpelledMember() throws Exception {
    create(); join(member, "Member"); repository.manage(owner, member, "promover");
    Membership cached = repository.memberships(Collections.singleton(member)).get(member);
    assertEquals(Role.ADMIN, cached.role);
    ClanRepository second = new ClanRepository(() -> DriverManager.getConnection(url), 3, 1000, clock::get);
    second.manage(owner, member, "rebaixar");
    rejected(() -> repository.invite(member, other));
    second.manage(owner, member, "expulsar");
    rejected(() -> repository.chat(member, "Member", "still here"));
  }

  @Test public void concurrentAcceptsAcrossServersCannotOverfillClan() throws Exception {
    ClanRepository first = new ClanRepository(() -> DriverManager.getConnection(url), 2, 1000, clock::get);
    ClanRepository second = new ClanRepository(() -> DriverManager.getConnection(url), 2, 1000, clock::get);
    first.create(owner, "Owner", "Example", "EX"); first.invite(owner, member); first.invite(owner, other);
    CountDownLatch start = new CountDownLatch(1);
    ExecutorService threads = Executors.newFixedThreadPool(2);
    try {
      Future<Boolean> a = threads.submit(() -> { start.await(); try { first.answer(member, "Member", "EX", true); return true; } catch (Rejected error) { return false; } });
      Future<Boolean> b = threads.submit(() -> { start.await(); try { second.answer(other, "Other", "EX", true); return true; } catch (Rejected error) { return false; } });
      start.countDown(); assertNotEquals(a.get(10, TimeUnit.SECONDS), b.get(10, TimeUnit.SECONDS));
      assertEquals(2, first.view(owner, null).members.size());
    } finally { threads.shutdownNow(); }
  }

  @Test public void chatUsesClanAudienceAndRejectsNonMembersAndEmptyMessages() throws Exception {
    create(); join(member, "Member");
    long cursor = repository.latestEvent();
    repository.chat(member, "Member", "Hello §cworld");
    List<Event> events = repository.events(cursor);
    assertEquals(1, events.size()); assertEquals(repository.view(owner, null).id.toString(), events.get(0).clan);
    assertNull(events.get(0).recipient); assertTrue(events.get(0).text.endsWith("Hello world"));
    rejected(() -> repository.chat(other, "Other", "no membership"));
    rejected(() -> repository.chat(member, "Member", "  "));
    repository.leave(member); rejected(() -> repository.chat(member, "Member", "left"));
  }

  @Test public void memberRenameAndExpiredEventCleanupDoNotAffectClans() throws Exception {
    create(); repository.rememberMember(owner, "NewName");
    assertEquals("NewName", repository.view(owner, null).members.get(0).name);
    repository.chat(owner, "NewName", "Hi"); clock.addAndGet(86400001L); repository.cleanup();
    assertTrue(repository.events(0).isEmpty()); assertEquals(1, repository.view(owner, null).members.size());
  }
}
