package br.com.wildmc.core.service.party;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

public final class PartyBridge implements CommandExecutor {
  private final JavaPlugin plugin;

  public PartyBridge(JavaPlugin plugin) {
    this.plugin = plugin;
  }

  public void start() {
    plugin.getServer().getMessenger().registerOutgoingPluginChannel(plugin, "wild:party");
    plugin.getCommand("party").setExecutor(this);
    plugin.getCommand("pc").setExecutor(this);
  }

  @Override
  public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
    if (!(sender instanceof Player)) {
      sender.sendMessage("Use dentro do jogo.");
      return true;
    }
    try {
      ByteArrayOutputStream bytes = new ByteArrayOutputStream();
      DataOutputStream output = new DataOutputStream(bytes);
      output.writeUTF(command.getName());
      output.writeUTF(String.join(" ", args));
      ((Player) sender).sendPluginMessage(plugin, "wild:party", bytes.toByteArray());
    } catch (IOException exception) {
      sender.sendMessage("§cNão foi possível acessar a party.");
    }
    return true;
  }
}
