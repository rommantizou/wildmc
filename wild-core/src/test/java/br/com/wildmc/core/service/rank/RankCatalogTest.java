package br.com.wildmc.core.service.rank;

import static org.junit.Assert.*;
import org.junit.Test;

public class RankCatalogTest {
  @Test public void exactAcademyThresholdsAndSymbolsArePreserved() {
    assertEquals("§7Bronze I☆", RankCatalog.at(0).name);
    assertEquals("§7Bronze I☆", RankCatalog.at(29).name);
    assertEquals("§7Bronze II☆", RankCatalog.at(30).name);
    assertEquals("§8Silver I✶", RankCatalog.at(120).name);
    assertEquals("§6Gold I✷", RankCatalog.at(400).name);
    assertEquals("§3Platinum I❖", RankCatalog.at(1000).name);
    assertEquals("§aEmerald I✦", RankCatalog.at(2450).name);
    assertEquals("§bDiamond I✹", RankCatalog.at(6100).name);
    assertEquals("§cMaster I❀", RankCatalog.at(13000).name);
    assertEquals("§4Champion I❂", RankCatalog.at(30000).name);
    assertEquals("§4Champion II❂", RankCatalog.at(50000).name);
    assertEquals("§4Champion III❂", RankCatalog.at(100000).name);
    assertEquals("§4Champion III❂", RankCatalog.at(Long.MAX_VALUE).name);
    assertEquals(8, RankCatalog.lines().size());
  }
}
