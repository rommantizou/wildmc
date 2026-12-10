package br.com.wildmc.academy;

import br.com.wildmc.academy.damage.DamageTraining;
import br.com.wildmc.academy.leaderboard.AcademyLeaderboards;
import br.com.wildmc.academy.lobby.AcademyHotbar;
import br.com.wildmc.academy.lobby.AcademyLobbyProtection;
import br.com.wildmc.academy.menu.AcademyKitMenus;
import br.com.wildmc.academy.npc.AcademyNpcs;
import br.com.wildmc.academy.rank.AcademyRanks;
import br.com.wildmc.core.WildCorePlugin;
import br.com.wildmc.shared.ui.navigation.GameSelector;
import br.com.wildmc.shared.ui.profile.ProfileMenus;
import java.sql.*;
import java.util.*;
import java.util.concurrent.*;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.*;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scoreboard.*;

public final class WildAcademy extends JavaPlugin implements Listener {
  private WildCorePlugin core;
  private AcademyKitMenus kitMenus;
  private AcademyLeaderboards leaderboards;
  private DamageTraining damageTraining;
  private AcademyRanks ranks;
  private ExecutorService database;
  private Runnable unregisterTransfer;
  private final Map<UUID, Stats> stats = new HashMap<>();
  private final Map<UUID, Board> boards = new HashMap<>();

  public AcademyKitMenus kitMenus() {
    return kitMenus;
  }

  public boolean allowsTrainingDamage(org.bukkit.event.entity.EntityDamageEvent event) {
    return damageTraining != null && damageTraining.allowsDamage(event);
  }

  @Override
  public void onEnable() {
    saveDefaultConfig();
    core = (WildCorePlugin) Bukkit.getPluginManager().getPlugin("wild-core");
    if (core == null || !core.isEnabled()) {
      Bukkit.shutdown();
      return;
    }
    try (Connection db = core.database().openConnection();
        Statement sql = db.createStatement()) {
      sql.executeUpdate(
          "CREATE TABLE IF NOT EXISTS wild_academy_stats (player_uuid VARCHAR(36) PRIMARY KEY,"
              + " kills BIGINT NOT NULL DEFAULT 0, deaths BIGINT NOT NULL DEFAULT 0, killstreak"
              + " BIGINT NOT NULL DEFAULT 0, coins BIGINT NOT NULL DEFAULT 0)");
    } catch (SQLException ex) {
      getLogger().severe("Falha ao iniciar estatísticas do Academy.");
      Bukkit.shutdown();
      return;
    }
    database = Executors.newSingleThreadExecutor();
    Bukkit.getPluginManager().registerEvents(this, this);
    new AcademyLobbyProtection(this);
    try {
      leaderboards = new AcademyLeaderboards(this);
    } catch (SQLException ex) {
      getLogger().severe("Falha ao iniciar leaderboards.");
      Bukkit.shutdown();
      return;
    }
    ranks = new AcademyRanks(this);
    new br.com.wildmc.shared.ui.flight.FlightCommand(this, "wild.academy.fly").start();
    new AcademyNpcs(this).start();
    new AcademyHotbar(this).start();
    kitMenus = new AcademyKitMenus(this);
    kitMenus.start();
    new ProfileMenus(this).start();
    new GameSelector(this).start();
    damageTraining = new DamageTraining(this);
    br.com.wildmc.shared.ui.spawn.LobbyCommand.register(
        this, this::spawn,
        player -> {
          if (damageTraining.isTraining(player)) damageTraining.leave(player);
        });
    unregisterTransfer =
        core.services()
            .get(br.com.wildmc.core.service.data.PlayerDataService.class)
            .onTransfer(
                player -> {
                  damageTraining.prepareTransfer(player);
                  Stats current = stats.get(player.getUniqueId());
                  return current == null
                      ? CompletableFuture.completedFuture(null)
                      : save(player.getUniqueId(), current);
                });
    for (Player p : Bukkit.getOnlinePlayers()) load(p);
    Bukkit.getScheduler()
        .runTaskTimer(
            this,
            () -> {
              for (Player player : Bukkit.getOnlinePlayers()) {
                Board board = boards.get(player.getUniqueId());
                if (board != null) board.update(stats.get(player.getUniqueId()));
              }
            },
            20L,
            20L);
  }

