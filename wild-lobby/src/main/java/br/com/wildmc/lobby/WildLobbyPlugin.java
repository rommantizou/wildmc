package br.com.wildmc.lobby;

import br.com.wildmc.core.WildCorePlugin;
import br.com.wildmc.core.service.tag.RankService;
import br.com.wildmc.lobby.menu.WallsMenu;
import br.com.wildmc.lobby.npc.LobbyNpcs;
import br.com.wildmc.lobby.shop.ShopMenus;
import br.com.wildmc.shared.ui.hotbar.LobbyHotbar;
import br.com.wildmc.shared.ui.navigation.GameSelector;
import br.com.wildmc.shared.ui.navigation.LobbySelector;
import br.com.wildmc.shared.ui.profile.ProfileMenus;
import br.com.wildmc.shared.ui.protection.Protections;
import br.com.wildmc.shared.ui.visibility.PlayerVisibility;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scoreboard.*;

public final class WildLobbyPlugin extends JavaPlugin implements Listener {
  private final Map<UUID, Board> boards = new HashMap<>();
  private WildCorePlugin core;

  @Override
  public void onEnable() {
    saveDefaultConfig();
    core = (WildCorePlugin) Bukkit.getPluginManager().getPlugin("wild-core");
    if (core == null || !core.isEnabled()) {
      Bukkit.getPluginManager().disablePlugin(this);
      return;
    }
    Bukkit.getPluginManager().registerEvents(this, this);
    br.com.wildmc.shared.ui.spawn.LobbyCommand.register(this, this::lobbySpawn);
    Protections protections = new Protections(this, this::lobbySpawn, "wild.lobby.build");
    Bukkit.getPluginManager().registerEvents(protections, this);
    getCommand("wbuild").setExecutor(protections);
    protections.start();
    new LobbyHotbar(this).start();
    new br.com.wildmc.shared.ui.flight.FlightCommand(this, "wild.lobby.fly").start();
    new PlayerVisibility(this).start();
    new LobbySelector(this).start();
    new GameSelector(this).start();
    new ProfileMenus(this).start();
    ShopMenus shop = new ShopMenus(this);
    shop.start();
    WallsMenu walls = new WallsMenu(this);
    walls.start();
    new LobbyNpcs(this, shop, walls).start();
    for (Player player : Bukkit.getOnlinePlayers()) attach(player);
    Bukkit.getScheduler()
        .runTaskTimer(
            this,
            () -> {
              for (Player player : Bukkit.getOnlinePlayers()) {
                if (!boards.containsKey(player.getUniqueId())) attach(player);
                Board board = boards.get(player.getUniqueId());
                board.update(player);
                if (player.getScoreboard() != board.scoreboard)
                  player.setScoreboard(board.scoreboard);
              }
            },
            1L,
            20L);
  }

  private void attach(Player player) {
    Board board = new Board(player.getScoreboard());
    boards.put(player.getUniqueId(), board);
    board.update(player);
    player.setScoreboard(board.scoreboard);
  }

  @EventHandler
  public void onJoin(PlayerJoinEvent event) {
    attach(event.getPlayer());
    Player joined = event.getPlayer();
    Bukkit.getScheduler()
        .runTaskLater(
            this,
            () -> {
              if (!joined.isOnline()) return;
              String[] messages = {
                "§eOlá de novo, " + joined.getName() + ".",
                "§eSinta-se em casa!",
                "§eHora da diversão!",
                "§eUm bolo pra você...",
                "§eBom ver você!",
                "§eBem vindo, " + joined.getName() + "!",
                "§eUm café pra começar?"
              };
              String subtitle =
                  messages[
                      java.util.concurrent.ThreadLocalRandom.current().nextInt(messages.length)];
              net.minecraft.server.v1_8_R3.PlayerConnection connection =
                  ((org.bukkit.craftbukkit.v1_8_R3.entity.CraftPlayer) joined)
                      .getHandle()
                      .playerConnection;
              connection.sendPacket(
                  new net.minecraft.server.v1_8_R3.PacketPlayOutTitle(10, 50, 15));
              connection.sendPacket(
                  new net.minecraft.server.v1_8_R3.PacketPlayOutTitle(
                      net.minecraft.server.v1_8_R3.PacketPlayOutTitle.EnumTitleAction.SUBTITLE,
                      new net.minecraft.server.v1_8_R3.ChatComponentText(subtitle)));
              connection.sendPacket(
                  new net.minecraft.server.v1_8_R3.PacketPlayOutTitle(
                      net.minecraft.server.v1_8_R3.PacketPlayOutTitle.EnumTitleAction.TITLE,
                      new net.minecraft.server.v1_8_R3.ChatComponentText("§a§lWILD")));
            },
            10L);
    Location spawn = lobbySpawn();
    if (spawn != null) event.getPlayer().teleport(spawn);
  }

