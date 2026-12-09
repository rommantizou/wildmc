package br.com.wildmc.proxy.party;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

import java.lang.reflect.Field;
import java.util.*;
import net.md_5.bungee.api.ProxyServer;
import net.md_5.bungee.api.connection.ProxiedPlayer;
import net.md_5.bungee.api.plugin.Plugin;
import org.junit.Before;
import org.junit.Test;

public class PartyServiceTest {
  @Test
  public void eventListenerIsAccessibleToProxy() {
    assertTrue(java.lang.reflect.Modifier.isPublic(PartyService.class.getModifiers()));
  }

  private PartyService service;
  private ProxiedPlayer leader, guest, stranger;

  @Before
  public void setup() {
    Plugin plugin = mock(Plugin.class);
    ProxyServer proxy = mock(ProxyServer.class);
    when(plugin.getProxy()).thenReturn(proxy);
    leader = player(proxy, "Leader");
    guest = player(proxy, "Guest");
    stranger = player(proxy, "Stranger");
    service = new PartyService(plugin);
  }

  private ProxiedPlayer player(ProxyServer proxy, String name) {
    ProxiedPlayer player = mock(ProxiedPlayer.class);
    UUID id = UUID.randomUUID();
    when(player.getName()).thenReturn(name);
    when(player.getUniqueId()).thenReturn(id);
    when(player.isConnected()).thenReturn(true);
    when(proxy.getPlayer(name)).thenReturn(player);
    when(proxy.getPlayer(id)).thenReturn(player);
    return player;
  }

  @SuppressWarnings("unchecked")
  private Map<UUID, Object> members() throws Exception {
    Field field = PartyService.class.getDeclaredField("membership");
    field.setAccessible(true);
    return (Map<UUID, Object>) field.get(service);
  }

  private void run(ProxiedPlayer player, String... args) {
    service.handle(player, "party", args);
  }

  @Test
  public void privatePartyRequiresInviteAndAcceptsInvitedGuest() throws Exception {
    run(leader, "Guest");
    run(stranger, "entrar", "Leader");
    assertFalse(members().containsKey(stranger.getUniqueId()));
    run(guest, "aceitar", "Leader");
    assertSame(members().get(leader.getUniqueId()), members().get(guest.getUniqueId()));
  }

  @Test
  public void memberCannotDissolvePartyAndLeadershipTransfersOnLeave() throws Exception {
    run(leader, "Guest");
    run(guest, "aceitar", "Leader");
    run(guest, "acabar");
    assertEquals(2, members().size());
    run(leader, "sair");
    assertEquals(1, members().size());
    run(guest, "acabar");
    assertTrue(members().isEmpty());
  }

  @Test
  public void publicPartyAllowsJoinAndKickRemovesMembership() throws Exception {
    run(leader, "publica");
    run(guest, "entrar", "Leader");
    assertEquals(2, members().size());
    run(leader, "expulsar", "Guest");
    assertFalse(members().containsKey(guest.getUniqueId()));
  }

  @Test
  public void transferredPartyRejectsOldLeaderActions() throws Exception {
    run(leader, "Guest");
    run(guest, "aceitar", "Leader");
    run(leader, "promover", "Guest");
    run(leader, "acabar");
    assertEquals(2, members().size());
    run(guest, "acabar");
    assertTrue(members().isEmpty());
  }
}
