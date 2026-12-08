package br.com.wildmc.core.service;

import br.com.wildmc.core.WildCorePlugin;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.AsyncPlayerChatEvent;

public final class TagService implements Listener, CommandExecutor {
  private final WildCorePlugin plugin;
  private final Map<UUID, String> selected = new ConcurrentHashMap<>();
  private final Map<UUID, String> savageColors = new ConcurrentHashMap<>();
  private final Map<UUID, String> chatNames = new ConcurrentHashMap<>();
  private final String[] ids = {
    "admin",
    "mod+",
    "mod",
    "trial",
    "partner+",
    "partner",
    "studio",
    "tiktok",
    "stream",
    "shorts",
    "builder",
    "alpha",
    "beta",
    "2027",
    "2026",
    "2025",
    "ferias",
    "natal",
    "spooky",
    "top",
    "destaque",
    "savage",
    "champion",
    "wild",
    "native",
    "vip"
  };
  private final String[] labels = {
    "§4§lADMIN",
    "§5§lMOD+",
    "§5§lMOD",
    "§d§lTRIAL",
    "§3§lPARTNER+",
    "§b§lPARTNER",
    "§2§lSTUDIO",
    "§5§lTIKTOK",
    "§5§lSTREAM",
    "§4§lSHORTS",
    "§b§lBUILDER",
    "§6§lALPHA",
    "§1§lBETA",
    "§b§l2027",
    "§b§l2026",
    "§b§l2025",
    "§a§lFÉRIAS",
    "§c§lNATAL",
    "§5§lSPOOKY",
    "§f§lTOP",
    "§6§lDESTAQUE",
    "§2§lSAVAGE",
    "§6§lCHAMPION",
    "§6§lWILD",
    "§e§lNATIVE",
    "§a§lVIP"
  };
  private final File file;
  private final PlayerDataService shared;

