package br.com.wildmc.core.service.tag;

import br.com.wildmc.core.WildCorePlugin;
import br.com.wildmc.core.service.data.PlayerDataService;
import java.io.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import org.bukkit.scoreboard.Scoreboard;

public final class TagService implements Listener, CommandExecutor, AutoCloseable {
  private final WildCorePlugin plugin;
  private final Map<UUID, Choice> choices = new HashMap<>();
  private final Map<UUID, Appearance> appearances = new LinkedHashMap<>();
  private final Map<UUID, Scoreboard> viewerBoards = new HashMap<>();
  private final Set<Scoreboard> knownBoards = Collections.newSetFromMap(new WeakHashMap<>());
  private final Map<UUID, String> chatNames = new ConcurrentHashMap<>();
  private final Map<UUID,String[]> nametagOverrides=new HashMap<>();

  /** Temporary match appearance; does not change the selected tag or chat format. */
  public void setNametag(UUID player,String prefix,String suffix) {
    if(prefix.length()>16||suffix.length()>16)throw new IllegalArgumentException("Nametag excede 16 caracteres.");
    String[] previous=nametagOverrides.get(player);
    if(previous!=null&&previous[0].equals(prefix)&&previous[1].equals(suffix))return;
    nametagOverrides.put(player,new String[]{prefix,suffix});refresh();
  }
  public void clearNametag(UUID player) {
    if(nametagOverrides.remove(player)!=null)refresh();
  }
  public void refreshNametags(){refresh();}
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
  private final PlayerDataService shared;

  private static final class Choice {
    final String id, color;

    Choice(String id, String color) {
      this.id = id;
      this.color = color != null && color.matches("[0-9a-f]") ? color : "2";
    }
  }

  private static final class Appearance {
    final UUID id;
    final String entry, prefix, suffix;
    final int priority;

    Appearance(UUID id, String entry, String prefix, String suffix, int priority) {
      this.id = id;
      this.entry = entry;
      this.prefix = prefix;
      this.suffix = suffix;
      this.priority = priority;
    }

    boolean same(Appearance other) {
      return other != null
          && entry.equals(other.entry)
          && prefix.equals(other.prefix)
          && suffix.equals(other.suffix)
          && priority == other.priority;
    }

    void apply(Scoreboard board) {
      PlayerTeams.sync(board, id, entry, priority, prefix, suffix);
    }
  }

  public TagService(WildCorePlugin plugin) throws Exception {
    this.plugin = plugin;
    shared = plugin.services().get(PlayerDataService.class);
    shared.migrate(new File(plugin.getDataFolder(), "tags.yml"), "tag");
    shared.migrate(new File(plugin.getDataFolder(), "savage-colors.yml"), "savage-color");
  }

  private Choice choice(Player player) {
    return choices.computeIfAbsent(
        player.getUniqueId(),
        id ->
            new Choice(
                shared.get(id, "tag").getString("value"),
                shared.get(id, "savage-color").getString("value", "2")));
  }

