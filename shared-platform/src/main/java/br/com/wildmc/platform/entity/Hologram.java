package br.com.wildmc.platform.entity;

import java.util.*;
import java.util.function.BiConsumer;
import net.minecraft.server.v1_8_R3.*;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.craftbukkit.v1_8_R3.CraftWorld;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

public final class Hologram extends Visual {
  private final List<EntityArmorStand> lines = new ArrayList<>();
  private final List<TextLine> layout;
  private final BiConsumer<Player, Integer> action;
  private final EntitySlime proxy;

  static final class Hit {
    final double distance;
    final int line;

    Hit(double distance, int line) {
      this.distance = distance;
      this.line = line;
    }
  }

  Hologram(
      SharedEntities platform,
      JavaPlugin owner,
      Location anchor,
      List<TextLine> layout,
      BiConsumer<Player, Integer> action) {
    super(platform, owner, anchor);
    if (layout.isEmpty()) throw new IllegalArgumentException("Holograma sem linhas.");
    this.layout = new ArrayList<>(layout);
    this.action = action;
    WorldServer world = ((CraftWorld) anchor.getWorld()).getHandle();
    for (TextLine spec : layout) {
      EntityArmorStand entity =
          new EntityArmorStand(world, anchor.getX(), anchor.getY() + spec.offset, anchor.getZ());
      org.bukkit.entity.ArmorStand stand = (org.bukkit.entity.ArmorStand) entity.getBukkitEntity();
      stand.setVisible(false);
      stand.setSmall(true);
      stand.setGravity(false);
      stand.setMarker(spec.marker);
      stand.setCustomNameVisible(true);
      stand.setCustomName(spec.text);
      lines.add(entity);
      if (action != null)
        platform.interactions.register(
            entity.getId(), player -> platform.interactions.clickText(player));
    }
    if (action != null) {
      proxy = new EntitySlime(world);
      proxy.setInvisible(true);
      updateProxy();
      platform.interactions.register(
          proxy.getId(), player -> platform.interactions.clickText(player));
      platform.interactions.register(this);
    } else proxy = null;
  }

  public int size() {
    return lines.size();
  }

  public String text(int index) {
    return lines.get(index).getCustomName();
  }

  public int entityId(int index) {
    return lines.get(index).getId();
  }

  public Location lineLocation(int index) {
    TextLine spec = layout.get(index);
    return anchor.clone().add(0, spec.offset + TextHitbox.labelHeight(spec.marker, true), 0);
  }

  public void text(int index, String text) {
    if (closed) return;
    Objects.requireNonNull(text, "text");
    EntityArmorStand line = lines.get(index);
    if (text.equals(line.getCustomName())) return;
    line.setCustomName(text);
    broadcast(
        player ->
            PacketSender.send(
                player,
                new PacketPlayOutEntityMetadata(line.getId(), line.getDataWatcher(), true)));
    if (proxy != null) updateProxy();
  }

  private int width(String text) {
    String plain = ChatColor.stripColor(text);
    try {
      return org.bukkit.map.MinecraftFont.Font.getWidth(plain)
          + (text.contains("§l") ? plain.length() : 0);
    } catch (IllegalArgumentException exception) {
      return plain.length() * 6;
    }
  }

  private void updateProxy() {
    double low = Double.POSITIVE_INFINITY, high = Double.NEGATIVE_INFINITY;
    int width = 1;
    for (int i = 0; i < lines.size(); i++) {
      double y = lineLocation(i).getY();
      low = Math.min(low, y - .25);
      high = Math.max(high, y + .05);
      width = Math.max(width, width(text(i)));
    }
    int size = Math.max(1, (int) Math.ceil(Math.max(high - low, width * .02666667 + .1) / .51));
    double y = (low + high - size * .51) / 2;
    if (proxy.getSize() == size && Math.abs(proxy.locY - y) < .0001) return;
    proxy.setSize(size);
    proxy.setLocation(anchor.getX(), y, anchor.getZ(), 0, 0);
    broadcast(player -> PacketSender.send(player, new PacketPlayOutSpawnEntityLiving(proxy)));
  }

  Hit intersect(Player player) {
    if (closed
        || action == null
        || !viewers.contains(player.getUniqueId())
        || !player.getWorld().equals(anchor.getWorld())) return null;
    Location eye = player.getEyeLocation();
    org.bukkit.util.Vector direction = eye.getDirection();
    Hit hit = null;
    for (int i = 0; i < lines.size(); i++) {
      Location at = lineLocation(i);
      double distance =
          TextHitbox.intersect(
              eye.getX(),
              eye.getY(),
              eye.getZ(),
              direction.getX(),
              direction.getY(),
              direction.getZ(),
              at.getX(),
              at.getY(),
              at.getZ(),
              width(text(i)));
      if (!Double.isNaN(distance) && (hit == null || distance < hit.distance))
        hit = new Hit(distance, i);
    }
    return hit;
  }

  void click(Player player, int line) {
    if (!closed && owner.isEnabled() && platform.interactions.allow(owner, "hologram", player, 350))
      action.accept(player, line);
  }

  @Override
  void showNow(Player player) {
    for (EntityArmorStand line : lines)
      PacketSender.send(player, new PacketPlayOutSpawnEntityLiving(line));
    if (proxy != null) PacketSender.send(player, new PacketPlayOutSpawnEntityLiving(proxy));
  }

  @Override
  void hideNow(Player player) {
    if (!player.isOnline()) return;
    int[] ids = new int[lines.size() + (proxy == null ? 0 : 1)];
    for (int i = 0; i < lines.size(); i++) ids[i] = lines.get(i).getId();
    if (proxy != null) ids[lines.size()] = proxy.getId();
    PacketSender.send(player, new PacketPlayOutEntityDestroy(ids));
  }

  @Override
  public void close() {
    if (closed) return;
    super.close();
    for (EntityArmorStand line : lines) platform.interactions.remove(line.getId());
    if (proxy != null) platform.interactions.remove(proxy.getId());
    platform.interactions.remove(this);
  }
}
