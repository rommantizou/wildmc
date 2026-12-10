package br.com.wildmc.duels.gladiator;

import br.com.wildmc.duels.room.EditorWorlds;
import java.io.*;
import java.nio.file.Files;
import org.junit.Test;
import org.junit.Rule;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public class EditorWorldsTest {
  @Rule public TemporaryFolder temp=new TemporaryFolder();
  @Test public void loadsOnlyAnExistingMapFolder() throws Exception {
    File jungle=temp.newFolder("Jungle");
    Files.createFile(new File(jungle,"level.dat").toPath());
    assertEquals(jungle.getCanonicalFile(),EditorWorlds.folder(temp.getRoot(),"Jungle"));
    try { EditorWorlds.folder(temp.getRoot(),"Missing");fail(); }
    catch(IllegalArgumentException expected) { assertFalse(new File(temp.getRoot(),"Missing").exists()); }
  }
  @Test public void rejectsTraversalAndTemporaryWorlds() throws Exception {
    for(String name:new String[]{"../Jungle","wild-simulator-123","wild-duels-staging","a/b"}) {
      try {EditorWorlds.folder(temp.getRoot(),name);fail(name);}
      catch(IllegalArgumentException expected) {}
    }
  }
}
