package br.com.wildmc.duels.service;
import br.com.wildmc.duels.model.DuelsMode;
import java.io.*;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

public final class DuelsRoomGateway {
  private final JavaPlugin plugin;
  private final DuelsMode mode;
  public DuelsRoomGateway(JavaPlugin plugin,DuelsMode mode){this.plugin=plugin;this.mode=mode;}
  public void start() {
    plugin.getServer().getMessenger().registerOutgoingPluginChannel(plugin,"wild:connect");
    plugin.getCommand(mode.id).setExecutor((sender,command,label,args)->{
      if(sender instanceof Player)join((Player)sender);else sender.sendMessage("Use dentro do jogo.");
      return true;
    });
  }
  public void join(Player player) {
    String target=plugin.getConfig().getString(mode.id+".server",mode.id+"-room-1");
    try {
      ByteArrayOutputStream bytes=new ByteArrayOutputStream();new DataOutputStream(bytes).writeUTF(target);
      player.closeInventory();player.sendPluginMessage(plugin,"wild:connect",bytes.toByteArray());
    } catch(IOException error){player.sendMessage("§cNão foi possível entrar no "+mode.title+".");}
  }
}
