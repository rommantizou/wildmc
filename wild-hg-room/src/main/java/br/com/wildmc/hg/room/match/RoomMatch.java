package br.com.wildmc.hg.room.match;

import br.com.wildmc.core.WildCorePlugin;
import br.com.wildmc.core.service.data.PlayerDataService;
import java.util.*;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.*;
import org.bukkit.plugin.java.JavaPlugin;

public final class RoomMatch implements Listener, CommandExecutor, TabCompleter, AutoCloseable {
  private final JavaPlugin plugin;
  private final Supplier<Location> waiting;
  private final Runnable publish;
  private final MatchState state = new MatchState();
  private final PlayerDataService data;
  private final VictoryCelebration celebration;
  private Runnable statsSaved = () -> {};
  private Runnable finished = () -> {};

  public void onFinished(Runnable action) {
    finished = action;
  }

  public void reset() {
    celebration.close();
    state.reset();
  }

  public void onStatsSaved(Runnable action) {
    statsSaved = action;
  }

  public RoomMatch(JavaPlugin plugin, Supplier<Location> waiting, Runnable publish) {
    this.plugin = plugin;
    this.waiting = waiting;
    this.publish = publish;
    celebration = new VictoryCelebration(plugin);
    data =
        ((WildCorePlugin) Bukkit.getPluginManager().getPlugin("wild-core"))
            .services()
            .get(PlayerDataService.class);
  }

  public MatchState.Phase phase() {
    return state.phase();
  }

  public int invincibilitySeconds() {
    return state.invincibilitySeconds();
  }

  public int aliveCount() {
    return state.aliveCount();
  }

  public boolean playing(Player player) {
    return phase() == MatchState.Phase.RUNNING && state.alive(player.getUniqueId());
  }

  public void damage(EntityDamageEvent event) {
    if (!(event.getEntity() instanceof Player)) return;
    Player victim = (Player) event.getEntity();
    boolean playerAttack = false;
    if (event instanceof EntityDamageByEntityEvent) {
      Entity source = ((EntityDamageByEntityEvent) event).getDamager();
      playerAttack =
          source instanceof Player
              || source instanceof Projectile
                  && ((Projectile) source).getShooter() instanceof Player
              || source instanceof TNTPrimed && ((TNTPrimed) source).getSource() instanceof Player;
    }
    if (victim.getGameMode() == GameMode.SPECTATOR
        || phase() == MatchState.Phase.RUNNING && !playing(victim)
        || !state.allowsDamage(playerAttack)) event.setCancelled(true);
  }