  private void load(Player player) {
    player.setFoodLevel(20);
    player.setSaturation(20f);
    Board board = new Board(player);
    boards.put(player.getUniqueId(), board);
    database.execute(
        () -> {
          Stats loaded = new Stats();
          try (Connection db = core.database().openConnection();
              PreparedStatement query =
                  db.prepareStatement(
                      "SELECT kills,deaths,killstreak,coins FROM wild_academy_stats WHERE"
                          + " player_uuid=?")) {
            query.setString(1, player.getUniqueId().toString());
            try (ResultSet row = query.executeQuery()) {
              if (row.next()) {
                loaded.kills = row.getLong(1);
                loaded.deaths = row.getLong(2);
                loaded.killstreak = row.getLong(3);
                loaded.coins = row.getLong(4);
              }
            }
            Bukkit.getScheduler()
                .runTask(
                    this,
                    () -> {
                      if (!player.isOnline() || boards.get(player.getUniqueId()) != board) return;
                      stats.put(player.getUniqueId(), loaded);
                      board.update(loaded);
                    });
          } catch (SQLException ex) {
            getLogger().warning("Falha ao carregar estatísticas do Academy.");
            Bukkit.getScheduler()
                .runTask(
                    this,
                    () -> {
                      if (player.isOnline())
                        player.kickPlayer(
                            "§cNão foi possível carregar suas estatísticas. Reconecte.");
                    });
          }
        });
  }

  private CompletableFuture<Void> save(UUID id, Stats data) {
    return save(id, data, 0, null);
  }

  private CompletableFuture<Void> save(UUID id, Stats data, long xpDelta, String name) {
    long kills = data.kills, deaths = data.deaths, streak = data.killstreak, coins = data.coins;
    CompletableFuture<Void> saved = new CompletableFuture<>();
    database.execute(
        () -> {
          try (Connection db = core.database().openConnection();
              PreparedStatement sql =
                  db.prepareStatement(
                      "INSERT INTO wild_academy_stats (player_uuid,kills,deaths,killstreak,coins)"
                          + " VALUES (?,?,?,?,?) ON DUPLICATE KEY UPDATE"
                          + " kills=VALUES(kills),deaths=VALUES(deaths),killstreak=VALUES(killstreak),coins=VALUES(coins)")) {
            db.setAutoCommit(false);
            sql.setString(1, id.toString());
            sql.setLong(2, kills);
            sql.setLong(3, deaths);
            sql.setLong(4, streak);
            sql.setLong(5, coins);
            sql.executeUpdate();
            if (xpDelta != 0) {
              try (PreparedStatement xp =
                  db.prepareStatement(
                      "INSERT INTO wild_academy_leaderboard (player_uuid,player_name,ranking)"
                          + " VALUES (?,?,?) ON DUPLICATE KEY UPDATE"
                          + " player_name=VALUES(player_name),ranking=ranking+VALUES(ranking)")) {
                xp.setString(1, id.toString());
                xp.setString(2, name);
                xp.setLong(3, xpDelta);
                xp.executeUpdate();
              }
            }
            db.commit();
            saved.complete(null);
          } catch (SQLException ex) {
            saved.completeExceptionally(ex);
            getLogger().severe("Falha ao salvar estatísticas do Academy para " + id);
          }
        });
    return saved;
  }

  public void executeDatabase(Runnable task) {
    database.execute(task);
  }

