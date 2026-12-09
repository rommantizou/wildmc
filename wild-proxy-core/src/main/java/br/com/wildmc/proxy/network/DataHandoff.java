package br.com.wildmc.proxy.network;

import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import net.md_5.bungee.api.chat.TextComponent;
import net.md_5.bungee.api.config.ServerInfo;
import net.md_5.bungee.api.connection.*;
import net.md_5.bungee.api.event.*;
import net.md_5.bungee.api.plugin.Listener;
import net.md_5.bungee.api.plugin.Plugin;
import net.md_5.bungee.event.*;

public final class DataHandoff implements Listener {
  private final Plugin plugin;
  private final Map<UUID, Transfer> pending = new ConcurrentHashMap<>();
  private final Map<UUID, Transfer> permitted = new ConcurrentHashMap<>();

  private static final class Transfer {
    final String token = UUID.randomUUID().toString();
    final Server source;
    final ServerInfo target;

    Transfer(Server source, ServerInfo target) {
      this.source = source;
      this.target = target;
    }
  }

  public DataHandoff(Plugin plugin) {
    this.plugin = plugin;
  }

  public void start() {
    plugin.getProxy().registerChannel("wild:data");
    plugin.getProxy().getPluginManager().registerListener(plugin, this);
  }

  public boolean pending(ProxiedPlayer player) {
    return pending.containsKey(player.getUniqueId());
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  public void connect(ServerConnectEvent event) {
    if (event.isCancelled()) return;
    ProxiedPlayer player = event.getPlayer();
    Server source = player.getServer();
    if (source == null || source.getInfo().equals(event.getTarget())) return;
    Transfer permit = permitted.remove(player.getUniqueId());
    if (permit != null && permit.source == source && permit.target.equals(event.getTarget()))
      return;
    event.setCancelled(true);
    Transfer transfer = new Transfer(source, event.getTarget());
    if (pending.putIfAbsent(player.getUniqueId(), transfer) != null) return;
    send(source, "flush", transfer.token);
    plugin
        .getProxy()
        .getScheduler()
        .schedule(
            plugin,
            () -> {
              if (pending.remove(player.getUniqueId(), transfer)) fail(player, transfer);
            },
            10,
            TimeUnit.SECONDS);
  }

  @EventHandler
  public void message(PluginMessageEvent event) {
    if (!event.getTag().equals("wild:data")) return;
    event.setCancelled(true);
    if (!(event.getSender() instanceof Server) || !(event.getReceiver() instanceof ProxiedPlayer))
      return;
    ProxiedPlayer player = (ProxiedPlayer) event.getReceiver();
    Transfer transfer = pending.get(player.getUniqueId());
    if (transfer == null
        || transfer.source != event.getSender()
        || player.getServer() != transfer.source) return;
    try {
      DataInputStream input = new DataInputStream(new ByteArrayInputStream(event.getData()));
      if (!input.readUTF().equals("ready") || !input.readUTF().equals(transfer.token)) return;
      boolean saved = input.readBoolean();
      if (!pending.remove(player.getUniqueId(), transfer)) return;
      if (!saved) {
        fail(player, transfer);
        return;
      }
      permitted.put(player.getUniqueId(), transfer);
      player.connect(
          transfer.target,
          (connected, failure) -> {
            permitted.remove(player.getUniqueId(), transfer);
            if (failure != null || !Boolean.TRUE.equals(connected)) fail(player, transfer);
          });
    } catch (IOException exception) {
      plugin.getLogger().warning("Confirmação de transferência de dados inválida.");
    }
  }

  private void fail(ProxiedPlayer player, Transfer transfer) {
    if (!player.isConnected()) return;
    if (player.getServer() == transfer.source) send(transfer.source, "release", transfer.token);
    player.sendMessage(
        TextComponent.fromLegacyText(
            "§cNão foi possível concluir a transferência. Tente novamente."));
  }

  private void send(Server source, String action, String token) {
    try {
      ByteArrayOutputStream buffer = new ByteArrayOutputStream();
      DataOutputStream output = new DataOutputStream(buffer);
      output.writeUTF(action);
      output.writeUTF(token);
      source.sendData("wild:data", buffer.toByteArray());
    } catch (IOException exception) {
      plugin.getLogger().warning("Falha ao solicitar gravação antes da transferência.");
    }
  }

  @EventHandler
  public void disconnect(PlayerDisconnectEvent event) {
    UUID id = event.getPlayer().getUniqueId();
    pending.remove(id);
    permitted.remove(id);
  }
}
