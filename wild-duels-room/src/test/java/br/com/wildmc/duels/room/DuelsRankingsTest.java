package br.com.wildmc.duels.room;
import java.util.*;
import org.bukkit.configuration.file.YamlConfiguration;
import br.com.wildmc.duels.model.DuelsMode;
import org.junit.Test;
import static org.junit.Assert.*;
public class DuelsRankingsTest {
  @Test public void modesMetricsAndTeamSizesNeverShareScores() {
    YamlConfiguration a=new YamlConfiguration(),b=new YamlConfiguration();
    a.set("stats.duels.simulator.elo",200);a.set("stats.duels.simulator.winstreak",3);
    a.set("stats.duels.gladiator.elo",9999);
    b.set("stats.duels.simulator.elo",100);b.set("stats.duels.simulator.winstreak",7);
    b.set("stats.duels.simulator.duplas.elo",500);
    Map<String,YamlConfiguration> rows=new HashMap<>();rows.put("A",a);rows.put("B",b);
    Map<String,List<String>> top=DuelsRankings.rank("simulator",rows);
    assertTrue(top.get("1v1.rating").get(0).contains("A"));
    assertTrue(top.get("1v1.winstreak").get(0).contains("B"));
    assertEquals(1,top.get("2v2.rating").size());
    assertTrue(top.get("2v2.rating").get(0).contains("500"));
    assertTrue(top.get("2v2.winstreak").isEmpty());
  }
  @Test public void titlesFollowModeTeamSizeAndOnlyTwoMetrics() {
    assertEquals("HG SIMULATOR 1V1 RATING",WaitingLeaderboards.title(DuelsMode.SIMULATOR,"1v1","rating"));
    assertEquals("GLADIATOR 2V2 WINSTREAK",WaitingLeaderboards.title(DuelsMode.GLADIATOR,"2v2","winstreak"));
  }
}
