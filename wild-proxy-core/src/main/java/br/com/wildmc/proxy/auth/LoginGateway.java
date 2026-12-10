package br.com.wildmc.proxy.auth;

import br.com.wildmc.proxy.WildProxyCore;
import br.com.wildmc.proxy.network.LobbyRouting;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import net.md_5.bungee.api.chat.TextComponent;
import net.md_5.bungee.api.connection.*;
import net.md_5.bungee.api.event.*;
import net.md_5.bungee.api.plugin.Listener;
import net.md_5.bungee.event.*;

public final class LoginGateway implements Listener {
  private final WildProxyCore plugin;
  private final LobbyRouting routing;
  private final Set<UUID> authenticated = ConcurrentHashMap.newKeySet();

  public LoginGateway(WildProxyCore plugin, LobbyRouting routing) {
    this.plugin = plugin;
    this.routing = routing;
  }

  public void start() {
    plugin.getProxy().registerChannel("wild:auth");
    plugin.getProxy().getPluginManager().registerListener(plugin, this);
  }

  boolean allowed(ProxiedPlayer player) {
    return player.getPendingConnection().isOnlineMode()
        || authenticated.contains(player.getUniqueId());
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  public void preLogin(PreLoginEvent event) {
    if (event.isCancelled()) return;
    String name = event.getConnection().getName();
    if (!name.matches("[A-Za-z0-9_]{3,16}")) {
      event.setCancelled(true);
      return;
    }
    event.registerIntent(plugin);
    plugin
        .getProxy()
        .getScheduler()
        .runAsync(
            plugin,
            () -> {
              HttpURLConnection connection = null;
              try {
                connection =
                    (HttpURLConnection)
                        new URL("https://api.mojang.com/users/profiles/minecraft/" + name)
                            .openConnection();
                connection.setConnectTimeout(5000);
                connection.setReadTimeout(5000);
                connection.setInstanceFollowRedirects(false);
                int status = connection.getResponseCode();
                if (status == 200) event.getConnection().setOnlineMode(true);
                else if (status == 204 || status == 404) event.getConnection().setOnlineMode(false);
                else throw new IOException("Serviço de contas indisponível");
              } catch (IOException ex) {
                event.setCancelled(true);
                event.setCancelReason(
                    TextComponent.fromLegacyText(
                        "§cNão foi possível verificar sua conta. Tente novamente."));
              } finally {
                if (connection != null) connection.disconnect();
                event.completeIntent(plugin);
              }
            });
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  public void connect(ServerConnectEvent event) {
    if (allowed(event.getPlayer())) return;
    net.md_5.bungee.api.config.ServerInfo login = plugin.getProxy().getServerInfo("login");
    if (login == null) {
      event.setCancelled(true);
      event
          .getPlayer()
          .disconnect(TextComponent.fromLegacyText("§cServidor de login indisponível."));
    } else event.setTarget(login);
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  public void chat(ChatEvent event) {
    if (!(event.getSender() instanceof ProxiedPlayer)) return;
    ProxiedPlayer player = (ProxiedPlayer) event.getSender();
    if (allowed(player)) return;
    String command = event.getMessage().split(" ")[0].toLowerCase(Locale.ROOT);
    if (!Arrays.asList("/login", "/logar", "/register", "/registrar").contains(command))
      event.setCancelled(true);
  }

  @EventHandler
  public void message(PluginMessageEvent event) {
    if (!event.getTag().equals("wild:auth")) return;
    event.setCancelled(true);
    if (!(event.getSender() instanceof Server) || !(event.getReceiver() instanceof ProxiedPlayer))
      return;
    Server server = (Server) event.getSender();
    ProxiedPlayer player = (ProxiedPlayer) event.getReceiver();
    if (!server.getInfo().getName().equals("login") || player.getServer() != server) return;
    try {
      DataInputStream data = new DataInputStream(new ByteArrayInputStream(event.getData()));
      if (!data.readUTF().equals(player.getUniqueId().toString())) return;
      authenticated.add(player.getUniqueId());
      if (data.available() > 0 && data.readBoolean()) return;
      net.md_5.bungee.api.config.ServerInfo target = routing.choose(null);
      if (target == null)
        player.sendMessage(
            TextComponent.fromLegacyText(
                "§cNenhum lobby está disponível. Tente /login novamente em instantes."));
      else player.connect(target);
    } catch (IOException ex) {
      plugin.getLogger().warning("Mensagem de autenticação inválida.");
    }
  }

  @EventHandler
  public void disconnect(PlayerDisconnectEvent event) {
    authenticated.remove(event.getPlayer().getUniqueId());
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  public void kick(ServerKickEvent event) {
    if (!allowed(event.getPlayer())) {
      event.setCancelled(false);
    }
  }
}