  public TagService(WildCorePlugin plugin) throws Exception {
    this.plugin = plugin;
    shared = plugin.services().get(PlayerDataService.class);
    shared.migrate(new File(plugin.getDataFolder(), "tags.yml"), "tag");
    shared.migrate(new File(plugin.getDataFolder(), "savage-colors.yml"), "savage-color");
    file = new File(plugin.getDataFolder(), "tags.yml");
    File colorsFile = new File(plugin.getDataFolder(), "savage-colors.yml");
    if (colorsFile.exists())
      try (Reader reader =
          new InputStreamReader(new FileInputStream(colorsFile), StandardCharsets.UTF_8)) {
        YamlConfiguration colors = YamlConfiguration.loadConfiguration(reader);
        for (String key : colors.getKeys(false))
          savageColors.put(UUID.fromString(key), colors.getString(key));
      }
    if (file.exists())
      try (Reader reader =
          new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8)) {
        YamlConfiguration data = YamlConfiguration.loadConfiguration(reader);
        for (String key : data.getKeys(false))
          selected.put(UUID.fromString(key), data.getString(key));
      }
  }

  public String display(Player player) {
    String id = shared.get(player.getUniqueId(), "tag").getString("value");
    if (id == null) selected.remove(player.getUniqueId());
    else selected.put(player.getUniqueId(), id);
    savageColors.put(
        player.getUniqueId(),
        shared.get(player.getUniqueId(), "savage-color").getString("value", "2"));
    for (int i = 0; i < ids.length; i++)
      if (ids[i].equals(id) && hasAccess(player, id)) {
        if (id.equals("savage"))
          return "§" + savageColors.getOrDefault(player.getUniqueId(), "2") + "§lSAVAGE";
        return labels[i];
      }
    return "";
  }

  public boolean hasAccess(Player player, String id) {
    return player.hasPermission("wild.tag." + id)
        || plugin
            .services()
            .get(br.com.wildmc.core.shop.ShopService.class)
            .hasRank(player.getUniqueId(), id);
  }

  public boolean alwaysVisible(Player player) {
    String[] privileged = {
      "admin",
      "mod+",
      "mod",
      "trial",
      "partner+",
      "partner",
      "studio",
      "tiktok",
      "stream",
      "shorts",
      "builder"
    };
    for (String id : privileged) if (player.hasPermission("wild.tag." + id)) return true;
    return false;
  }

  public void setSavageColor(Player player, String color) {
    if (!hasAccess(player, "savage") || !color.matches("[0-9a-f]")) return;
    savageColors.put(player.getUniqueId(), color);
    YamlConfiguration sharedColor = new YamlConfiguration();
    sharedColor.set("value", color);
    shared.put(player.getUniqueId(), "savage-color", sharedColor);
    YamlConfiguration data = new YamlConfiguration();
    savageColors.forEach((id, value) -> data.set(id.toString(), value));
    try (Writer writer =
        new OutputStreamWriter(
            new FileOutputStream(new File(plugin.getDataFolder(), "savage-colors.yml")),
            StandardCharsets.UTF_8)) {
      writer.write(data.saveToString());
    } catch (IOException exception) {
      throw new IllegalStateException("Falha ao salvar cor Savage", exception);
    }
  }

  public String prefix(Player player) {
    String tag = display(player);
    return tag.isEmpty() ? "§7" : tag + " " + tag.substring(0, 2);
  }

  public void start() {
    plugin.getCommand("tag").setExecutor(this);
    Bukkit.getPluginManager().registerEvents(this, plugin);
    Bukkit.getScheduler()
        .runTaskTimer(
            plugin,
            () -> {
              for (Player player : Bukkit.getOnlinePlayers()) {
                String prefix = prefix(player);
                String name = prefix + player.getName();
                if (!name.equals(player.getDisplayName())) player.setDisplayName(name);
                chatNames.put(player.getUniqueId(), name);
                int priority = ids.length;
                String active = selected.get(player.getUniqueId());
                for (int i = 0; i < ids.length; i++) {
                  if (ids[i].equals(active) && hasAccess(player, active)) {
                    priority = i;
                    break;
                  }
                }
                for (Player viewer : Bukkit.getOnlinePlayers()) {
                  org.bukkit.scoreboard.Scoreboard board = viewer.getScoreboard();
                  String teamName =
                      "wt"
                          + String.format(java.util.Locale.ROOT, "%03d", priority)
                          + player.getUniqueId().toString().replace("-", "").substring(0, 11);
                  for (org.bukkit.scoreboard.Team previous : new HashSet<>(board.getTeams())) {
                    if (previous.getName().startsWith("wt")
                        && !previous.getName().equals(teamName)
                        && previous.hasEntry(player.getName())) {
                      previous.removeEntry(player.getName());
                      if (previous.getEntries().isEmpty()) previous.unregister();
                    }
                  }
                  org.bukkit.scoreboard.Team team = board.getTeam(teamName);
                  if (team == null) team = board.registerNewTeam(teamName);
                  if (!team.getPrefix().equals(prefix)) team.setPrefix(prefix);
                  String suffix =
                      plugin.services().get(PlayerSuffixService.class).get(player.getUniqueId());
                  if (!team.getSuffix().equals(suffix)) team.setSuffix(suffix);
                  if (!team.hasEntry(player.getName())) team.addEntry(player.getName());
                }
              }
            },
            1L,
            20L);
  }

  private void save() throws IOException {
    YamlConfiguration data = new YamlConfiguration();
    selected.forEach((id, tag) -> data.set(id.toString(), tag));
    try (Writer writer =
        new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8)) {
      writer.write(data.saveToString());
    }
  }

  private void choose(Player player, String id) {
    if (id.equals("férias")) id = "ferias";
    if (!id.equals("off") && (!Arrays.asList(ids).contains(id) || !hasAccess(player, id))) {
      player.sendMessage("§cVoce nao tem acesso a essa tag.");
      return;
    }
    String previous = selected.get(player.getUniqueId());
    if (id.equals("off")) selected.remove(player.getUniqueId());
    else selected.put(player.getUniqueId(), id);
    try {
      YamlConfiguration chosen = new YamlConfiguration();
      if (!id.equals("off")) chosen.set("value", id);
      shared.put(player.getUniqueId(), "tag", chosen);
      save();
    } catch (IOException exception) {
      if (previous == null) selected.remove(player.getUniqueId());
      else selected.put(player.getUniqueId(), previous);
      player.sendMessage("§cNao foi possivel salvar sua tag.");
      return;
    }
    player.setDisplayName(prefix(player) + player.getName());
    chatNames.put(player.getUniqueId(), prefix(player) + player.getName());
    player.sendMessage("§aTag selecionada: " + (id.equals("off") ? "§7Membro" : display(player)));
  }

  @Override
  public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
    if (!(sender instanceof Player)) {
      sender.sendMessage("Use dentro do jogo.");
      return true;
    }
    Player player = (Player) sender;
    if (args.length > 0) {
      String tagId = args[0].toLowerCase(Locale.ROOT);
      choose(player, tagId.equals("membro") ? "off" : tagId);
      return true;
    }
    net.md_5.bungee.api.chat.TextComponent message =
        new net.md_5.bungee.api.chat.TextComponent("Suas tags: ");
    message.setColor(net.md_5.bungee.api.ChatColor.GREEN);
    boolean first = true;
    for (int i = 0; i < ids.length; i++) {
      if (!hasAccess(player, ids[i])) continue;
      if (!first) {
        net.md_5.bungee.api.chat.TextComponent separator =
            new net.md_5.bungee.api.chat.TextComponent(", ");
        separator.setColor(net.md_5.bungee.api.ChatColor.GRAY);
        message.addExtra(separator);
      }
      String name = ChatColor.stripColor(labels[i]).toLowerCase(Locale.ROOT);
      String display =
          labels[i].substring(0, 2) + Character.toUpperCase(name.charAt(0)) + name.substring(1);
      net.md_5.bungee.api.chat.TextComponent tag =
          new net.md_5.bungee.api.chat.TextComponent(
              net.md_5.bungee.api.chat.TextComponent.fromLegacyText(display));
      tag.setClickEvent(
          new net.md_5.bungee.api.chat.ClickEvent(
              net.md_5.bungee.api.chat.ClickEvent.Action.RUN_COMMAND, "/tag " + ids[i]));
      tag.setHoverEvent(
          new net.md_5.bungee.api.chat.HoverEvent(
              net.md_5.bungee.api.chat.HoverEvent.Action.SHOW_TEXT,
              net.md_5.bungee.api.chat.TextComponent.fromLegacyText(
                  "§eClique para selecionar " + display + "§e.")));
      message.addExtra(tag);
      first = false;
    }
    if (!first) message.addExtra(new net.md_5.bungee.api.chat.TextComponent("§7, "));
    net.md_5.bungee.api.chat.TextComponent member =
        new net.md_5.bungee.api.chat.TextComponent("Membro");
    member.setColor(net.md_5.bungee.api.ChatColor.GRAY);
    member.setClickEvent(
        new net.md_5.bungee.api.chat.ClickEvent(
            net.md_5.bungee.api.chat.ClickEvent.Action.RUN_COMMAND, "/tag membro"));
    member.setHoverEvent(
        new net.md_5.bungee.api.chat.HoverEvent(
            net.md_5.bungee.api.chat.HoverEvent.Action.SHOW_TEXT,
            net.md_5.bungee.api.chat.TextComponent.fromLegacyText(
                "§eClique para selecionar Membro.")));
    message.addExtra(member);
    player.spigot().sendMessage(message);
    return true;
  }

  @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
  public void chat(AsyncPlayerChatEvent e) {
    String name =
        chatNames.getOrDefault(e.getPlayer().getUniqueId(), e.getPlayer().getDisplayName());
    String suffix =
        plugin.services().get(PlayerSuffixService.class).get(e.getPlayer().getUniqueId());
    e.setFormat((name + suffix).replace("%", "%%") + " §7» §f%2$s");
  }

  @EventHandler
  public void quit(org.bukkit.event.player.PlayerQuitEvent e) {
    chatNames.remove(e.getPlayer().getUniqueId());
    plugin.services().get(PlayerSuffixService.class).clear(e.getPlayer().getUniqueId());
  }
}