  public String display(Player player) {
    Choice choice = choice(player);
    String id = choice.id;
    for (int i = 0; i < ids.length; i++)
      if (ids[i].equals(id) && hasAccess(player, id)) {
        if (id.equals("savage")) return "§" + choice.color + "§lSAVAGE";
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
    YamlConfiguration sharedColor = new YamlConfiguration();
    sharedColor.set("value", color);
    shared.put(player.getUniqueId(), "savage-color", sharedColor);
    choices.put(player.getUniqueId(), new Choice(choice(player).id, color));
    refresh();
  }

  public String prefix(Player player) {
    String tag = display(player);
    return tag.isEmpty() ? "§7" : tag + " " + tag.substring(0, 2);
  }

  public void start() {
    plugin.getCommand("tag").setExecutor(this);
    Bukkit.getPluginManager().registerEvents(this, plugin);
    Bukkit.getScheduler().runTaskTimer(plugin, this::refresh, 1L, 20L);
  }

  private void refresh() {
    Set<Scoreboard> activeBoards = new HashSet<>(), newBoards = new HashSet<>();
    List<Appearance> changed = new ArrayList<>();
    PlayerSuffixService suffixes = plugin.services().get(PlayerSuffixService.class);
    for (Player player : Bukkit.getOnlinePlayers()) {
      String prefix = prefix(player);
      String[] override=nametagOverrides.get(player.getUniqueId());
      int priority = ids.length;
      String active = choice(player).id;
      for (int i = 0; i < ids.length; i++) {
        if (ids[i].equals(active) && hasAccess(player, active)) {
          priority = i;
          break;
        }
      }
      Appearance appearance =
          new Appearance(
              player.getUniqueId(),
              player.getName(),
              override==null?prefix:override[0],
              override==null?suffixes.get(player.getUniqueId()):override[1],
              priority);
      if (!appearance.same(appearances.get(player.getUniqueId()))) {
        appearances.put(player.getUniqueId(), appearance);
        changed.add(appearance);
      }
      String name=prefix+player.getName();
      if(!name.equals(player.getDisplayName()))player.setDisplayName(name);
      chatNames.put(player.getUniqueId(),name);
      Scoreboard board = player.getScoreboard();
      activeBoards.add(board);
      knownBoards.add(board);
      if (viewerBoards.put(player.getUniqueId(), board) != board) newBoards.add(board);
    }
    for (Scoreboard board : activeBoards) {
      Collection<Appearance> updates = newBoards.contains(board) ? appearances.values() : changed;
      for (Appearance appearance : updates) appearance.apply(board);
    }
  }

  @EventHandler(priority = EventPriority.MONITOR)
  public void join(PlayerJoinEvent event) {
    Bukkit.getScheduler()
        .runTask(
            plugin,
            () -> {
              if (event.getPlayer().isOnline()) refresh();
            });
  }

  private void choose(Player player, String id) {
    if (id.equals("férias")) id = "ferias";
    if (!id.equals("off") && (!Arrays.asList(ids).contains(id) || !hasAccess(player, id))) {
      player.sendMessage("§cVoce nao tem acesso a essa tag.");
      return;
    }
    Choice previous = choice(player);
    try {
      YamlConfiguration chosen = new YamlConfiguration();
      if (!id.equals("off")) chosen.set("value", id);
      shared.put(player.getUniqueId(), "tag", chosen);
      choices.put(player.getUniqueId(), new Choice(id.equals("off") ? null : id, previous.color));
    } catch (IllegalStateException exception) {
      player.sendMessage("§cNao foi possivel salvar sua tag.");
      return;
    }
    refresh();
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
    String rank = plugin.services().get(PlayerSuffixService.class).chat(e.getPlayer().getUniqueId());
    e.setFormat((name + rank).replace("%", "%%") + " §7» §f%2$s");
  }

  @EventHandler
  public void quit(org.bukkit.event.player.PlayerQuitEvent e) {
    nametagOverrides.remove(e.getPlayer().getUniqueId());
    choices.remove(e.getPlayer().getUniqueId());
    appearances.remove(e.getPlayer().getUniqueId());
    viewerBoards.remove(e.getPlayer().getUniqueId());
    for (Scoreboard board : new ArrayList<>(knownBoards))
      PlayerTeams.remove(board, e.getPlayer().getName());
    chatNames.remove(e.getPlayer().getUniqueId());
    plugin.services().get(PlayerSuffixService.class).clear(e.getPlayer().getUniqueId());
  }

  @Override
  public void close() {
    nametagOverrides.clear();
    for (Scoreboard board : new ArrayList<>(knownBoards))
      for (org.bukkit.scoreboard.Team team : new HashSet<>(board.getTeams()))
        if (PlayerTeams.owned(team)) team.unregister();
    choices.clear();
    appearances.clear();
    viewerBoards.clear();
    knownBoards.clear();
    chatNames.clear();
  }
}
