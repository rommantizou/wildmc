package br.com.wildmc.proxy;

import br.com.wildmc.proxy.auth.LoginGateway;
import br.com.wildmc.proxy.network.DataHandoff;
import br.com.wildmc.proxy.network.LobbyRouting;
import br.com.wildmc.proxy.network.ServerTransfers;
import br.com.wildmc.proxy.party.PartyService;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import net.md_5.bungee.api.ChatColor;
import net.md_5.bungee.api.ServerPing;
import net.md_5.bungee.api.chat.TextComponent;
import net.md_5.bungee.api.event.ProxyPingEvent;
import net.md_5.bungee.api.plugin.Listener;
import net.md_5.bungee.api.plugin.Plugin;
import net.md_5.bungee.config.Configuration;
import net.md_5.bungee.config.ConfigurationProvider;
import net.md_5.bungee.config.YamlConfiguration;
import net.md_5.bungee.event.EventHandler;
import net.md_5.bungee.event.EventPriority;

public final class WildProxyCore extends Plugin implements Listener {
  private boolean enabled;
  private String motd;
  private DataHandoff handoff;

  public boolean transferring(net.md_5.bungee.api.connection.ProxiedPlayer player) {
    return handoff != null && handoff.pending(player);
  }

  @Override
  public void onEnable() {
    try {
      if (!getDataFolder().isDirectory() && !getDataFolder().mkdirs())
        throw new IOException("Nao foi possivel criar a pasta do plugin");
      File file = new File(getDataFolder(), "config.yml");
      if (!file.exists()) {
        try (InputStream input = getResourceAsStream("config.yml")) {
          Files.copy(input, file.toPath());
        }
      }
      Configuration config;
      try (Reader reader =
          new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8)) {
        config = ConfigurationProvider.getProvider(YamlConfiguration.class).load(reader);
      }
      enabled = config.getBoolean("motd.enabled", true);
      List<String> lines = config.getStringList("motd.lines");
      if (lines.size() != 2)
        throw new IOException("Configure exatamente duas linhas em motd.lines");
      motd = ChatColor.translateAlternateColorCodes('&', String.join("\n", lines));
      getProxy().getPluginManager().registerListener(this, this);
      getProxy().registerChannel("wild:lobby");
      new PartyService(this).start();
      LobbyRouting routing = new LobbyRouting(this);
      routing.start();
      new LoginGateway(this, routing).start();
      new ServerTransfers(this);
      handoff = new DataHandoff(this);
      handoff.start();
      getLogger().info("Wild Proxy Core iniciado.");
    } catch (Exception exception) {
      getLogger()
          .log(java.util.logging.Level.SEVERE, "Falha ao iniciar Wild Proxy Core", exception);
      getProxy().stop();
    }
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  public void ping(ProxyPingEvent event) {
    if (!enabled) return;
    ServerPing response = event.getResponse();
    if (response == null) return;
    response.setDescriptionComponent(new TextComponent(TextComponent.fromLegacyText(motd)));
  }

  @Override
  public void onDisable() {
    getProxy().unregisterChannel("wild:lobby");
    getProxy().unregisterChannel("wild:party");
    getProxy().unregisterChannel("wild:auth");
    getProxy().unregisterChannel("wild:connect");
    getProxy().unregisterChannel("wild:data");
    getProxy().getScheduler().cancel(this);
    getProxy().getPluginManager().unregisterListeners(this);
  }

  private final java.util.Set<java.util.UUID> pending =
      java.util.concurrent.ConcurrentHashMap.newKeySet();

  @EventHandler
  public void lobbyConnect(net.md_5.bungee.api.event.PluginMessageEvent event) {
    if (!event.getTag().equals("wild:lobby")) return;
    event.setCancelled(true);
    if (!(event.getSender() instanceof net.md_5.bungee.api.connection.Server)
        || !(event.getReceiver() instanceof net.md_5.bungee.api.connection.ProxiedPlayer)) return;
    net.md_5.bungee.api.connection.ProxiedPlayer player =
        (net.md_5.bungee.api.connection.ProxiedPlayer) event.getReceiver();
    if (player.getServer() != event.getSender()) return;
    try {
      String name = new DataInputStream(new ByteArrayInputStream(event.getData())).readUTF();
      if (!name.matches("(?:lobby(?:-[2-5])?|hg(?:-[2-5])?)")) return;
      net.md_5.bungee.api.config.ServerInfo target = getProxy().getServerInfo(name);
      if (target == null) {
        offline(player);
        return;
      }
      if (!pending.add(player.getUniqueId())) return;
      target.ping(
          (response, error) -> {
            if (!player.isConnected()) {
              pending.remove(player.getUniqueId());
              return;
            }
            if (error != null || response == null) {
              pending.remove(player.getUniqueId());
              offline(player);
              return;
            }
            player.connect(
                target,
                (connected, failure) -> {
                  pending.remove(player.getUniqueId());
                  if (transferring(player)) return;
                  if (player.isConnected() && (failure != null || !Boolean.TRUE.equals(connected)))
                    offline(player);
                });
          });
    } catch (IOException exception) {
      getLogger().warning("Pedido de lobby invalido.");
    }
  }

  private void offline(net.md_5.bungee.api.connection.ProxiedPlayer player) {
    player.sendMessage(TextComponent.fromLegacyText("§cEsse lobby está desligado."));
  }

  private boolean hiddenCommand(String suggestion) {
    String command = suggestion.startsWith("/") ? suggestion.substring(1) : suggestion;
    return command.equalsIgnoreCase("bungee") || command.equalsIgnoreCase("bungeee");
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  public void tabRequest(net.md_5.bungee.api.event.TabCompleteEvent event) {
    event.getSuggestions().removeIf(this::hiddenCommand);
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  public void tabResponse(net.md_5.bungee.api.event.TabCompleteResponseEvent event) {
    event.getSuggestions().removeIf(this::hiddenCommand);
  }
}
