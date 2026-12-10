package br.com.wildmc.duels.npc;

import br.com.wildmc.core.WildCorePlugin;
import br.com.wildmc.duels.WildDuels;
import br.com.wildmc.duels.menu.DuelsPlayMenus;
import br.com.wildmc.duels.model.DuelsMode;
import br.com.wildmc.platform.entity.NpcStore;
import br.com.wildmc.platform.entity.PlayerNpc;
import br.com.wildmc.platform.entity.SharedEntities;
import br.com.wildmc.platform.entity.TextLine;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.bukkit.Bukkit;
import org.bukkit.command.*;
import org.bukkit.entity.Player;

public final class DuelsNpcs implements CommandExecutor, TabCompleter, AutoCloseable {
  private final WildDuels plugin;
  private final NpcStore store;
  private final SharedEntities entities;
  private final DuelsPlayMenus sopa;
  private final Map<Integer, PlayerNpc> npcs = new LinkedHashMap<>();
  private org.bukkit.scheduler.BukkitTask countsTask;
  private final Map<Integer, String> modes = new LinkedHashMap<>();

  public DuelsNpcs(WildDuels plugin, DuelsPlayMenus sopa) {
    this.plugin = plugin;
    this.sopa = sopa;
    store = new NpcStore(plugin);
    entities =
        ((WildCorePlugin) Bukkit.getPluginManager().getPlugin("wild-core"))
            .services()
            .get(SharedEntities.class);
  }

  public void start() {
    plugin.getCommand("wdnpc").setExecutor(this);
    plugin.getCommand("wdnpc").setTabCompleter(this);
    Set<String> names = new LinkedHashSet<>();
    for (DuelsMode mode : DuelsMode.values()) names.add(mode.id);
    for (NpcStore.Entry entry : store.load(names)) add(entry);
    countsTask=Bukkit.getScheduler().runTaskTimer(plugin,()->npcs.forEach((id,npc)->
        npc.text(1,"§e"+plugin.population().players(modes.get(id))+" jogando")),20,20);
  }

  private void add(NpcStore.Entry entry) {
    DuelsMode mode = DuelsMode.find(entry.mode);
    PlayerNpc npc =
        entities.npc(
            plugin,
            UUID.nameUUIDFromBytes(("wild-duels-npc:" + entry.id).getBytes(StandardCharsets.UTF_8)),
            "dnpc" + entry.id,
            "duelsNpcs",
            entry.location(),
            plugin.getConfig().getString("npc-textures." + mode.id + ".value"),
            plugin.getConfig().getString("npc-textures." + mode.id + ".signature"),
            null,
            Arrays.asList(
                new TextLine(1.15, "§2§l" + mode.title.toUpperCase(Locale.ROOT), false),
                new TextLine(.9, "§e"+plugin.population().players(mode.id)+" jogando", false)),
            player -> {
              sopa.open(player, mode);
            });
    npcs.put(entry.id, npc);
    modes.put(entry.id, mode.id);
  }

  @Override
  public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
    if (!sender.hasPermission("wild.duels.npc")) {
      sender.sendMessage("§cEsse comando não existe.");
      return true;
    }
    if (args.length == 1 && args[0].equalsIgnoreCase("list")) {
      if (modes.isEmpty()) sender.sendMessage("§eNenhum NPC posicionado.");
      modes.forEach((id, mode) -> sender.sendMessage("§e#" + id + " §a" + mode));
      return true;
    }
    if (args.length >= 2 && args[0].equalsIgnoreCase("set") && sender instanceof Player) {
      DuelsMode mode = DuelsMode.find(String.join(" ", Arrays.copyOfRange(args, 1, args.length)));
      if (mode != null) {
        NpcStore.Entry entry = store.create(mode.id, ((Player) sender).getLocation());
        add(entry);
        sender.sendMessage("§aNPC criado: #" + entry.id + " (" + mode.title + ")");
        return true;
      }
    }
    if (args.length == 2 && args[0].equalsIgnoreCase("remove")) {
      try {
        int id = Integer.parseInt(args[1]);
        if (!npcs.containsKey(id)) {
          sender.sendMessage("§cID inexistente.");
          return true;
        }
        store.remove(id);
        npcs.remove(id).close();
        modes.remove(id);
        sender.sendMessage("§aNPC #" + id + " removido.");
      } catch (NumberFormatException exception) {
        sender.sendMessage("§cInforme um ID numérico.");
      }
      return true;
    }
    sender.sendMessage(
        "§e/wdnpc set <sopa|sumo|gladiator|boxing|simulator|digger|fast-trap|uhc|scrim>");
    sender.sendMessage("§e/wdnpc list | /wdnpc remove <id>");
    return true;
  }

  @Override
  public List<String> onTabComplete(
      CommandSender sender, Command command, String alias, String[] args) {
    if (!sender.hasPermission("wild.duels.npc") || args.length == 0) return Collections.emptyList();
    List<String> values = new ArrayList<>();
    if (args.length == 1) values.addAll(Arrays.asList("set", "list", "remove"));
    else if (args.length == 2 && args[0].equalsIgnoreCase("set"))
      for (DuelsMode mode : DuelsMode.values()) values.add(mode.id);
    else if (args.length == 2 && args[0].equalsIgnoreCase("remove"))
      for (Integer id : npcs.keySet()) values.add(id.toString());
    values.removeIf(value -> !value.startsWith(args[args.length - 1].toLowerCase(Locale.ROOT)));
    return values;
  }

  @Override
  public void close() {
    if(countsTask!=null)countsTask.cancel();
    npcs.values().forEach(PlayerNpc::close);
    npcs.clear();
    modes.clear();
  }
}
