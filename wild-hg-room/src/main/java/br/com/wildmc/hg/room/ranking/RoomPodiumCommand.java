package br.com.wildmc.hg.room.ranking;

import br.com.wildmc.platform.entity.NpcStore;
import br.com.wildmc.shared.ui.hg.podium.HgPodium;
import java.util.*;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

public final class RoomPodiumCommand implements CommandExecutor, TabCompleter {
  private static final Set<String> MODES =
      new LinkedHashSet<>(Arrays.asList("top1", "top2", "top3"));
  private final NpcStore store;
  private final HgPodium podium;
  private final Map<Integer, String> entries = new LinkedHashMap<>();

  public RoomPodiumCommand(JavaPlugin plugin, HgPodium podium) {
    this.podium = podium;
    store = new NpcStore(plugin);
    for (NpcStore.Entry entry : store.load(MODES)) {
      podium.add(entry);
      entries.put(entry.id, entry.mode);
    }
    plugin.getCommand("whnpc").setExecutor(this);
    plugin.getCommand("whnpc").setTabCompleter(this);
  }

  @Override
  public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
    if (!sender.hasPermission("wild.hg.npc")) {
      sender.sendMessage("§cEsse comando não existe.");
      return true;
    }
    if (args.length == 1 && args[0].equalsIgnoreCase("list")) {
      if (entries.isEmpty()) sender.sendMessage("§eNenhum NPC posicionado.");
      entries.forEach((id, mode) -> sender.sendMessage("§e#" + id + " §a" + mode));
      return true;
    }
    if (args.length == 2
        && args[0].equalsIgnoreCase("set")
        && sender instanceof Player
        && MODES.contains(args[1].toLowerCase(Locale.ROOT))) {
      String mode = args[1].toLowerCase(Locale.ROOT);
      if (entries.containsValue(mode)) {
        sender.sendMessage("§cEssa posição do pódio já existe. Consulte /whnpc list.");
        return true;
      }
      NpcStore.Entry entry = store.create(mode, ((Player) sender).getLocation());
      podium.add(entry);
      entries.put(entry.id, mode);
      sender.sendMessage("§aNPC criado: #" + entry.id + " (" + mode + ")");
      return true;
    }
    if (args.length == 2 && args[0].equalsIgnoreCase("remove")) {
      try {
        int id = Integer.parseInt(args[1]);
        if (!entries.containsKey(id)) {
          sender.sendMessage("§cID inexistente.");
          return true;
        }
        store.remove(id);
        podium.remove(id);
        entries.remove(id);
        sender.sendMessage("§aNPC #" + id + " removido.");
      } catch (NumberFormatException error) {
        sender.sendMessage("§cInforme um ID numérico.");
      }
      return true;
    }
    sender.sendMessage("§e/whnpc set <top1|top2|top3> | /whnpc remove <id> | /whnpc list");
    return true;
  }

  @Override
  public List<String> onTabComplete(
      CommandSender sender, Command command, String label, String[] args) {
    if (!sender.hasPermission("wild.hg.npc") || args.length == 0) return Collections.emptyList();
    List<String> values = new ArrayList<>();
    if (args.length == 1) values.addAll(Arrays.asList("set", "remove", "list"));
    else if (args.length == 2 && args[0].equalsIgnoreCase("set")) values.addAll(MODES);
    else if (args.length == 2 && args[0].equalsIgnoreCase("remove"))
      entries.keySet().forEach(id -> values.add(id.toString()));
    values.removeIf(v -> !v.startsWith(args[args.length - 1].toLowerCase(Locale.ROOT)));
    return values;
  }
}
