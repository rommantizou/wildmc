package br.com.wildmc.login;

import br.com.wildmc.core.WildCorePlugin;
import br.com.wildmc.login.auth.Passwords;
import java.io.*;
import java.sql.*;
import java.util.*;
import java.util.concurrent.*;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.plugin.java.JavaPlugin;

public final class WildLogin extends JavaPlugin implements Listener, CommandExecutor {
  private WildCorePlugin core;
  private final Map<UUID, Boolean> registered = new ConcurrentHashMap<>();
  private final Map<UUID, Integer> attempts = new ConcurrentHashMap<>();
  private final Set<UUID> busy = ConcurrentHashMap.newKeySet();
  private final Map<UUID, Long> joined = new ConcurrentHashMap<>();
  private final Set<UUID> arriving = new HashSet<>();
  private ExecutorService worker;

  @Override
  public void onEnable() {
    core = (WildCorePlugin) Bukkit.getPluginManager().getPlugin("wild-core");
    worker = Executors.newFixedThreadPool(2);
    try (Connection db = core.database().openConnection();
        Statement sql = db.createStatement()) {
      sql.executeUpdate(
          "CREATE TABLE IF NOT EXISTS flans_accounts (name VARCHAR(16) PRIMARY KEY, password_hash"
              + " VARCHAR(255) NOT NULL, created_at BIGINT NOT NULL)");
    } catch (SQLException ex) {
      getLogger().severe("Falha ao preparar autenticação.");
      Bukkit.shutdown();
      return;
    }
    getCommand("login").setExecutor(this);
    getCommand("register").setExecutor(this);
    getCommand("wsetlogin").setExecutor(this);
    Bukkit.getMessenger().registerOutgoingPluginChannel(this, "wild:auth");
    Bukkit.getPluginManager().registerEvents(this, this);
    Bukkit.getMessenger().registerOutgoingPluginChannel(this, "BungeeCord");
    Bukkit.getScheduler()
        .runTaskTimer(
            this,
            () -> {
              for (Player p : Bukkit.getOnlinePlayers()) {
                if (admin(p)) continue;
                if (System.currentTimeMillis() - joined.getOrDefault(p.getUniqueId(), 0L)
                    > 120000) {
                  p.kickPlayer("§cTempo para autenticação esgotado.");
                } else prompt(p);
              }
            },
            100L,
            100L);
    for (Player p : Bukkit.getOnlinePlayers()) prepare(p);
  }

  private void prompt(Player p) {
    Boolean exists = registered.get(p.getUniqueId());
    if (exists != null)
      p.sendMessage(
          exists
              ? "§a§lFLANSMC §7» §fUse §e/login <senha>§f."
              : "§a§lFLANSMC §7» §fUse §e/register <senha> <senha>§f para criar sua conta.");
  }

  private boolean admin(Player p) {
    return p.isOp() || p.hasPermission("flans.login.admin") || p.hasPermission("wild.tag.admin");
  }

  private void scoreboard(Player player) {
    org.bukkit.scoreboard.Scoreboard board = Bukkit.getScoreboardManager().getNewScoreboard();
    org.bukkit.scoreboard.Objective objective = board.registerNewObjective("auth", "dummy");
    objective.setDisplayName("§a§lAUTH");
    objective.setDisplaySlot(org.bukkit.scoreboard.DisplaySlot.SIDEBAR);
    String[] lines = {"§0", "§fAguardando...", "§1", "§eflansmc.com.br"};
    for (int i = 0; i < lines.length; i++) objective.getScore(lines[i]).setScore(lines.length - i);
    player.setScoreboard(board);
  }

