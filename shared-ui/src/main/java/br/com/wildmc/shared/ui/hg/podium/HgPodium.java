package br.com.wildmc.shared.ui.hg.podium;

import br.com.wildmc.core.WildCorePlugin;
import br.com.wildmc.core.service.skin.SkinTexture;
import br.com.wildmc.platform.entity.*;
import br.com.wildmc.shared.ui.hg.leaderboard.HgTopPlayer;
import com.mojang.authlib.properties.Property;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.v1_8_R3.entity.CraftPlayer;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

public final class HgPodium implements AutoCloseable {
  private static final String[] COLORS = {"§a", "§e", "§c"};
  private final JavaPlugin plugin;
  private final SharedEntities entities;
  private final PodiumSkins skins;
  private final Map<Integer, Entry> entries = new LinkedHashMap<>();
  private final ExecutorService worker =
      Executors.newSingleThreadExecutor(
          r -> {
            Thread thread = new Thread(r, "wild-hg-podium-skins");
            thread.setDaemon(true);
            return thread;
          });
  private List<HgTopPlayer> players = Collections.emptyList();
  private boolean busy;
  private volatile boolean closed;
  private long revision;

  public HgPodium(JavaPlugin plugin) {
    this.plugin = plugin;
    entities =
        ((WildCorePlugin) Bukkit.getPluginManager().getPlugin("wild-core"))
            .services()
            .get(SharedEntities.class);
    skins = new PodiumSkins(plugin);
  }

  public void add(NpcStore.Entry location) {
    Entry entry = new Entry(location);
    entries.put(location.id, entry);
    if (players.isEmpty()) render(entry);
    else update(players);
  }

  public void remove(int id) {
    Entry entry = entries.remove(id);
    if (entry != null && entry.npc != null) entry.npc.close();
  }

  public void update(List<HgTopPlayer> values) {
    players = new ArrayList<>(values);
    long request = ++revision;
    for (HgTopPlayer row : players) {
      SkinTexture texture = row.skin;
      Player player = Bukkit.getPlayer(row.id);
      if (player != null) {
        for (Property property :
            ((CraftPlayer) player).getProfile().getProperties().get("textures"))
          if (property.hasSignature()) {
            texture = new SkinTexture(property.getValue(), property.getSignature());
            break;
          }
      }
      if (texture != null) skins.remember(row.id, texture);
    }
    for (Entry entry : entries.values()) render(entry);
    if (busy || closed || players.isEmpty() || entries.isEmpty()) return;
    busy = true;
    List<HgTopPlayer> snapshot = new ArrayList<>(players);
    worker.execute(
        () -> {
          try {
            for (HgTopPlayer row : snapshot) {
              if (closed) return;
              skins.resolve(row);
            }
            if (!closed) skins.save();
          } finally {
            if (!closed && plugin.isEnabled())
              Bukkit.getScheduler()
                  .runTask(
                      plugin,
                      () -> {
                        busy = false;
                        if (!closed && revision == request)
                          for (Entry entry : entries.values()) render(entry);
                      });
          }
        });
  }

  private void render(Entry entry) {
    HgTopPlayer row = entry.place <= players.size() ? players.get(entry.place - 1) : null;
    SkinTexture skin = row == null ? skins.empty() : skins.get(row.id);
    UUID player = row == null ? null : row.id;
    String name = row == null ? "§c..." : row.name;
    String title = COLORS[entry.place - 1] + entry.place + "º " + name;
    String xp = "§7EXP: §f" + String.format(Locale.US, "%,d", row == null ? 0 : row.xp);
    if (entry.npc != null && Objects.equals(player, entry.player) && skin.equals(entry.skin)) {
      entry.npc.text(0, title);
      entry.npc.text(1, xp);
      return;
    }
    if (entry.npc != null) entry.npc.close();
    entry.player = player;
    entry.skin = skin;
    UUID profile =
        UUID.nameUUIDFromBytes(
            ("hg-podium:" + entry.location.id + ":" + player + ":" + skin.value)
                .getBytes(StandardCharsets.UTF_8));
    entry.npc =
        entities.npc(
            plugin,
            profile,
            "hgtop" + entry.location.id,
            "hgPodium",
            entry.location.location(),
            skin.value,
            skin.signature,
            null,
            Arrays.asList(new TextLine(1.15, title, false), new TextLine(.9, xp, false)),
            null);
  }

  private static final class Entry {
    final NpcStore.Entry location;
    final int place;
    UUID player;
    SkinTexture skin;
    PlayerNpc npc;

    Entry(NpcStore.Entry location) {
      this.location = location;
      place = Integer.parseInt(location.mode.substring(3));
    }
  }

  @Override
  public void close() {
    closed = true;
    worker.shutdownNow();
    for (Entry entry : entries.values()) if (entry.npc != null) entry.npc.close();
    entries.clear();
  }
}
