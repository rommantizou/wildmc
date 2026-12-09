package br.com.wildmc.shared.ui.flight;

import br.com.wildmc.core.WildCorePlugin;
import br.com.wildmc.core.service.tag.TagService;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.plugin.java.JavaPlugin;

public final class FlightCommand implements CommandExecutor, Listener {
  private final JavaPlugin plugin;
  private final String permission;
  private final Set<UUID> flying = new HashSet<>();

  public FlightCommand(JavaPlugin plugin, String permission) {
    this.plugin = plugin;
    this.permission = permission;
  }

  public void start() {
    plugin.getCommand("fly").setExecutor(this);
    Bukkit.getPluginManager().registerEvents(this, plugin);
  }

  @Override
  public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
    if (!(sender instanceof Player)) {
      sender.sendMessage("Use este comando dentro do jogo.");
      return true;
    }
    Player player = (Player) sender;
    if (args.length != 0) {
      player.sendMessage("§cUse /fly.");
      return true;
    }

    WildCorePlugin core = (WildCorePlugin) Bukkit.getPluginManager().getPlugin("wild-core");
    TagService tags = core == null ? null : core.services().get(TagService.class);
    boolean access =
        player.isOp()
            || player.hasPermission(permission)
            || (tags != null && tags.alwaysVisible(player));
    if (tags != null) {
      for (String rank : new String[] {"native", "wild", "savage", "vip", "champion"}) {
        if (tags.hasAccess(player, rank)) {
          access = true;
          break;
        }
      }
    }
    if (!access && !flying.contains(player.getUniqueId())) {
      player.sendMessage(
          "§cVocê não tem acesso a este recurso. Adquira VIP para voar nos lobbies.");
      return true;
    }

    boolean enabled = !flying.remove(player.getUniqueId());
    if (enabled) flying.add(player.getUniqueId());
    if (!enabled) player.setFlying(false);
    player.setAllowFlight(
        enabled
            || player.getGameMode() == GameMode.CREATIVE
            || player.getGameMode() == GameMode.SPECTATOR);
    if (enabled) player.setFlying(true);
    player.setFallDistance(0);
    player.sendMessage(enabled ? "§aModo de voo ativado." : "§cModo de voo desativado.");
    return true;
  }

  private void clear(Player player) {
    if (!flying.remove(player.getUniqueId())) return;
    if (player.getGameMode() != GameMode.CREATIVE && player.getGameMode() != GameMode.SPECTATOR) {
      player.setFlying(false);
      player.setAllowFlight(false);
    }
  }

  @EventHandler
  public void quit(PlayerQuitEvent event) {
    clear(event.getPlayer());
  }

  @EventHandler
  public void disable(PluginDisableEvent event) {
    if (event.getPlugin() == plugin) {
      for (Player player : Bukkit.getOnlinePlayers()) clear(player);
    }
  }
}
