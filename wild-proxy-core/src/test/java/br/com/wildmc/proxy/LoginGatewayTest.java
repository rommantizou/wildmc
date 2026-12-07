package br.com.wildmc.proxy;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

import net.md_5.bungee.api.connection.*;
import net.md_5.bungee.api.event.*;
import org.junit.Test;

public class LoginGatewayTest {
  @Test
  public void offlineConnectionDoesNotBypassLogin() {
    LoginGateway gateway = new LoginGateway(null, null);
    ProxiedPlayer player = mock(ProxiedPlayer.class);
    PendingConnection connection = mock(PendingConnection.class);
    when(player.getPendingConnection()).thenReturn(connection);
    when(player.getUniqueId()).thenReturn(java.util.UUID.randomUUID());
    assertFalse(gateway.allowed(player));
    when(connection.isOnlineMode()).thenReturn(true);
    assertTrue(gateway.allowed(player));
  }

  @Test
  public void unauthenticatedPlayerCannotUseProxyCommands() {
    LoginGateway gateway = new LoginGateway(null, null);
    ProxiedPlayer player = mock(ProxiedPlayer.class);
    when(player.getPendingConnection()).thenReturn(mock(PendingConnection.class));
    when(player.getUniqueId()).thenReturn(java.util.UUID.randomUUID());
    ChatEvent command = new ChatEvent(player, null, "/server lobby");
    gateway.chat(command);
    assertTrue(command.isCancelled());
    ChatEvent login = new ChatEvent(player, null, "/login senha123");
    gateway.chat(login);
    assertFalse(login.isCancelled());
  }

  @Test
  public void clientCannotForgeAuthenticationMessage() {
    LoginGateway gateway = new LoginGateway(null, null);
    ProxiedPlayer player = mock(ProxiedPlayer.class);
    when(player.getPendingConnection()).thenReturn(mock(PendingConnection.class));
    when(player.getUniqueId()).thenReturn(java.util.UUID.randomUUID());
    PluginMessageEvent event = new PluginMessageEvent(player, null, "wild:auth", new byte[0]);
    gateway.message(event);
    assertTrue(event.isCancelled());
    assertFalse(gateway.allowed(player));
  }
}