  private void prepare(Player p) {
    UUID id = p.getUniqueId();
    joined.put(id, System.currentTimeMillis());
    scoreboard(p);
    p.getInventory().clear();
    p.setGameMode(GameMode.ADVENTURE);
    World spawnWorld =
        Bukkit.getWorld(getConfig().getString("spawn.world", p.getWorld().getName()));
    if (spawnWorld == null) spawnWorld = p.getWorld();
    Location spawn = spawnWorld.getSpawnLocation();
    if (getConfig().isSet("spawn.x"))
      spawn =
          new Location(
              spawnWorld,
              getConfig().getDouble("spawn.x"),
              getConfig().getDouble("spawn.y"),
              getConfig().getDouble("spawn.z"),
              (float) getConfig().getDouble("spawn.yaw"),
              (float) getConfig().getDouble("spawn.pitch"));
    Location arrival = spawn.clone().add(0, 7, 0);
    boolean clear = arrival.getY() + 1 < spawnWorld.getMaxHeight();
    for (int y = spawn.getBlockY(); clear && y <= arrival.getBlockY() + 1; y++) {
      clear = !spawnWorld.getBlockAt(spawn.getBlockX(), y, spawn.getBlockZ()).getType().isSolid();
    }
    p.setFlying(false);
    p.setFallDistance(0);
    if (clear) arriving.add(id);
    p.teleport(clear ? arrival : spawn);
    p.setVelocity(new org.bukkit.util.Vector(0, 0, 0));
    Bukkit.getScheduler().runTaskLater(this, () -> arriving.remove(id), 60L);
    worker.execute(
        () -> {
          try (Connection db = core.database().openConnection();
              PreparedStatement q =
                  db.prepareStatement("SELECT name FROM flans_accounts WHERE name=?")) {
            q.setString(1, p.getName().toLowerCase(Locale.ROOT));
            try (ResultSet rs = q.executeQuery()) {
              boolean exists = rs.next();
              Bukkit.getScheduler()
                  .runTask(
                      this,
                      () -> {
                        if (p.isOnline()) {
                          registered.put(id, exists);
                          prompt(p);
                        }
                      });
            }
          } catch (SQLException ex) {
            Bukkit.getScheduler()
                .runTask(this, () -> p.kickPlayer("§cAutenticação indisponível. Tente novamente."));
          }
        });
  }

