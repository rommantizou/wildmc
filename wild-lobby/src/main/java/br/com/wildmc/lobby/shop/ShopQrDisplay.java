package br.com.wildmc.lobby.shop;

import br.com.wildmc.core.shop.*;
import br.com.wildmc.lobby.WildLobbyPlugin;
import java.awt.image.BufferedImage;
import java.util.*;
import org.bukkit.*;
import org.bukkit.craftbukkit.v1_8_R3.inventory.CraftItemStack;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.map.*;

final class ShopQrDisplay implements Listener {
  private final WildLobbyPlugin plugin;
  private final Map<UUID, BufferedImage> images = new HashMap<>();
  private MapView map;

  ShopQrDisplay(WildLobbyPlugin plugin) {
    this.plugin = plugin;
    Bukkit.getPluginManager().registerEvents(this, plugin);
  }

  @EventHandler
  public void paymentApproved(ShopService.PaymentApprovedEvent event) {
    Player player = Bukkit.getPlayer(event.playerId);
    if (player != null) restore(player);
  }

  void show(Player player, ShopService.Payment payment) {
    try {
      BufferedImage qr = PaymentQr.render(payment.code, new java.io.File("server-icon.png"));
      if (map == null) {
        map = Bukkit.createMap(player.getWorld());
        for (MapRenderer renderer : new ArrayList<>(map.getRenderers()))
          map.removeRenderer(renderer);
        map.addRenderer(
            new MapRenderer(true) {
              @Override
              public void render(MapView view, MapCanvas canvas, Player viewer) {
                BufferedImage image = images.get(viewer.getUniqueId());
                if (image != null) canvas.drawImage(0, 0, image);
              }
            });
      }
      player.closeInventory();
      restore(player);
      int slot = 2;
      ItemStack previous = player.getInventory().getItem(slot);
      if (previous != null && previous.getType() != Material.AIR) {
        slot = -1;
        for (int i = 0; i < 9; i++) {
          ItemStack current = player.getInventory().getItem(i);
          if (current == null || current.getType() == Material.AIR) {
            slot = i;
            break;
          }
        }
      }
      if (slot < 0) {
        player.sendMessage("§cLibere um espaço na hotbar para receber o QR Code.");
        return;
      }
      images.put(player.getUniqueId(), qr);
      ItemStack item = new ItemStack(Material.MAP, 1, map.getId());
      net.minecraft.server.v1_8_R3.ItemStack tagged = CraftItemStack.asNMSCopy(item);
      net.minecraft.server.v1_8_R3.NBTTagCompound tag =
          tagged.hasTag() ? tagged.getTag() : new net.minecraft.server.v1_8_R3.NBTTagCompound();
      tag.setBoolean("wildShopQr", true);
      tagged.setTag(tag);
      player.getInventory().setItem(slot, CraftItemStack.asCraftMirror(tagged));
      player.sendMap(map);
      Bukkit.getScheduler()
          .runTaskLater(
              plugin,
              () -> {
                if (images.get(player.getUniqueId()) == qr) restore(player);
              },
              42000L);
    } catch (Exception ex) {
      player.sendMessage("§cNão foi possível exibir o mapa. Use o link do Pix no chat.");
    }
  }

  private void restore(Player player) {
    images.remove(player.getUniqueId());
    for (int i = 0; i < player.getInventory().getSize(); i++)
      if (qrItem(player.getInventory().getItem(i))) player.getInventory().setItem(i, null);
  }

  private boolean qrItem(ItemStack item) {
    if (item == null || item.getType() != Material.MAP) return false;
    net.minecraft.server.v1_8_R3.ItemStack stack = CraftItemStack.asNMSCopy(item);
    return stack.hasTag() && stack.getTag().getBoolean("wildShopQr");
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  public void protectMap(InventoryClickEvent event) {
    ItemStack hotbar =
        event.getHotbarButton() >= 0
            ? event.getWhoClicked().getInventory().getItem(event.getHotbarButton())
            : null;
    if (qrItem(event.getCurrentItem()) || qrItem(event.getCursor()) || qrItem(hotbar))
      event.setCancelled(true);
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  public void dropMap(PlayerDropItemEvent event) {
    if (qrItem(event.getItemDrop().getItemStack())) event.setCancelled(true);
  }

  @EventHandler
  public void join(PlayerJoinEvent event) {
    restore(event.getPlayer());
  }

  @EventHandler
  public void death(org.bukkit.event.entity.PlayerDeathEvent event) {
    event.getDrops().removeIf(this::qrItem);
    restore(event.getEntity());
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  public void frame(PlayerInteractEntityEvent event) {
    if (qrItem(event.getPlayer().getItemInHand())) event.setCancelled(true);
  }

  @EventHandler
  public void world(PlayerChangedWorldEvent event) {
    restore(event.getPlayer());
  }

  @EventHandler
  public void quit(PlayerQuitEvent event) {
    restore(event.getPlayer());
  }

  @EventHandler
  public void disable(org.bukkit.event.server.PluginDisableEvent event) {
    if (event.getPlugin() == plugin) {
      for (Player player : Bukkit.getOnlinePlayers()) restore(player);
    }
  }

  @EventHandler
  public void drag(InventoryDragEvent event) {
    if (qrItem(event.getOldCursor())) event.setCancelled(true);
  }
}
