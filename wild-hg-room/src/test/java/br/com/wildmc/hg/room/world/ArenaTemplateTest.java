package br.com.wildmc.hg.room.world;

import static org.junit.Assert.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class ArenaTemplateTest {
  @Rule public TemporaryFolder temporary = new TemporaryFolder();

  @Test
  public void preparedMapIsCopiedFreshWithoutPlayerDataAndOriginalIsNeverChanged() throws Exception {
    Path root = temporary.getRoot().toPath();
    Path storage = root.resolve("plugins/wild-hg-room");
    Path source = Files.createDirectories(storage.resolve("maps/arena"));
    Files.createDirectories(source.resolve("region"));
    Files.createDirectories(source.resolve("playerdata"));
    Files.write(source.resolve("level.dat"), "original".getBytes(StandardCharsets.UTF_8));
    Files.write(source.resolve("region/r.0.0.mca"), new byte[] {1, 2, 3});
    Files.write(source.resolve("playerdata/old-player.dat"), new byte[] {1});
    Files.write(source.resolve("uid.dat"), new byte[] {1});
    Files.write(source.resolve("session.lock"), new byte[] {1});
    try (ArenaTemplate template = new ArenaTemplate(root, storage, "hg-ready-arena")) {
      template.usePreparedSource(source);
      template.restore().get();
      Path active = root.resolve("hg-ready-arena");
      assertFalse(Files.exists(active.resolve("playerdata")));
      assertFalse(Files.exists(active.resolve("uid.dat")));
      assertFalse(Files.exists(active.resolve("session.lock")));
      Files.write(active.resolve("region/r.0.0.mca"), new byte[] {9});
      template.restore().get();
      assertArrayEquals(new byte[] {1, 2, 3}, Files.readAllBytes(active.resolve("region/r.0.0.mca")));
      assertArrayEquals(new byte[] {1, 2, 3}, Files.readAllBytes(source.resolve("region/r.0.0.mca")));
    }
  }

  @Test
  public void eachMapRestoresItsOwnOriginalAndKeepsPreviousPlayedWorld() throws Exception {
    Path root = temporary.getRoot().toPath();
    Path storage = root.resolve("plugins/wild-hg-room");
    for (int i = 1; i <= 2; i++) {
      String name = "arena-v2-" + i;
      Path world = Files.createDirectories(root.resolve(name));
      Files.write(world.resolve("level.dat"), ("original-" + i).getBytes(StandardCharsets.UTF_8));
      Files.write(world.resolve("session.lock"), new byte[] {1});
      try (ArenaTemplate template = new ArenaTemplate(root, storage, name)) {
        assertFalse(template.exists());
        template.capture().get();
        assertTrue(template.exists());
      }
      Files.write(world.resolve("level.dat"), "played".getBytes(StandardCharsets.UTF_8));
      Files.write(world.resolve("extra-chunk"), new byte[] {2});
      try (ArenaTemplate reopened = new ArenaTemplate(root, storage, name)) {
        reopened.restore().get();
        assertEquals("original-" + i,
            new String(Files.readAllBytes(world.resolve("level.dat")), StandardCharsets.UTF_8));
        assertFalse(Files.exists(world.resolve("extra-chunk")));
        assertFalse(Files.exists(world.resolve("session.lock")));
        assertTrue(Files.exists(storage.resolve("previous-arena-" + name).resolve("extra-chunk")));
      }
    }
    assertTrue(Files.exists(storage.resolve("arena-templates/arena-v2-1/.wild-world")));
    assertTrue(Files.exists(storage.resolve("arena-templates/arena-v2-2/.wild-world")));
  }

  @Test(expected = java.io.IOException.class)
  public void cannotUseMainWorldOrPluginStorageAsArena() throws Exception {
    Path root = temporary.getRoot().toPath();
    new ArenaTemplate(root, root.resolve("arena/plugins"), "arena");
  }
}