  @Override
  public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
    if (!(sender instanceof Player)) return true;
    Player p = (Player) sender;
    if (command.getName().equals("wsetlogin")) {
      if (!admin(p)) {
        p.sendMessage("§cEsse comando não existe.");
        return true;
      }
      Location at = p.getLocation();
      getConfig().set("spawn.world", at.getWorld().getName());
      getConfig().set("spawn.x", at.getX());
      getConfig().set("spawn.y", at.getY());
      getConfig().set("spawn.z", at.getZ());
      getConfig().set("spawn.yaw", at.getYaw());
      getConfig().set("spawn.pitch", at.getPitch());
      saveConfig();
      at.getWorld().setSpawnLocation(at.getBlockX(), at.getBlockY(), at.getBlockZ());
      p.sendMessage("§aSpawn do Login definido com sucesso!");
      return true;
    }
    UUID id = p.getUniqueId();
    Boolean exists = registered.get(id);
    if (exists == null) {
      p.sendMessage("§eAguarde o carregamento da conta.");
      return true;
    }
    boolean register = command.getName().equals("register");
    if (register == exists) {
      prompt(p);
      return true;
    }
    if (args.length != (register ? 2 : 1)) {
      prompt(p);
      return true;
    }
    if (args[0].length() < 6 || args[0].length() > 64) {
      p.sendMessage("§cA senha deve ter entre 6 e 64 caracteres.");
      return true;
    }
    if (register && !args[0].equals(args[1])) {
      p.sendMessage("§cAs senhas não são iguais.");
      return true;
    }
    if (!busy.add(id)) return true;
    String password = args[0];
    worker.execute(
        () -> {
          boolean success = false;
          try (Connection db = core.database().openConnection()) {
            if (register) {
              try (PreparedStatement q =
                  db.prepareStatement(
                      "INSERT INTO flans_accounts (name,password_hash,created_at) VALUES (?,?,?)")) {
                q.setString(1, p.getName().toLowerCase(Locale.ROOT));
                q.setString(2, Passwords.hash(password));
                q.setLong(3, System.currentTimeMillis());
                q.executeUpdate();
                success = true;
              }
            } else {
              try (PreparedStatement q =
                  db.prepareStatement("SELECT password_hash FROM flans_accounts WHERE name=?")) {
                q.setString(1, p.getName().toLowerCase(Locale.ROOT));
                try (ResultSet rs = q.executeQuery()) {
                  success = rs.next() && Passwords.verify(password, rs.getString(1));
                }
              }
            }
          } catch (Exception ex) {
            getLogger().warning("Falha ao autenticar conta: " + ex.getClass().getSimpleName());
          }
          final boolean ok = success;
          Bukkit.getScheduler()
              .runTask(
                  this,
                  () -> {
                    busy.remove(id);
                    if (!p.isOnline()) return;
                    if (!ok) {
                      if (attempts.merge(id, 1, Integer::sum) >= 5)
                        p.kickPlayer("§cMuitas tentativas. Reconecte para tentar novamente.");
                      else p.sendMessage("§cNão foi possível autenticar. Confira sua senha.");
                      return;
                    }
                    registered.put(id, true);
                    p.sendMessage(
                        admin(p)
                            ? "§aAutenticado! Modo administrativo do Login liberado."
                            : "§aAutenticado! Conectando ao lobby...");
                    try {
                      ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                      DataOutputStream data = new DataOutputStream(bytes);
                      data.writeUTF(id.toString());
                      data.writeBoolean(false);
                      p.sendPluginMessage(this, "wild:auth", bytes.toByteArray());
                    } catch (IOException ex) {
                      p.kickPlayer("§cFalha ao transferir. Reconecte.");
                    }
                  });
        });
    return true;
  }

  @EventHandler
  public void join(PlayerJoinEvent e) {
    e.setJoinMessage(null);
    prepare(e.getPlayer());
  }

  @EventHandler
  public void quit(PlayerQuitEvent e) {
    UUID id = e.getPlayer().getUniqueId();
    registered.remove(id);
    attempts.remove(id);
    busy.remove(id);
    joined.remove(id);
    e.setQuitMessage(null);
  }

  @EventHandler
  public void move(PlayerMoveEvent e) {
    if (admin(e.getPlayer())) return;
    if (arriving.contains(e.getPlayer().getUniqueId()) && e.getTo().getY() <= e.getFrom().getY()) {
      Location to = e.getTo().clone();
      to.setX(e.getFrom().getX());
      to.setZ(e.getFrom().getZ());
      e.setTo(to);
      if (e.getPlayer().isOnGround()) arriving.remove(e.getPlayer().getUniqueId());
      return;
    }
    if (e.getTo().getX() != e.getFrom().getX()
        || e.getTo().getY() != e.getFrom().getY()
        || e.getTo().getZ() != e.getFrom().getZ()) e.setTo(e.getFrom());
  }

  @EventHandler
  public void chat(AsyncPlayerChatEvent e) {
    e.setCancelled(true);
  }

  @EventHandler
  public void command(PlayerCommandPreprocessEvent e) {
    if (admin(e.getPlayer())) return;
    String cmd = e.getMessage().split(" ")[0].toLowerCase(Locale.ROOT);
    if (!Arrays.asList("/login", "/logar", "/register", "/registrar").contains(cmd)) {
      e.setCancelled(true);
      prompt(e.getPlayer());
    }
  }

  @EventHandler
  public void damage(EntityDamageEvent e) {
    e.setCancelled(true);
  }

  @EventHandler
  public void hunger(FoodLevelChangeEvent e) {
    e.setCancelled(true);
  }

  @EventHandler
  public void spawn(CreatureSpawnEvent e) {
    e.setCancelled(true);
  }

  @EventHandler
  public void interact(PlayerInteractEvent e) {
    e.setCancelled(true);
  }

  @EventHandler
  public void inventory(InventoryClickEvent e) {
    e.setCancelled(true);
  }

  @EventHandler
  public void drag(InventoryDragEvent e) {
    e.setCancelled(true);
  }

  @EventHandler
  public void drop(PlayerDropItemEvent e) {
    e.setCancelled(true);
  }

  @EventHandler
  public void pickup(PlayerPickupItemEvent e) {
    e.setCancelled(true);
  }

  @EventHandler
  public void breakBlock(BlockBreakEvent e) {
    e.setCancelled(true);
  }

  @EventHandler
  public void place(BlockPlaceEvent e) {
    e.setCancelled(true);
  }

  @Override
  public void onDisable() {
    if (worker != null) worker.shutdownNow();
  }
}
