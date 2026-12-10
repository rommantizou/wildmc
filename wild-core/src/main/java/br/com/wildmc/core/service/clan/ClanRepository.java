package br.com.wildmc.core.service.clan;

import br.com.wildmc.core.database.PlayerDataRepository;
import java.sql.*;
import java.util.*;

/** Shared SQL authority for clans. Authorization is checked inside the write transaction. */
public final class ClanRepository {
  public enum Role { LEADER, ADMIN, MEMBER }

  public static final class Member {
    public final UUID id;
    public final String name;
    public final Role role;
    Member(UUID id, String name, Role role) { this.id = id; this.name = name; this.role = role; }
  }

  public static final class Clan {
    public final UUID id, owner;
    public final String name, tag;
    public final long created;
    public final List<Member> members;
    Clan(UUID id, UUID owner, String name, String tag, long created, List<Member> members) {
      this.id = id; this.owner = owner; this.name = name; this.tag = tag; this.created = created;
      this.members = Collections.unmodifiableList(new ArrayList<>(members));
    }
  }

  public static final class Membership {
    public final UUID clan;
    public final String name, tag;
    public final Role role;
    Membership(UUID clan, String name, String tag, Role role) {
      this.clan = clan; this.name = name; this.tag = tag; this.role = role;
    }
  }

  public static final class Event {
    public final long id;
    public final String clan, recipient, text;
    Event(long id, String clan, String recipient, String text) {
      this.id = id; this.clan = clan; this.recipient = recipient; this.text = text;
    }
  }

  public static final class Rejected extends RuntimeException {
    public Rejected(String message) { super(message); }
  }

  private final PlayerDataRepository.Connections connections;
  private final java.util.function.LongSupplier clock;
  private final int capacity;
  private final long inviteLifetime;

  public ClanRepository(PlayerDataRepository.Connections connections, int capacity, long inviteLifetime) {
    this(connections, capacity, inviteLifetime, System::currentTimeMillis);
  }

  ClanRepository(PlayerDataRepository.Connections connections, int capacity, long inviteLifetime,
      java.util.function.LongSupplier clock) {
    if (capacity < 2 || capacity > 100 || inviteLifetime < 1000)
      throw new IllegalArgumentException("Limites de clan inválidos");
    this.connections = connections; this.capacity = capacity; this.inviteLifetime = inviteLifetime;
    this.clock = clock;
  }

  public void initialize() throws SQLException {
    try (Connection db = connections.open(); Statement sql = db.createStatement()) {
      sql.executeUpdate("CREATE TABLE IF NOT EXISTS wild_clans (id VARCHAR(36) PRIMARY KEY,"
          + " name VARCHAR(24) NOT NULL,name_key VARCHAR(24) NOT NULL UNIQUE,tag VARCHAR(5) NOT NULL UNIQUE,"
          + " owner_uuid VARCHAR(36) NOT NULL,created_at BIGINT NOT NULL)");
      sql.executeUpdate("CREATE TABLE IF NOT EXISTS wild_clan_members (player_uuid VARCHAR(36) PRIMARY KEY,"
          + " clan_id VARCHAR(36) NOT NULL,player_name VARCHAR(16) NOT NULL,role VARCHAR(8) NOT NULL,"
          + " joined_at BIGINT NOT NULL,FOREIGN KEY(clan_id) REFERENCES wild_clans(id) ON DELETE CASCADE)");
      sql.executeUpdate("CREATE TABLE IF NOT EXISTS wild_clan_invites (clan_id VARCHAR(36) NOT NULL,"
          + " player_uuid VARCHAR(36) NOT NULL,expires_at BIGINT NOT NULL,"
          + " PRIMARY KEY(clan_id,player_uuid),FOREIGN KEY(clan_id) REFERENCES wild_clans(id) ON DELETE CASCADE)");
      sql.executeUpdate("CREATE TABLE IF NOT EXISTS wild_clan_events (id BIGINT AUTO_INCREMENT PRIMARY KEY,"
          + " clan_id VARCHAR(36),recipient_uuid VARCHAR(36),message VARCHAR(512) NOT NULL,created_at BIGINT NOT NULL)");
      sql.executeUpdate("CREATE TABLE IF NOT EXISTS wild_clan_event_lock (lock_id INT PRIMARY KEY)");
      sql.executeUpdate("INSERT INTO wild_clan_event_lock(lock_id) VALUES(1) ON DUPLICATE KEY UPDATE lock_id=VALUES(lock_id)");
    }
  }

