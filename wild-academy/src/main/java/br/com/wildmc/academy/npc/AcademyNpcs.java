package br.com.wildmc.academy.npc;

import br.com.wildmc.academy.WildAcademy;
import br.com.wildmc.academy.damage.DamageMenus;
import br.com.wildmc.academy.menu.EventMenus;
import br.com.wildmc.academy.menu.PlayMenus;
import br.com.wildmc.core.WildCorePlugin;
import br.com.wildmc.platform.config.ServerDirectory;
import br.com.wildmc.platform.entity.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.bukkit.Bukkit;
import org.bukkit.command.*;
import org.bukkit.entity.Player;

public final class AcademyNpcs implements CommandExecutor, TabCompleter {
  private final ServerDirectory servers;
  private final WildAcademy plugin;
  private final SharedEntities entities;
  private final NpcStore store;
  private final Map<Integer, Npc> npcs = new LinkedHashMap<>();
  private final Map<String, String> modes = new LinkedHashMap<>();
  private final Set<String> interactive =
      new HashSet<>(
          Arrays.asList(
              "eventos", "damage", "digger", "irregular", "arena-build", "arenas", "duels"));
  private EventMenus events;
  private DamageMenus damage;
  private PlayMenus play;

  public AcademyNpcs(WildAcademy plugin) {
    this.plugin = plugin;
    servers = new ServerDirectory(plugin::getConfig);
    entities =
        ((WildCorePlugin) Bukkit.getPluginManager().getPlugin("wild-core"))
            .services()
            .get(SharedEntities.class);
    store = new NpcStore(plugin);
    for (String name :
        new String[] {
          "Timers",
          "Lava",
          "Eventos",
          "Digger",
          "Irregular",
          "Arena build",
          "Arenas",
          "Duels",
          "Texture",
          "Damage"
        }) modes.put(name.toLowerCase(Locale.ROOT).replace(' ', '-'), name);
  }

  public void start() {
    events = new EventMenus(plugin);
    damage = new DamageMenus(plugin);
    play = new PlayMenus(plugin);
    plugin.getCommand("wanpc").setExecutor(this);
    plugin.getCommand("wanpc").setTabCompleter(this);
    for (NpcStore.Entry entry : store.load(modes.keySet())) npcs.put(entry.id, new Npc(entry));
    Bukkit.getScheduler()
        .runTaskTimer(
            plugin,
            () -> {
              for (Npc npc : npcs.values()) npc.updateCount();
            },
            20L,
            20L);
  }

  private final class Npc {
    final NpcStore.Entry entry;
    final PlayerNpc visual;
    int lastCount;

    Npc(NpcStore.Entry entry) {
      this.entry = entry;
      String mode = entry.mode;
      List<TextLine> lines = new ArrayList<>();
      lines.add(new TextLine(1.15, "§2§l" + modes.get(mode).toUpperCase(Locale.ROOT), false));
      lines.add(
          new TextLine(
              .9, mode.equals("damage") ? "§e§lClique para configurar!" : "§e0 jogando", false));
      if (mode.equals("damage"))
        lines.add(new TextLine(1.4, "§6§l>> §a§lATUALIZADO §6§l<<", false));
      visual =
          entities.npc(
              plugin,
              UUID.nameUUIDFromBytes(
                  ("wild-academy-npc:" + entry.id).getBytes(StandardCharsets.UTF_8)),
              "anpc" + entry.id,
              "academyNpcs",
              entry.location(),
              plugin.getConfig().getString("npc-textures." + mode + ".value", ""),
              plugin.getConfig().getString("npc-textures." + mode + ".signature", ""),
              null,
              lines,
              interactive.contains(mode)
                  ? player -> {
                    if (mode.equals("damage")) damage.open(player);
                    else if (mode.equals("eventos")) events.open(player);
                    else play.open(player, mode);
                  }
                  : null);
      updateCount();
    }

