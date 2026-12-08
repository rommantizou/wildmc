package br.com.wildmc.platform.config;

import static org.junit.Assert.*;

import java.util.concurrent.atomic.AtomicReference;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.Test;

public class ServerDirectoryTest {
  @Test
  public void defaultsKeepAcademyLobbyAndOtherServerNames() {
    ServerDirectory directory = new ServerDirectory(YamlConfiguration::new);
    assertEquals("academy-lobby", directory.gameServer("academy"));
    assertEquals("academy-lobby", directory.npcServer("academy"));
    assertEquals("hg", directory.gameServer("hg"));
  }

  @Test
  public void menuAndNpcDestinationsRemainIndependent() {
    YamlConfiguration config = new YamlConfiguration();
    config.set("game-servers.academy", "academy-menu");
    config.set("npc-servers.academy", "academy-npc");
    ServerDirectory directory = new ServerDirectory(() -> config);
    assertEquals("academy-menu", directory.gameServer("academy"));
    assertEquals("academy-npc", directory.npcServer("academy"));
  }

  @Test
  public void invalidOrBlankDestinationsFallBackWithoutUsingNumericServerNames() {
    YamlConfiguration config = new YamlConfiguration();
    config.set("game-servers.hg", 123);
    config.set("npc-servers.academy", "  ");
    config.set("game-servers.walls", " walls-2 ");
    ServerDirectory directory = new ServerDirectory(() -> config);
    assertEquals("hg", directory.gameServer("hg"));
    assertEquals("academy-lobby", directory.npcServer("academy"));
    assertEquals("walls-2", directory.gameServer("walls"));
  }

  @Test
  public void explicitlyEmptyWorldDisablesCountingAndMissingWorldKeepsCallerDefault() {
    YamlConfiguration config = new YamlConfiguration();
    ServerDirectory directory = new ServerDirectory(() -> config);
    assertEquals("digger", directory.worldName("digger", "digger"));
    assertEquals("", directory.worldName("digger", ""));
    config.set("mode-worlds.digger", "");
    assertEquals("", directory.worldName("digger", "digger"));
    assertEquals(0, directory.players("digger", "digger"));
  }

  @Test
  public void reloadedConfigurationIsReadThroughSupplier() {
    AtomicReference<YamlConfiguration> config = new AtomicReference<>(new YamlConfiguration());
    ServerDirectory directory = new ServerDirectory(config::get);
    assertEquals("hg", directory.gameServer("hg"));
    YamlConfiguration replacement = new YamlConfiguration();
    replacement.set("game-servers.hg", "hg-2");
    config.set(replacement);
    assertEquals("hg-2", directory.gameServer("hg"));
  }
}
