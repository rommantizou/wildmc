package br.com.wildmc.platform.entity;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.server.v1_8_R3.*;
import org.bukkit.Location;
import org.bukkit.craftbukkit.v1_8_R3.CraftServer;
import org.bukkit.craftbukkit.v1_8_R3.CraftWorld;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scoreboard.*;
import org.bukkit.scoreboard.Scoreboard;

public final class PlayerNpc extends Visual {
  private final EntityPlayer body;
  private final Hologram text;
  private final String hiddenTeam;
  private final ItemStack hand;
  private final Map<UUID, Object> displays = new HashMap<>();
  private final Set<Scoreboard> boards = Collections.newSetFromMap(new WeakHashMap<>());

  PlayerNpc(
      SharedEntities platform,
      JavaPlugin owner,
      UUID profileId,
      String profileName,
      String hiddenTeam,
      Location at,
      String value,
      String signature,
      ItemStack hand,
      List<TextLine> lines,
      Consumer<Player> action) {
    super(platform, owner, at);
    this.hiddenTeam = hiddenTeam;
    this.hand = hand == null ? null : hand.clone();
    WorldServer world = ((CraftWorld) at.getWorld()).getHandle();
    GameProfile profile = new GameProfile(profileId, profileName);
    if (value != null && signature != null && !value.isEmpty() && !signature.isEmpty())
      profile.getProperties().put("textures", new Property("textures", value, signature));
    body =
        new EntityPlayer(
            ((CraftServer) org.bukkit.Bukkit.getServer()).getServer(),
            world,
            profile,
            new PlayerInteractManager(world));
    body.getDataWatcher().watch(10, (byte) 127);
    body.setLocation(at.getX(), at.getY(), at.getZ(), at.getYaw(), 0);
    text = platform.hologram(owner, at, lines, null);
    if (action != null)
      platform.interactions.register(
          body.getId(),
          player -> {
            if (!closed
                && owner.isEnabled()
                && viewers.contains(player.getUniqueId())
                && player.getWorld().equals(anchor.getWorld())
                && player.getLocation().distanceSquared(anchor) <= 36
                && platform.interactions.allow(owner, "npc", player, 500)) action.accept(player);
          });
  }

  public int entityId() {
    return body.getId();
  }

  public void text(int line, String value) {
    text.text(line, value);
  }

  public Hologram hologram() {
    return text;
  }

  @Override
  void maintain(Player player) {
    Scoreboard board = player.getScoreboard();
    boards.add(board);
    Team team = board.getTeam(hiddenTeam);
    if (team == null) team = board.registerNewTeam(hiddenTeam);
    if (team.getNameTagVisibility() != NameTagVisibility.NEVER)
      team.setNameTagVisibility(NameTagVisibility.NEVER);
    if (!team.hasEntry(body.getName())) team.addEntry(body.getName());
  }

  @Override
  void showNow(Player player) {
    maintain(player);
    PacketSender.send(
        player,
        new PacketPlayOutPlayerInfo(PacketPlayOutPlayerInfo.EnumPlayerInfoAction.ADD_PLAYER, body));
    PacketSender.send(player, new PacketPlayOutNamedEntitySpawn(body));
    PacketSender.send(
        player, new PacketPlayOutEntityHeadRotation(body, (byte) (anchor.getYaw() * 256 / 360)));
    if (hand != null)
      PacketSender.send(
          player,
          new PacketPlayOutEntityEquipment(
              body.getId(),
              0,
              org.bukkit.craftbukkit.v1_8_R3.inventory.CraftItemStack.asNMSCopy(hand)));
    Object token = new Object();
    displays.put(player.getUniqueId(), token);
    org.bukkit.Bukkit.getScheduler()
        .runTaskLater(
            owner,
            () -> {
              if (!closed && player.isOnline() && displays.get(player.getUniqueId()) == token)
                PacketSender.send(
                    player,
                    new PacketPlayOutPlayerInfo(
                        PacketPlayOutPlayerInfo.EnumPlayerInfoAction.REMOVE_PLAYER, body));
            },
            40L);
  }

  @Override
  void hideNow(Player player) {
    displays.remove(player.getUniqueId());
    if (!player.isOnline()) return;
    PacketSender.send(player, new PacketPlayOutEntityDestroy(body.getId()));
    PacketSender.send(
        player,
        new PacketPlayOutPlayerInfo(
            PacketPlayOutPlayerInfo.EnumPlayerInfoAction.REMOVE_PLAYER, body));
  }

  @Override
  public void close() {
    if (closed) return;
    super.close();
    text.close();
    platform.interactions.remove(body.getId());
    for (Scoreboard board : new ArrayList<>(boards)) {
      Team team = board.getTeam(hiddenTeam);
      if (team != null) {
        team.removeEntry(body.getName());
        if (team.getEntries().isEmpty()) team.unregister();
      }
    }
    displays.clear();
    boards.clear();
  }
}
