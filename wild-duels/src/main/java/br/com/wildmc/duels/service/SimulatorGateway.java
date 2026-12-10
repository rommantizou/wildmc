package br.com.wildmc.duels.service;

import java.io.*;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/** The lobby only requests a proxy transfer; matches run on wild-duels-room. */
public final class SimulatorGateway {
  private final JavaPlugin plugin;

  public SimulatorGateway(JavaPlugin plugin) { this.plugin = plugin; }

  public void start() {
    plugin.getServer().getMessenger().registerOutgoingPluginChannel(plugin, "wild:connect");
    plugin.getCommand("simulator").setExecutor((sender, command, label, args) -> {
      if (sender instanceof Player) join((Player) sender);
      else sender.sendMessage("Use dentro do jogo.");
      return true;
    });
  }

  public void join(Player player) {
    String target = plugin.getConfig().getString("simulator.server", "simulator-room-1");
    try {
      ByteArrayOutputStream bytes = new ByteArrayOutputStream();
      new DataOutputStream(bytes).writeUTF(target);
      player.closeInventory();
      player.sendPluginMessage(plugin, "wild:connect", bytes.toByteArray());
    } catch (IOException error) {
      player.sendMessage("§cNão foi possível entrar no Simulator.");
    }
  }
}