  private Location spawn() {
    String name = getConfig().getString("spawn.world");
    World world = name == null ? null : Bukkit.getWorld(name);
    if (world == null) return null;
    return new Location(
        world,
        getConfig().getDouble("spawn.x"),
        getConfig().getDouble("spawn.y"),
        getConfig().getDouble("spawn.z"),
        (float) getConfig().getDouble("spawn.yaw"),
        (float) getConfig().getDouble("spawn.pitch"));
  }

  @Override
  public boolean onCommand(
      org.bukkit.command.CommandSender sender,
      org.bukkit.command.Command command,
      String label,
      String[] args) {
    if (!command.getName().equalsIgnoreCase("wsetlobby")) return false;
    if (!sender.hasPermission("wild.academy.setspawn")
        && !sender.hasPermission("wild.lobby.setspawn")) {
      sender.sendMessage("§cEsse comando não existe.");
      return true;
    }
    if (!(sender instanceof Player)) {
      sender.sendMessage("Use este comando dentro do jogo.");
      return true;
    }
    if (args.length != 0) {
      sender.sendMessage("§cUse /wsetlobby.");
      return true;
    }
    Location at = ((Player) sender).getLocation();
    getConfig().set("spawn.world", at.getWorld().getName());
    getConfig().set("spawn.x", at.getX());
    getConfig().set("spawn.y", at.getY());
    getConfig().set("spawn.z", at.getZ());
    getConfig().set("spawn.yaw", at.getYaw());
    getConfig().set("spawn.pitch", at.getPitch());
    saveConfig();
    at.getWorld().setSpawnLocation(at.getBlockX(), at.getBlockY(), at.getBlockZ());
    sender.sendMessage("§aSpawn do Academy definido!");
    return true;
  }

  @EventHandler
  public void mobs(CreatureSpawnEvent event) {
    if (!(event.getEntity() instanceof org.bukkit.entity.ArmorStand)) event.setCancelled(true);
  }

  @EventHandler
  public void hunger(FoodLevelChangeEvent event) {
    if (event.getEntity() instanceof Player) {
      event.setCancelled(true);
      ((Player) event.getEntity()).setFoodLevel(20);
      ((Player) event.getEntity()).setSaturation(20f);
    }
  }

  @EventHandler
  public void respawn(PlayerRespawnEvent event) {
    Location at = spawn();
    if (at != null) event.setRespawnLocation(at);
    Bukkit.getScheduler()
        .runTask(
            this,
            () -> {
              if (event.getPlayer().isOnline()) {
                event.getPlayer().setFoodLevel(20);
                event.getPlayer().setSaturation(20f);
              }
            });
  }

  @EventHandler
  public void join(PlayerJoinEvent event) {
    event.setJoinMessage(null);
    load(event.getPlayer());
    Location at = spawn();
    if (at != null) event.getPlayer().teleport(at);
  }

  @EventHandler
  public void quit(PlayerQuitEvent event) {
    event.setQuitMessage(null);
    UUID id = event.getPlayer().getUniqueId();
    stats.remove(id);
    boards.remove(id);
  }

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  public void loadingDamage(EntityDamageEvent event) {
    if (event.getEntity() instanceof Player && !stats.containsKey(event.getEntity().getUniqueId()))
      event.setCancelled(true);
    if (event instanceof EntityDamageByEntityEvent) {
      org.bukkit.entity.Entity attacker = ((EntityDamageByEntityEvent) event).getDamager();
      if (attacker instanceof org.bukkit.entity.Projectile) {
        org.bukkit.projectiles.ProjectileSource shooter =
            ((org.bukkit.entity.Projectile) attacker).getShooter();
        if (shooter instanceof Player) attacker = (Player) shooter;
      }
      if (attacker instanceof Player && !stats.containsKey(attacker.getUniqueId()))
        event.setCancelled(true);
    }
  }