  @Override
  public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
    if (!sender.hasPermission("wild.hg.room.admin")) {
      sender.sendMessage("§cEsse comando não existe.");
      return true;
    }
    if (args.length == 1) {
      switch (args[0].toLowerCase(Locale.ROOT)) {
        case "start":
          start(sender);
          return true;
        case "dano":
        case "pvp":
          if (phase() == MatchState.Phase.FINISHED) {
            sender.sendMessage("§cA partida já foi encerrada.");
            return true;
          }
          boolean pvp = args[0].equalsIgnoreCase("pvp");
          boolean enabled = pvp ? state.togglePvp() : state.toggleDamage();
          Bukkit.broadcastMessage(
              "§e"
                  + (pvp ? "PvP" : "Dano do ambiente")
                  + (enabled ? " §aativado." : " §cdesativado."));
          return true;
        default:
          break;
      }
    }
    sender.sendMessage("§e/whg <start|dano|pvp>");
    return true;
  }

  private void start(CommandSender sender) {
    if (phase() != MatchState.Phase.WAITING) {
      sender.sendMessage("§cEsta partida já foi iniciada.");
      return;
    }
    Location spawn = waiting.get();
    if (spawn == null) {
      sender.sendMessage("§cA sala ainda está sendo preparada.");
      return;
    }
    List<Player> players =
        Bukkit.getOnlinePlayers().stream()
            .filter(p -> !p.isDead() && p.getGameMode() != GameMode.SPECTATOR)
            .collect(Collectors.toList());
    if (players.isEmpty()) {
      sender.sendMessage("§cNão há jogadores para iniciar a partida.");
      return;
    }
    List<Location> positions = new ArrayList<>();
    for (int i = 0; i < players.size(); i++) {
      double angle = 2 * Math.PI * i / players.size();
      Location position =
          safePosition(
              spawn.getWorld(),
              (int) Math.round(Math.cos(angle) * 24),
              (int) Math.round(Math.sin(angle) * 24));
      if (position == null) {
        sender.sendMessage("§cNão foi encontrado um spawn seguro no terreno.");
        return;
      }
      positions.add(position);
    }
    for (int i = 0; i < players.size(); i++) {
      if (!players.get(i).teleport(positions.get(i))) {
        for (Player player : players) player.teleport(spawn);
        sender.sendMessage("§cNão foi possível posicionar os jogadores. A partida não iniciou.");
        return;
      }
    }
    state.start(players.stream().map(Player::getUniqueId).collect(Collectors.toList()));
    for (Player player : players) {
      player.closeInventory();
      player.getInventory().clear();
      player.getInventory().setArmorContents(null);
      player.setFlying(false);
      player.setAllowFlight(false);
      player.setGameMode(GameMode.SURVIVAL);
      player.setHealth(player.getMaxHealth());
      player.setFoodLevel(20);
      player.setSaturation(20);
      player.setFireTicks(0);
      player.setFallDistance(0);
    }
    Bukkit.broadcastMessage("§aA partida de HG começou!");
    if (phase() == MatchState.Phase.FINISHED) announceEnd();
    publish.run();
  }

  private Location safePosition(World world, int x, int z) {
    int top = Math.min(plugin.getConfig().getInt("waiting-base-y", 180) - 10,
        plugin.getConfig().getInt("match.spawn-max-y", 150));
    for (int radius = 0; radius <= 12; radius++) {
      for (int dx = -radius; dx <= radius; dx++) {
        for (int dz = -radius; dz <= radius; dz++) {
          if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) continue;
          for (int y = top; y > 40; y--) {
            Material floor = world.getBlockAt(x + dx, y, z + dz).getType();
            if (floor != Material.GRASS
                && floor != Material.DIRT
                && floor != Material.SAND
                && floor != Material.STONE) continue;
            if (world.getBlockAt(x + dx, y + 1, z + dz).getType() == Material.AIR
                && world.getBlockAt(x + dx, y + 2, z + dz).getType() == Material.AIR)
              return new Location(world, x + dx + .5, y + 1, z + dz + .5);
          }
        }
      }
    }
    return null;
  }

  @EventHandler
  public void death(PlayerDeathEvent event) {
    if (!playing(event.getEntity())) return;
    event.setDeathMessage(null);
    Player killer = event.getEntity().getKiller();
    if (killer != null && killer != event.getEntity() && playing(killer))
      record(killer.getUniqueId(), "kills");
    eliminate(event.getEntity());
  }

  @EventHandler
  public void quit(PlayerQuitEvent event) {
    eliminate(event.getPlayer());
  }

  @EventHandler
  public void respawn(PlayerRespawnEvent event) {
    if (phase() == MatchState.Phase.WAITING) return;
    Bukkit.getScheduler()
        .runTask(
            plugin,
            () -> {
              Player player = event.getPlayer();
              if (player.isOnline()) player.setGameMode(GameMode.SPECTATOR);
            });
  }

  private void eliminate(Player player) {
    if (!state.eliminate(player.getUniqueId())) return;
    if (phase() == MatchState.Phase.FINISHED) announceEnd();
    publish.run();
  }

  private void announceEnd() {
    UUID winner = state.winner();
    Player player = winner == null ? null : Bukkit.getPlayer(winner);
    if (player != null) {
      record(player.getUniqueId(), "wins");
      celebration.start(player);
    }
    Bukkit.broadcastMessage(
        player == null
            ? "§ePartida encerrada sem vencedor."
            : "§a§lVITÓRIA! §f" + player.getName() + " §avenceu a partida de HG!");
    finished.run();
  }

  private void record(UUID player, String stat) {
    String path = "stats.hg.hg-" + stat;
    java.util.concurrent.CompletableFuture<Void> saved =
        data.update(player, "profile", profile -> profile.set(path, profile.getLong(path, 0) + 1));
    if (stat.equals("kills")) {
      Player killer = Bukkit.getPlayer(player);
      String name = killer == null ? player.toString().substring(0, 8) : killer.getName();
      long reward = Math.max(0, plugin.getConfig().getLong("ranks.xp-per-kill", 10));
      br.com.wildmc.core.service.rank.XpService xp =
          ((WildCorePlugin) Bukkit.getPluginManager().getPlugin("wild-core")).services()
              .get(br.com.wildmc.core.service.rank.XpService.class);
      saved = saved.thenCompose(ignored -> xp.submit(() -> {
        xp.repository().add(br.com.wildmc.core.service.rank.RankRepository.Mode.HG, player, name, reward);
        return null;
      }));
    }
    saved.thenRun(
            () -> {
              if (plugin.isEnabled()) Bukkit.getScheduler().runTask(plugin, () -> statsSaved.run());
            }).exceptionally(error -> {
              plugin.getLogger().log(java.util.logging.Level.SEVERE, "Falha ao salvar estatística/XP do HG", error);
              return null;
            });
  }

  @Override
  public void close() {
    celebration.close();
  }

  @Override
  public List<String> onTabComplete(
      CommandSender sender, Command command, String alias, String[] args) {
    if (!sender.hasPermission("wild.hg.room.admin") || args.length != 1)
      return Collections.emptyList();
    return Arrays.asList("start", "dano", "pvp").stream()
        .filter(s -> s.startsWith(args[0].toLowerCase(Locale.ROOT)))
        .collect(Collectors.toList());
  }
}
