package br.com.wildmc.duels.room;
import br.com.wildmc.duels.model.DuelsMode;
import br.com.wildmc.duels.gladiator.GladiatorKit;
import br.com.wildmc.duels.gladiator.GladiatorResult;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.Test;
import static org.junit.Assert.*;
public class RoomModeTest {
  @Test public void acceptsConfigAndCommandNamesAndRejectsUnsupportedModes() {
    assertEquals(DuelsMode.FAST_TRAP,RoomMode.parse("fast-trap"));
    assertEquals(DuelsMode.FAST_TRAP,RoomMode.parse("FAST_TRAP"));
    assertEquals(DuelsMode.DIGGER,RoomMode.parse("Digger"));
    for(String invalid:new String[]{"sumo","missing"})try {RoomMode.parse(invalid);fail();}catch(IllegalArgumentException expected){}
  }
  @Test public void scoreAndLeaderboardUseTheirOwnTitles() {
    assertEquals("DIGGER",RoomMode.title(DuelsMode.DIGGER));
    assertEquals("FAST TRAP 1V1 RATING",WaitingLeaderboards.title(DuelsMode.FAST_TRAP,"1v1","rating"));
    assertEquals("DIGGER 2V2 WINSTREAK",WaitingLeaderboards.title(DuelsMode.DIGGER,"2v2","winstreak"));
  }
  @Test public void usesTheSameKitsAsEachModesLobbyEditor() {
    ItemStack[] digger=GladiatorKit.contents(null,RoomMode.template(DuelsMode.DIGGER));
    ItemStack[] trap=GladiatorKit.contents(null,RoomMode.template(DuelsMode.FAST_TRAP));
    assertEquals(Material.STONE_PICKAXE,digger[17].getType());
    assertEquals(Material.WOOD_PICKAXE,trap[25].getType());
    assertEquals(Material.DIAMOND_SWORD,digger[0].getType());
    assertEquals(Material.DIAMOND_SWORD,trap[0].getType());
  }
  @Test public void resultsRemainIsolatedBetweenAllFourModes() {
    YamlConfiguration profile=new YamlConfiguration();
    profile.set("stats.duels.gladiator.winstreak",9);
    profile.set("stats.duels.simulator.elo",50);
    GladiatorResult.apply(profile,"digger",true,10);
    GladiatorResult.apply(profile,"fast-trap",false,10);
    assertEquals(1,profile.getLong("stats.duels.digger.winstreak"));
    assertEquals(-10,profile.getLong("stats.duels.fast-trap.elo"));
    assertEquals(9,profile.getLong("stats.duels.gladiator.winstreak"));
    assertEquals(50,profile.getLong("stats.duels.simulator.elo"));
  }
}