  @EventHandler
  public void death(PlayerDeathEvent event) {
    Player victim = event.getEntity();
    if (damageTraining != null && damageTraining.isTraining(victim)) return;
    Stats dead = stats.get(victim.getUniqueId());
    if (dead != null) {
      dead.deaths++;
      dead.killstreak = 0;
      save(victim.getUniqueId(), dead);
    }
    Player killer = victim.getKiller();
    if (killer != null && killer != victim) {
      Stats winner = stats.get(killer.getUniqueId());
      if (winner != null) {
        winner.kills++;
        winner.killstreak++;
        if (leaderboards != null) leaderboards.streak(killer, winner.killstreak);
        if (leaderboards != null)
          leaderboards.addXp(killer, Math.max(0, getConfig().getLong("ranks.xp-per-kill", 10)));
        winner.coins += Math.max(0, getConfig().getLong("coins-per-kill", 0));
        save(killer.getUniqueId(), winner);
      }
    }
  }

  @Override
  public void onDisable() {
    if (ranks != null) ranks.close();
    if (unregisterTransfer != null) unregisterTransfer.run();
    if (damageTraining != null) damageTraining.close();
    Bukkit.getScheduler().cancelTasks(this);
    if (database == null) return;
    for (Map.Entry<UUID, Stats> entry : stats.entrySet()) save(entry.getKey(), entry.getValue());
    database.shutdown();
    try {
      if (!database.awaitTermination(10, TimeUnit.SECONDS))
        getLogger().warning("Há estatísticas aguardando gravação.");
    } catch (InterruptedException ex) {
      Thread.currentThread().interrupt();
    }
    stats.clear();
    boards.clear();
  }

  public long coins(Player player) {
    Stats data = stats.get(player.getUniqueId());
    return data == null ? 0 : data.coins;
  }

  public boolean statsReady(Player player) {
    return stats.containsKey(player.getUniqueId());
  }

  public void damageDefeat(Player player) {
    Stats data = stats.get(player.getUniqueId());
    if (data == null) return;
    data.deaths++;
    data.killstreak = 0;
    Board board = boards.get(player.getUniqueId());
    if (board != null) board.update(data);
    save(player.getUniqueId(), data, -2, player.getName());
  }

  private static final class Stats {
    long kills, deaths, killstreak, coins;
  }

  private static final class Board {
    final Team kills, deaths, streak, coins;

    Board(Player player) {
      Scoreboard board = Bukkit.getScoreboardManager().getNewScoreboard();
      Objective objective = board.registerNewObjective("academy", "dummy");
      objective.setDisplayName("§2§lACADEMY");
      objective.setDisplaySlot(DisplaySlot.SIDEBAR);
      String[] lines = {
        "§0",
        "§7Bem-vindo à academia,",
        "§7molde suas habilidades!",
        "§1",
        "§2",
        "§3",
        "§4",
        "§5",
        "§6",
        "§8",
        "§ewildmc.com.br"
      };
      for (int i = 0; i < lines.length; i++)
        objective.getScore(lines[i]).setScore(lines.length - i);
      kills = line(board, "kills", lines[4], "§fKills: ");
      deaths = line(board, "deaths", lines[5], "§fDeaths: ");
      streak = line(board, "streak", lines[6], "§fKillstreak: ");
      coins = line(board, "coins", lines[8], "§fCoins: ");
      update(null);
      player.setScoreboard(board);
    }

    private Team line(Scoreboard board, String name, String entry, String prefix) {
      Team team = board.registerNewTeam(name);
      team.addEntry(entry);
      team.setPrefix(prefix);
      return team;
    }

    void update(Stats data) {
      set(kills, "§7", data == null ? 0 : data.kills);
      set(deaths, "§7", data == null ? 0 : data.deaths);
      set(streak, "§7", data == null ? 0 : data.killstreak);
      set(coins, "§6", data == null ? 0 : data.coins);
    }

    private void set(Team team, String color, long value) {
      String number = Long.toString(value);
      if (number.length() > 14)
        number = String.format(java.util.Locale.ROOT, "%.1fT", value / 1e12);
      String suffix = color + number;
      if (!team.getSuffix().equals(suffix)) team.setSuffix(suffix);
    }
  }
}
