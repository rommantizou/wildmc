package br.com.wildmc.core.listener;

import java.util.Locale;
import org.bukkit.command.Command;
import org.bukkit.command.CommandMap;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;

public final class CommandErrorListener implements Listener {
  private final CommandMap commands;

  public CommandErrorListener(CommandMap commands) {
    this.commands = commands;
  }

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  public void onCommand(PlayerCommandPreprocessEvent event) {
    String text = event.getMessage();
    if (!text.startsWith("/")) return;
    String label = text.substring(1).split("\\s+", 2)[0].toLowerCase(Locale.ROOT);
    Command command = commands.getCommand(label);
    if (command == null || !command.testPermissionSilent(event.getPlayer())) {
      event.setCancelled(true);
      event.getPlayer().sendMessage("§cEsse comando não existe.");
    }
  }
}
