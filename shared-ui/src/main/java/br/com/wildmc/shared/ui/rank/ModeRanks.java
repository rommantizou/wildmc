package br.com.wildmc.shared.ui.rank;

import br.com.wildmc.core.WildCorePlugin;
import br.com.wildmc.core.service.rank.*;
import br.com.wildmc.core.service.tag.PlayerSuffixService;
import java.util.*;
import org.bukkit.Bukkit;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

public class ModeRanks implements CommandExecutor, AutoCloseable {
  private final JavaPlugin plugin;
  private final WildCorePlugin core;
  private final XpService xp;
  private final RankRepository.Mode mode;
  private final BukkitTask task;
  private boolean refreshing, closed;
  public ModeRanks(JavaPlugin plugin, RankRepository.Mode mode) {
    this.plugin = plugin; this.mode = mode;
    core = (WildCorePlugin) Bukkit.getPluginManager().getPlugin("wild-core");
    xp = core.services().get(XpService.class);
    for (String name : Arrays.asList("rank", "ranklist", "ranking")) plugin.getCommand(name).setExecutor(this);
    task = Bukkit.getScheduler().runTaskTimer(plugin, this::refresh, 1L, 40L);
  }
  private void refresh() {
    if (refreshing || closed) return;
    List<UUID> players = new ArrayList<>();
    for (Player player : Bukkit.getOnlinePlayers()) players.add(player.getUniqueId());
    if (players.isEmpty()) return;
    refreshing = true;
    xp.submit(() -> xp.repository().values(mode, players)).whenComplete((values, error) -> {
      if (!plugin.isEnabled()) return;
      Bukkit.getScheduler().runTask(plugin, () -> {
        refreshing = false; if (closed) return;
        if (error != null) { plugin.getLogger().warning("Falha ao consultar ranks do " + mode); return; }
        PlayerSuffixService suffixes = core.services().get(PlayerSuffixService.class);
        for (UUID id : players) if (Bukkit.getPlayer(id) != null) {
          long amount = values.getOrDefault(id, 0L);
          suffixes.set(id, "rank", amount > 0 ? RankCatalog.at(amount).badge : "");
        }
      });
    });
  }
  @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
    if (args.length != 0) { sender.sendMessage("§cUse /" + label + "."); return true; }
    if (command.getName().equalsIgnoreCase("ranklist")) {
      sender.sendMessage("§aLista de ranks:"); for (String line : RankCatalog.lines()) sender.sendMessage(line); return true;
    }
    if (!(sender instanceof Player)) { sender.sendMessage("Use este comando dentro do jogo."); return true; }
    Player player = (Player) sender; UUID id = player.getUniqueId();
    xp.submit(() -> xp.repository().read(mode, id)).whenComplete((value, error) -> {
      if (!plugin.isEnabled()) return;
      Bukkit.getScheduler().runTask(plugin, () -> {
        if (closed || !player.isOnline()) return;
        if (error != null) { player.sendMessage("§cNão foi possível consultar seu rank. Tente novamente."); return; }
        if (value.xp == 0) { player.sendMessage("§cAinda não sabemos seu rank. Está quase lá... Continue jogando."); return; }
        player.sendMessage(""); player.sendMessage("§aSeu rank: " + RankCatalog.at(value.xp).name);
        player.sendMessage("§fXP: §e" + String.format(Locale.US, "%,d", value.xp));
        player.sendMessage("§fPosição no ranking: §e#" + value.position); player.sendMessage("");
      });
    });
    return true;
  }
  @Override public void close() {
    closed = true; task.cancel();
    if (core.isEnabled()) for (Player player : Bukkit.getOnlinePlayers())
      core.services().get(PlayerSuffixService.class).set(player.getUniqueId(), "rank", "");
  }
}
