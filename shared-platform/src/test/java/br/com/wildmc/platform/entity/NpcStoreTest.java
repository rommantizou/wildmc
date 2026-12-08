package br.com.wildmc.platform.entity;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.Test;

public class NpcStoreTest {
  @Test
  public void creationKeepsExistingIdsAndCoordinatesWithoutChangingCallerLocation() {
    JavaPlugin plugin = mock(JavaPlugin.class);
    YamlConfiguration config = new YamlConfiguration();
    config.set("npc-next-id", 2);
    config.set("npcs.2.mode", "unloaded-world");
    when(plugin.getConfig()).thenReturn(config);
    World world = mock(World.class);
    when(world.getName()).thenReturn("world");
    Location at = new Location(world, -12.25, 65.5, 17.75, 90, 30);
    NpcStore.Entry npc = new NpcStore(plugin).create("duels", at);
    assertEquals(3, npc.id);
    assertEquals("duels", npc.mode);
    assertEquals(-12.25, config.getDouble("npcs.3.x"), .0001);
    assertEquals(65.5, config.getDouble("npcs.3.y"), .0001);
    assertEquals(4, config.getInt("npc-next-id"));
    at.setX(999);
    Location returned = npc.location();
    returned.setZ(999);
    assertEquals(-12.25, npc.location().getX(), .0001);
    assertEquals(17.75, npc.location().getZ(), .0001);
    verify(plugin).saveConfig();
  }

  @Test
  public void removingOneNpcDoesNotRemoveAnotherOrReuseTheCounter() {
    JavaPlugin plugin = mock(JavaPlugin.class);
    YamlConfiguration config = new YamlConfiguration();
    when(plugin.getConfig()).thenReturn(config);
    config.set("npcs.1.mode", "loja");
    config.set("npcs.2.mode", "duels");
    config.set("npc-next-id", 3);
    new NpcStore(plugin).remove(1);
    assertFalse(config.contains("npcs.1"));
    assertEquals("duels", config.getString("npcs.2.mode"));
    assertEquals(3, config.getInt("npc-next-id"));
    verify(plugin).saveConfig();
  }
}
