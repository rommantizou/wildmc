package br.com.wildmc.duels.room;

import java.io.*;
import org.bukkit.*;

/** Loads an existing template folder; missing worlds are never generated. */
public final class EditorWorlds {
  private EditorWorlds() {}
  public static File folder(File container,String name) throws IOException {
    if(!name.matches("[a-zA-Z0-9_-]{1,48}")||name.startsWith("wild-"))
      throw new IllegalArgumentException("Nome de mundo inválido.");
    File root=container.getCanonicalFile(),folder=new File(root,name).getCanonicalFile();
    if(!root.equals(folder.getParentFile())||!new File(folder,"level.dat").isFile())
      throw new IllegalArgumentException("Mapa não encontrado: "+name+". Coloque a pasta com level.dat junto do server.jar.");
    return folder;
  }
  public static World load(String name) throws IOException {
    folder(Bukkit.getWorldContainer(),name);
    World world=Bukkit.getWorld(name);
    if(world==null)world=Bukkit.createWorld(new WorldCreator(name)
        .generator(new VoidGenerator()).generateStructures(false));
    if(world==null)throw new IllegalArgumentException("Não foi possível carregar o mapa "+name+".");
    world.setKeepSpawnInMemory(false);
    return world;
  }
}
