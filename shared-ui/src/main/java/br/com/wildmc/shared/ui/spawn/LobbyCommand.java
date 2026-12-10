package br.com.wildmc.shared.ui.spawn;

import java.util.function.Consumer;
import java.util.function.Supplier;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

public final class LobbyCommand implements CommandExecutor {
  private final Consumer<Player> returnToLobby;

  public LobbyCommand(Consumer<Player> returnToLobby) {
    this.returnToLobby = returnToLobby;
  }

  public static void register(JavaPlugin plugin, Supplier<Location> spawn) {
    register(plugin, spawn, player -> {});
  }

  public static void register(
      JavaPlugin plugin, Supplier<Location> spawn, Consumer<Player> beforeTeleport) {
    plugin.getCommand("lobby").setExecutor(
        new LobbyCommand(player -> {
          Location location = spawn.get();
          if (location == null) {
            player.sendMessage("§cO lobby deste modo ainda não está disponível.");
            return;
          }
          beforeTeleport.accept(player);
          player.closeInventory();
          player.setFallDistance(0);
          player.teleport(location);
        }));
  }

  @Override
  public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
    if (!(sender instanceof Player)) {
      sender.sendMessage("Use dentro do jogo.");
      return true;
    }
    if (args.length != 0) {
      sender.sendMessage("§cUse /" + label + ".");
      return true;
    }
    returnToLobby.accept((Player) sender);
    return true;
  }
}