  private interface Work<T> { T run(Connection db) throws SQLException; }
  private <T> T transaction(Work<T> action) throws SQLException {
    try (Connection db = connections.open()) {
      db.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);
      db.setAutoCommit(false);
      try { T result = action.run(db); db.commit(); return result; }
      catch (SQLException | RuntimeException error) {
        try { db.rollback(); } catch (SQLException rollback) { error.addSuppressed(rollback); }
        if (error instanceof SQLException && ((SQLException) error).getSQLState() != null
            && ((SQLException) error).getSQLState().startsWith("23"))
          throw new Rejected("Nome/tag já utilizado ou jogador já pertence a um clan.");
        throw error;
      }
    }
  }

  private static int update(Connection db, String sql, Object... values) throws SQLException {
    try (PreparedStatement query = db.prepareStatement(sql)) {
      for (int i = 0; i < values.length; i++) query.setObject(i + 1, values[i]);
      return query.executeUpdate();
    }
  }

  private static String scalar(Connection db, String sql, Object... values) throws SQLException {
    try (PreparedStatement query = db.prepareStatement(sql)) {
      for (int i = 0; i < values.length; i++) query.setObject(i + 1, values[i]);
      try (ResultSet row = query.executeQuery()) { return row.next() ? row.getString(1) : null; }
    }
  }

  private void event(Connection db, String clan, String recipient, String text) throws SQLException {
    // Serialize outbox commits so readers cannot advance past a later committed ID.
    scalar(db, "SELECT lock_id FROM wild_clan_event_lock WHERE lock_id=1 FOR UPDATE");
    update(db, "INSERT INTO wild_clan_events(clan_id,recipient_uuid,message,created_at) VALUES(?,?,?,?)",
        clan, recipient, text, clock.getAsLong());
  }

  private String lockClan(Connection db, UUID actor) throws SQLException {
    String clan = scalar(db, "SELECT clan_id FROM wild_clan_members WHERE player_uuid=?", actor.toString());
    if (clan == null) throw new Rejected("Você não faz parte de nenhum clan.");
    lock(db, clan);
    if (!clan.equals(scalar(db, "SELECT clan_id FROM wild_clan_members WHERE player_uuid=?", actor.toString())))
      throw new Rejected("Seu clan mudou. Tente novamente.");
    return clan;
  }

  private void lock(Connection db, String clan) throws SQLException {
    if (scalar(db, "SELECT id FROM wild_clans WHERE id=? FOR UPDATE", clan) == null)
      throw new Rejected("Clan não encontrado.");
  }

  private Role role(Connection db, String clan, UUID member) throws SQLException {
    String value = scalar(db, "SELECT role FROM wild_clan_members WHERE clan_id=? AND player_uuid=?",
        clan, member.toString());
    return value == null ? null : Role.valueOf(value);
  }

  private void leader(Connection db, String clan, UUID actor) throws SQLException {
    if (!actor.toString().equals(scalar(db, "SELECT owner_uuid FROM wild_clans WHERE id=?", clan)))
      throw new Rejected("Apenas o líder pode fazer isso.");
  }

  public UUID resolvePlayer(String name) throws SQLException {
    if (!name.matches("[A-Za-z0-9_]{3,16}")) throw new Rejected("Nome de jogador inválido.");
    try (Connection db = connections.open()) {
      String id = scalar(db, "SELECT uuid FROM wild_players WHERE LOWER(name)=? ORDER BY last_seen DESC,uuid LIMIT 1",
          name.toLowerCase(Locale.ROOT));
      if (id == null) throw new Rejected("Esse jogador ainda não entrou na network.");
      return UUID.fromString(id);
    }
  }

  public void rememberMember(UUID id, String name) throws SQLException {
    try (Connection db = connections.open()) {
      update(db, "UPDATE wild_clan_members SET player_name=? WHERE player_uuid=?", name, id.toString());
    }
  }

  private String findClan(Connection db, String name) throws SQLException {
    String id = scalar(db, "SELECT id FROM wild_clans WHERE tag=?", name.toUpperCase(Locale.ROOT));
    if (id == null) id = scalar(db, "SELECT id FROM wild_clans WHERE name_key=?", name.toLowerCase(Locale.ROOT));
    if (id == null) throw new Rejected("Clan não encontrado.");
    return id;
  }

  public UUID create(UUID actor, String playerName, String name, String tag) throws SQLException {
    if (!name.matches("[A-Za-z0-9_]{3,24}"))
      throw new Rejected("O nome deve ter de 3 a 24 letras, números ou _.");
    if (!tag.matches("[A-Za-z0-9]{2,5}")) throw new Rejected("A tag deve ter de 2 a 5 letras ou números.");
    final String canonicalTag = tag.toUpperCase(Locale.ROOT);
    return transaction(db -> {
      if (scalar(db, "SELECT clan_id FROM wild_clan_members WHERE player_uuid=?", actor.toString()) != null)
        throw new Rejected("Você já faz parte de um clan.");
      UUID id = UUID.randomUUID();
      update(db, "INSERT INTO wild_clans(id,name,name_key,tag,owner_uuid,created_at) VALUES(?,?,?,?,?,?)",
          id.toString(), name, name.toLowerCase(Locale.ROOT), canonicalTag, actor.toString(), clock.getAsLong());
      update(db, "INSERT INTO wild_clan_members(player_uuid,clan_id,player_name,role,joined_at) VALUES(?,?,?,?,?)",
          actor.toString(), id.toString(), playerName, Role.LEADER.name(), clock.getAsLong());
      update(db, "DELETE FROM wild_clan_invites WHERE player_uuid=?", actor.toString());
      return id;
    });
  }

  public Clan view(UUID player, String name) throws SQLException {
    try (Connection db = connections.open()) {
      String id = name == null ? scalar(db, "SELECT clan_id FROM wild_clan_members WHERE player_uuid=?", player.toString())
          : findClan(db, name);
      if (id == null) throw new Rejected("Você não faz parte de nenhum clan.");
      return readClan(db, id);
    }
  }

  private Clan readClan(Connection db, String id) throws SQLException {
    try (PreparedStatement query = db.prepareStatement("SELECT owner_uuid,name,tag,created_at FROM wild_clans WHERE id=?")) {
      query.setString(1, id);
      try (ResultSet row = query.executeQuery()) {
        if (!row.next()) throw new Rejected("Clan não encontrado.");
        UUID owner = UUID.fromString(row.getString(1));
        String name = row.getString(2), tag = row.getString(3); long created = row.getLong(4);
        List<Member> members = new ArrayList<>();
        try (PreparedStatement all = db.prepareStatement("SELECT player_uuid,player_name,role FROM wild_clan_members"
            + " WHERE clan_id=? ORDER BY joined_at,player_uuid")) {
          all.setString(1, id);
          try (ResultSet rows = all.executeQuery()) {
            while (rows.next()) members.add(new Member(UUID.fromString(rows.getString(1)), rows.getString(2), Role.valueOf(rows.getString(3))));
          }
        }
        members.sort(Comparator.comparing((Member m) -> m.role).thenComparing(m -> m.name, String.CASE_INSENSITIVE_ORDER));
        return new Clan(UUID.fromString(id), owner, name, tag, created, members);
      }
    }
  }

  public void invite(UUID actor, UUID target) throws SQLException {
    transaction(db -> {
      String clan = lockClan(db, actor);
      if (role(db, clan, actor) == Role.MEMBER) throw new Rejected("Apenas líderes e administradores podem convidar.");
      if (scalar(db, "SELECT clan_id FROM wild_clan_members WHERE player_uuid=?", target.toString()) != null)
        throw new Rejected("Esse jogador já pertence a um clan.");
      int members = Integer.parseInt(scalar(db, "SELECT COUNT(*) FROM wild_clan_members WHERE clan_id=?", clan));
      if (members >= capacity) throw new Rejected("Seu clan está lotado.");
      String previous = scalar(db, "SELECT expires_at FROM wild_clan_invites WHERE clan_id=? AND player_uuid=?", clan, target.toString());
      if (previous != null && Long.parseLong(previous) > clock.getAsLong())
        throw new Rejected("Esse jogador já tem um convite ativo do seu clan.");
      update(db, "DELETE FROM wild_clan_invites WHERE clan_id=? AND player_uuid=?", clan, target.toString());
      update(db, "INSERT INTO wild_clan_invites(clan_id,player_uuid,expires_at) VALUES(?,?,?)", clan, target.toString(), clock.getAsLong() + inviteLifetime);
      Clan info = readClan(db, clan);
      event(db, null, target.toString(), "§aVocê foi convidado para o clan §f" + info.name + " §7[" + info.tag + "]. Use §e/clan aceitar " + info.tag + "§a.");
      return null;
    });
  }

  public List<String> invites(UUID target) throws SQLException {
    List<String> invitations = new ArrayList<>();
    try (Connection db = connections.open(); PreparedStatement query = db.prepareStatement(
        "SELECT c.name,c.tag FROM wild_clan_invites i JOIN wild_clans c ON c.id=i.clan_id WHERE i.player_uuid=? AND i.expires_at>? ORDER BY c.name")) {
      query.setString(1, target.toString()); query.setLong(2, clock.getAsLong());
      try (ResultSet rows = query.executeQuery()) { while (rows.next()) invitations.add(rows.getString(1) + " §7[" + rows.getString(2) + "]"); }
    }
    return invitations;
  }

  public void answer(UUID actor, String playerName, String name, boolean accept) throws SQLException {
    transaction(db -> {
      String clan = findClan(db, name); lock(db, clan);
      String expires = scalar(db, "SELECT expires_at FROM wild_clan_invites WHERE clan_id=? AND player_uuid=?", clan, actor.toString());
      if (expires == null || Long.parseLong(expires) <= clock.getAsLong()) throw new Rejected("Convite inexistente ou expirado.");
      if (accept) {
        int members = Integer.parseInt(scalar(db, "SELECT COUNT(*) FROM wild_clan_members WHERE clan_id=?", clan));
        if (members >= capacity) throw new Rejected("Esse clan está lotado.");
        update(db, "INSERT INTO wild_clan_members(player_uuid,clan_id,player_name,role,joined_at) VALUES(?,?,?,?,?)",
            actor.toString(), clan, playerName, Role.MEMBER.name(), clock.getAsLong());
        update(db, "DELETE FROM wild_clan_invites WHERE player_uuid=?", actor.toString());
        event(db, clan, null, "§a" + playerName + " entrou no clan.");
      } else update(db, "DELETE FROM wild_clan_invites WHERE clan_id=? AND player_uuid=?", clan, actor.toString());
      return null;
    });
  }

  public void leave(UUID actor) throws SQLException {
    transaction(db -> {
      String clan = lockClan(db, actor);
      if (role(db, clan, actor) == Role.LEADER) throw new Rejected("Transfira a liderança ou use /clan apagar antes de sair.");
      String name = scalar(db, "SELECT player_name FROM wild_clan_members WHERE player_uuid=?", actor.toString());
      update(db, "DELETE FROM wild_clan_members WHERE player_uuid=?", actor.toString());
      event(db, clan, null, "§e" + name + " saiu do clan.");
      return null;
    });
  }

  public void manage(UUID actor, UUID target, String action) throws SQLException {
    transaction(db -> {
      String clan = lockClan(db, actor);
      Role actorRole = role(db, clan, actor), targetRole = role(db, clan, target);
      if (targetRole == null) throw new Rejected("Esse jogador não pertence ao seu clan.");
      if (actor.equals(target)) throw new Rejected("Você não pode usar essa ação em si mesmo.");
      String targetName = scalar(db, "SELECT player_name FROM wild_clan_members WHERE player_uuid=?", target.toString());
      if (action.equals("expulsar")) {
        if (targetRole == Role.LEADER || actorRole == Role.MEMBER || actorRole == Role.ADMIN && targetRole != Role.MEMBER)
          throw new Rejected("Você não tem cargo suficiente para expulsar esse jogador.");
        update(db, "DELETE FROM wild_clan_members WHERE player_uuid=? AND clan_id=?", target.toString(), clan);
        event(db, null, target.toString(), "§cVocê foi expulso do clan.");
      } else {
        leader(db, clan, actor);
        if (action.equals("transferir")) {
          update(db, "UPDATE wild_clan_members SET role='ADMIN' WHERE player_uuid=?", actor.toString());
          update(db, "UPDATE wild_clan_members SET role='LEADER' WHERE player_uuid=?", target.toString());
          update(db, "UPDATE wild_clans SET owner_uuid=? WHERE id=?", target.toString(), clan);
        } else if (action.equals("promover") || action.equals("rebaixar")) {
          Role desired = action.equals("promover") ? Role.ADMIN : Role.MEMBER;
          if (targetRole == desired || targetRole == Role.LEADER) throw new Rejected("Esse jogador já possui esse cargo.");
          update(db, "UPDATE wild_clan_members SET role=? WHERE player_uuid=?", desired.name(), target.toString());
        } else throw new Rejected("Ação de clan inválida.");
      }
      event(db, clan, null, "§eClan atualizado: " + action + " §f" + targetName + "§e.");
      return null;
    });
  }

  public void disband(UUID actor) throws SQLException {
    transaction(db -> {
      String clan = lockClan(db, actor); leader(db, clan, actor);
      Clan info = readClan(db, clan);
      for (Member member : info.members) event(db, null, member.id.toString(), "§cO clan " + info.name + " foi apagado.");
      update(db, "DELETE FROM wild_clans WHERE id=?", clan);
      return null;
    });
  }

  public void chat(UUID actor, String playerName, String message) throws SQLException {
    String clean = org.bukkit.ChatColor.stripColor(message).replaceAll("[\\p{Cntrl}]", "").trim();
    if (clean.isEmpty() || clean.length() > 200) throw new Rejected("A mensagem deve ter de 1 a 200 caracteres.");
    transaction(db -> {
      String clan = lockClan(db, actor);
      event(db, clan, null, "§a[Clan] §f" + playerName + " §7» §f" + clean);
      return null;
    });
  }

  public Map<UUID, Membership> memberships(Collection<UUID> players) throws SQLException {
    Map<UUID, Membership> result = new HashMap<>();
    if (players.isEmpty()) return result;
    String placeholders = String.join(",", Collections.nCopies(players.size(), "?"));
    try (Connection db = connections.open(); PreparedStatement query = db.prepareStatement(
        "SELECT m.player_uuid,c.id,c.name,c.tag,m.role FROM wild_clan_members m JOIN wild_clans c ON c.id=m.clan_id WHERE m.player_uuid IN (" + placeholders + ")")) {
      int index = 1; for (UUID player : players) query.setString(index++, player.toString());
      try (ResultSet rows = query.executeQuery()) {
        while (rows.next()) result.put(UUID.fromString(rows.getString(1)), new Membership(UUID.fromString(rows.getString(2)), rows.getString(3), rows.getString(4), Role.valueOf(rows.getString(5))));
      }
    }
    return result;
  }

  public long latestEvent() throws SQLException {
    try (Connection db = connections.open()) { String id = scalar(db, "SELECT MAX(id) FROM wild_clan_events"); return id == null ? 0 : Long.parseLong(id); }
  }

  public List<Event> events(long after) throws SQLException {
    List<Event> result = new ArrayList<>();
    try (Connection db = connections.open(); PreparedStatement query = db.prepareStatement(
        "SELECT id,clan_id,recipient_uuid,message FROM wild_clan_events WHERE id>? ORDER BY id LIMIT 200")) {
      query.setLong(1, after);
      try (ResultSet rows = query.executeQuery()) { while (rows.next()) result.add(new Event(rows.getLong(1), rows.getString(2), rows.getString(3), rows.getString(4))); }
    }
    return result;
  }

  public void cleanup() throws SQLException {
    try (Connection db = connections.open()) {
      update(db, "DELETE FROM wild_clan_invites WHERE expires_at<=?", clock.getAsLong());
      update(db, "DELETE FROM wild_clan_events WHERE created_at<?", clock.getAsLong() - 86400000L);
    }
  }
}