    void updateCount() {
      if (entry.mode.equals("damage")) return;
      int players = count(entry.mode);
      if (players != lastCount) {
        lastCount = players;
        visual.text(1, "§e" + players + " jogando");
      }
    }
  }

  private int count(String mode) {
    Set<String> modes=new LinkedHashSet<>();modes.add(mode);
    if(mode.equals("irregular"))modes.add("irregular-scrim");
    if(mode.equals("arena-build"))Collections.addAll(modes,"arena-build-flat","arena-build-cave");
    if(mode.equals("arenas"))Collections.addAll(modes,"arena-pvp","arena-anchor","arena-fps","arena-scrim");
    if(mode.equals("duels")) {
      for(String id:new String[]{"gladiator","digger","simulator","sopa","sumo","scrim","lava","boxing","irregular","irregular-scrim","uhc","fast-trap","bed-fight","the-bridge"})modes.add("duels-"+id);
      for(String id:new String[]{"gladiator","simulator","sopa"})modes.add("duels-"+id+"-duplas");
    }
    Set<org.bukkit.World> worlds=new HashSet<>();
    for(String value:modes) {
      String name=servers.worldName(value,value);
      org.bukkit.World world=name.isEmpty()?null:Bukkit.getWorld(name);
      if(world!=null)worlds.add(world);
    }
    return worlds.stream().mapToInt(world->world.getPlayers().size()).sum();
  }

  @Override
  public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
    if (!sender.hasPermission("wild.academy.npc")) {
      sender.sendMessage("§cEsse comando não existe.");
      return true;
    }
    if (args.length == 1 && args[0].equalsIgnoreCase("list")) {
      if (npcs.isEmpty()) sender.sendMessage("§eNenhum NPC posicionado.");
      for (Npc npc : npcs.values())
        sender.sendMessage("§e#" + npc.entry.id + " §a" + modes.get(npc.entry.mode));
      return true;
    }
    if (args.length == 2 && args[0].equalsIgnoreCase("remove")) {
      try {
        int id = Integer.parseInt(args[1]);
        Npc npc = npcs.get(id);
        if (npc == null) {
          sender.sendMessage("§cID inexistente.");
          return true;
        }
        store.remove(id);
        npcs.remove(id);
        npc.visual.close();
        sender.sendMessage("§aNPC #" + id + " removido.");
      } catch (NumberFormatException exception) {
        sender.sendMessage("§cInforme um ID numérico.");
      }
      return true;
    }
    if (args.length >= 2 && args[0].equalsIgnoreCase("set") && sender instanceof Player) {
      String mode =
          String.join("-", Arrays.copyOfRange(args, 1, args.length)).toLowerCase(Locale.ROOT);
      if (modes.containsKey(mode)) {
        NpcStore.Entry entry = store.create(mode, ((Player) sender).getLocation());
        npcs.put(entry.id, new Npc(entry));
        sender.sendMessage("§aNPC #" + entry.id + " criado: " + modes.get(mode));
        return true;
      }
    }
    sender.sendMessage(
        "§e/wanpc set <"
            + String.join("|", modes.keySet())
            + "> | /wanpc remove <id> | /wanpc list");
    return true;
  }

  @Override
  public List<String> onTabComplete(
      CommandSender sender, Command command, String alias, String[] args) {
    if (!sender.hasPermission("wild.academy.npc")) return Collections.emptyList();
    Collection<String> choices = Collections.emptyList();
    if (args.length == 1) choices = Arrays.asList("set", "remove", "list");
    else if (args.length == 2 && args[0].equalsIgnoreCase("set")) choices = modes.keySet();
    else if (args.length == 2 && args[0].equalsIgnoreCase("remove")) {
      List<String> ids = new ArrayList<>();
      for (Integer id : npcs.keySet()) ids.add(id.toString());
      choices = ids;
    }
    List<String> result = new ArrayList<>();
    if (args.length > 0)
      for (String choice : choices)
        if (choice.startsWith(args[args.length - 1].toLowerCase(Locale.ROOT))) result.add(choice);
    return result;
  }
}
