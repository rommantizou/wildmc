package br.com.wildmc.duels.gladiator;

import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;
import org.junit.Test;
import static org.junit.Assert.*;

public class SimulatorTest {
  @Test public void simulatorResultsDoNotChangeGladiator() {
    YamlConfiguration profile=new YamlConfiguration();
    profile.set("stats.duels.gladiator.winstreak",9);
    GladiatorResult.apply(profile,"simulator",true,10);
    assertEquals(1,profile.getLong("stats.duels.simulator.winstreak"));
    assertEquals(1,profile.getLong("stats.duels.simulator.wins"));
    GladiatorResult.apply(profile,"simulator",false,10);
    assertEquals(0,profile.getLong("stats.duels.simulator.winstreak"));
    assertEquals(1,profile.getLong("stats.duels.simulator.losses"));
    assertEquals(0,profile.getLong("stats.duels.simulator.elo"));
    assertEquals(9,profile.getLong("stats.duels.gladiator.winstreak"));
  }
  @Test public void simulatorUsesItsOwnDefaultKit() {
    ItemStack[] items=GladiatorKit.contents(null,6);
    assertEquals(Material.IRON_SWORD,items[0].getType());
    assertEquals(Material.WEB,items[34].getType());
    assertEquals(3,items[34].getAmount());
    assertEquals(Material.DIAMOND_SWORD,GladiatorKit.contents(null)[0].getType());
  }
}