  Location lobbySpawn() {
    String worldName = getConfig().getString("spawn.world");
    if (worldName == null) return null;
    World world = Bukkit.getWorld(worldName);
    if (world == null) {
      getLogger().warning("Mundo do spawn indisponivel: " + worldName);
      return null;
    }
    return new Location(
        world,
        getConfig().getDouble("spawn.x"),
        getConfig().getDouble("spawn.y"),
        getConfig().getDouble("spawn.z"),
        (float) getConfig().getDouble("spawn.yaw"),
        (float) getConfig().getDouble("spawn.pitch"));
  }

  @Override
  public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
    if (!command.getName().equalsIgnoreCase("wsetlobby")) return false;
    if (!sender.hasPermission("wild.lobby.setspawn")) {
      sender.sendMessage("§cVoce nao tem permissao.");
      return true;
    }
    if (!(sender instanceof Player)) {
      sender.sendMessage("Este comando deve ser usado dentro do jogo.");
      return true;
    }
    if (args.length != 0) {
      sender.sendMessage("§cUse /wsetlobby");
      return true;
    }
    Location location = ((Player) sender).getLocation();
    getConfig().set("spawn.world", location.getWorld().getName());
    getConfig().set("spawn.x", location.getX());
    getConfig().set("spawn.y", location.getY());
    getConfig().set("spawn.z", location.getZ());
    getConfig().set("spawn.yaw", location.getYaw());
    getConfig().set("spawn.pitch", location.getPitch());
    saveConfig();
    sender.sendMessage("§aSpawn do Lobby definido!");
    return true;
  }

  @EventHandler
  public void onQuit(PlayerQuitEvent event) {
    boards.remove(event.getPlayer().getUniqueId());
  }

  @Override
  public void onDisable() {
    Bukkit.getScheduler().cancelTasks(this);
    for (Player player : Bukkit.getOnlinePlayers()) {
      Board board = boards.get(player.getUniqueId());
      if (board != null && player.getScoreboard() == board.scoreboard)
        player.setScoreboard(board.previous);
    }
    boards.clear();
  }

  private final class Board {
    final Scoreboard previous;
    final Scoreboard scoreboard = Bukkit.getScoreboardManager().getNewScoreboard();
    final Team rank;
    final Team players;

    Board(Scoreboard previous) {
      this.previous = previous;
      Objective objective = scoreboard.registerNewObjective("wild", "dummy");
      objective.setDisplayName("§2§lWILD");
      objective.setDisplaySlot(DisplaySlot.SIDEBAR);
      String[] lines = {
        "",
        "§fRank: ",
        "",
        "§fLobby: §7#" + getConfig().getInt("lobby-id", 1),
        "§fJogadores: ",
        "",
        "§ewildmc.com.br"
      };
      Team[] teams = new Team[lines.length];
      for (int i = 0; i < lines.length; i++) {
        String entry = ChatColor.values()[i].toString() + "§r";
        Team team = scoreboard.registerNewTeam("line" + i);
        team.addEntry(entry);
        team.setPrefix(lines[i]);
        objective.getScore(entry).setScore(lines.length - i);
        teams[i] = team;
      }
      rank = teams[1];
      players = teams[4];
    }

    void update(Player player) {
      String value =
          core.services().get(br.com.wildmc.core.service.tag.TagService.class).display(player);
      if (!value.isEmpty()) {
        String text = ChatColor.stripColor(value).toLowerCase(java.util.Locale.ROOT);
        value = value.substring(0, 2) + Character.toUpperCase(text.charAt(0)) + text.substring(1);
      }
      if (value.isEmpty()) value = core.services().get(RankService.class).displayName(player);
      if (value == null) value = "§7Membro";
      if (value.length() > 16) value = value.substring(0, 16);
      if (value.endsWith("§")) value = value.substring(0, value.length() - 1);
      if (!rank.getSuffix().equals(value)) rank.setSuffix(value);
      String count = "§b" + Bukkit.getOnlinePlayers().size();
      if (!players.getSuffix().equals(count)) players.setSuffix(count);
    }
  }
}
