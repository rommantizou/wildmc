package br.com.wildmc.core.service.tag;

import static org.junit.Assert.*;
import br.com.wildmc.core.service.rank.RankCatalog;
import java.util.UUID;
import org.junit.Test;

public class PlayerSuffixServiceTest {
  @Test public void rankAndClanCoexistAndOnlyRankAppearsInChat() {
    PlayerSuffixService service = new PlayerSuffixService(); UUID id = UUID.randomUUID();
    service.set(id, "rank", " §4III❂"); service.set(id, "clan", " §7[ABCDE]");
    assertEquals(" §4III❂§7[ABCDE]", service.get(id));
    assertEquals(" §4III❂", service.chat(id));
    assertTrue(service.get(id).length() <= 16);
    service.set(id, "clan", ""); assertEquals(" §4III❂", service.get(id));
    service.set(id, "clan", " §7[AB]"); service.set(id, "rank", "");
    assertEquals(" §7[AB]", service.get(id)); assertEquals("", service.chat(id));
    service.clear(id); assertEquals("", service.get(id));
  }
  @Test public void allProgressionBadgesFitWithFiveCharacterClanTag() {
    PlayerSuffixService service = new PlayerSuffixService(); UUID id = UUID.randomUUID();
    service.set(id, "clan", " §7[ABCDE]");
    for (long xp = 0; xp <= 100000; xp++) {
      service.set(id, "rank", RankCatalog.at(xp).badge);
      assertTrue(service.get(id).length() <= 16);
    }
  }
}
