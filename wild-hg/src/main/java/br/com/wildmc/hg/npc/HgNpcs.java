package br.com.wildmc.hg.npc;

import br.com.wildmc.core.WildCorePlugin;
import br.com.wildmc.hg.WildHg;
import br.com.wildmc.platform.entity.*;
import br.com.wildmc.shared.ui.hg.podium.HgPodium;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.Player;

public final class HgNpcs implements CommandExecutor, TabCompleter {
  private static final List<String> MODES =
      Arrays.asList("scrim", "hg", "eventos", "top1", "top2", "top3");
  private final WildHg plugin;
  private final NpcStore store;
  private final SharedEntities entities;
  private final HgPodium podium;
  private final br.com.wildmc.hg.menu.HgRoomsMenu rooms;
  private final Map<Integer, PlayerNpc> npcs = new LinkedHashMap<>();
  private final Map<Integer, String> modes = new LinkedHashMap<>();

  public HgNpcs(WildHg plugin, HgPodium podium, br.com.wildmc.hg.menu.HgRoomsMenu rooms) {
    this.plugin = plugin;
    this.podium = podium;
    this.rooms = rooms;
    store = new NpcStore(plugin);
    entities =
        ((WildCorePlugin) Bukkit.getPluginManager().getPlugin("wild-core"))
            .services()
            .get(SharedEntities.class);
  }

  public void start() {
    plugin.getCommand("whnpc").setExecutor(this);
    plugin.getCommand("whnpc").setTabCompleter(this);
    for (NpcStore.Entry entry : store.load(new LinkedHashSet<>(MODES))) add(entry);
    Bukkit.getScheduler().runTaskTimer(plugin,()->npcs.forEach((id,npc)->{
      String mode=modes.get(id);npc.text(mode.equals("scrim")?2:1,"§e"+players(mode)+" jogando");
    }),20,20);
  }

  private void add(NpcStore.Entry entry) {
    String mode = entry.mode;
    if (mode.startsWith("top")) {
      podium.add(entry);
      modes.put(entry.id, mode);
      return;
    }
    List<TextLine> lines = new ArrayList<>();
    if (mode.equals("scrim"))
      lines.add(new TextLine(1.4, "§6§l15:20h 17:20h 19:20h 21:20h", false));
    lines.add(new TextLine(1.15, "§2§l" + mode.toUpperCase(Locale.ROOT), false));
    lines.add(new TextLine(.9, "§e"+players(mode)+" jogando", false));
    PlayerNpc npc =
        entities.npc(
            plugin,
            UUID.nameUUIDFromBytes(("wild-hg-npc:" + entry.id).getBytes(StandardCharsets.UTF_8)),
            "hnpc" + entry.id,
            "hgNpcs",
            entry.location(),
            plugin.getConfig().getString("npc-textures." + mode + ".value", ""),
            plugin.getConfig().getString("npc-textures." + mode + ".signature", ""),
            null,
            lines,
            player -> {
              if (mode.equals("hg")) rooms.open(player);
              else player.sendMessage("§eEm breve.");
            });
    npcs.put(entry.id, npc);
    modes.put(entry.id, mode);
  }

  private int players(String mode) {
    return mode.equals("hg")?rooms.players():new br.com.wildmc.platform.config.ServerDirectory(plugin::getConfig).players(mode,mode);
  }

  @Override
  public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
    if (!sender.hasPermission("wild.hg.npc")) {
      sender.sendMessage("§cEsse comando não existe.");
      return true;
    }
    if (args.length == 1 && args[0].equalsIgnoreCase("list")) {
      if (modes.isEmpty()) sender.sendMessage("§eNenhum NPC posicionado.");
      modes.forEach((id, mode) -> sender.sendMessage("§e#" + id + " §a" + mode));
      return true;
    }
    if (args.length == 2
        && args[0].equalsIgnoreCase("set")
        && sender instanceof Player
        && MODES.contains(args[1].toLowerCase(Locale.ROOT))) {

      String mode = args[1].toLowerCase(Locale.ROOT);
      if (mode.startsWith("top") && modes.containsValue(mode)) {
        sender.sendMessage("§cEssa posição do pódio já existe. Consulte /whnpc list.");
        return true;
      }
      NpcStore.Entry entry = store.create(mode, ((Player) sender).getLocation());
      add(entry);
      sender.sendMessage("§aNPC criado: #" + entry.id + " (" + entry.mode + ")");
      return true;
    }
    if (args.length == 2 && args[0].equalsIgnoreCase("remove")) {
      try {
        int id = Integer.parseInt(args[1]);
        PlayerNpc npc = npcs.get(id);
        if (!modes.containsKey(id)) {
          sender.sendMessage("§cID inexistente.");
          return true;
        }
        store.remove(id);
        npcs.remove(id);
        modes.remove(id);
        if (npc != null) npc.close();
        podium.remove(id);
        sender.sendMessage("§aNPC #" + id + " removido.");
      } catch (NumberFormatException exception) {
        sender.sendMessage("§cInforme um ID numérico.");
      }
      return true;
    }
    sender.sendMessage(
        "§e/whnpc set <scrim|hg|eventos|top1|top2|top3> | /whnpc remove <id> | /whnpc list");
    return true;
  }

  @Override
  public List<String> onTabComplete(
      CommandSender sender, Command command, String alias, String[] args) {
    if (!sender.hasPermission("wild.hg.npc") || args.length == 0) return Collections.emptyList();
    List<String> values = new ArrayList<>();
    if (args.length == 1) values.addAll(Arrays.asList("set", "remove", "list"));
    else if (args.length == 2 && args[0].equalsIgnoreCase("set")) values.addAll(MODES);
    else if (args.length == 2 && args[0].equalsIgnoreCase("remove"))
      for (Integer id : npcs.keySet()) values.add(id.toString());
    values.removeIf(value -> !value.startsWith(args[args.length - 1].toLowerCase(Locale.ROOT)));
    return values;
  }
}
