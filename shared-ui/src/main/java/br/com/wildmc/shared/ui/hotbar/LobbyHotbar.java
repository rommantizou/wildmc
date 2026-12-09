package br.com.wildmc.shared.ui.hotbar;

import java.util.Arrays;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.*;

public final class LobbyHotbar implements Listener {
  private final org.bukkit.plugin.java.JavaPlugin plugin;
  private static final String MARKER = "§0wild-lobby:hotbar";

  public LobbyHotbar(org.bukkit.plugin.java.JavaPlugin plugin) {
    this.plugin = plugin;
  }

  public void start() {
    Bukkit.getPluginManager().registerEvents(this, plugin);
    for (Player player : Bukkit.getOnlinePlayers()) give(player);
  }

  private ItemStack item(Material material, short data, String name, String... lore) {
    ItemStack item = new ItemStack(material, 1, data);
    ItemMeta meta = item.getItemMeta();
    meta.setDisplayName(name);
    java.util.List<String> lines = new java.util.ArrayList<>(Arrays.asList(lore));
    meta.setLore(lines);
    item.setItemMeta(meta);
    return item;
  }

  private boolean locked(ItemStack item) {
    if (item == null || !item.hasItemMeta()) return false;
    ItemMeta meta = item.getItemMeta();
    if (meta.hasLore() && meta.getLore().contains(MARKER)) return true;
    String name = meta.getDisplayName();
    return (item.getType() == Material.COMPASS
            && ("§aSelecionar jogo".equals(name) || "§aSeletor de servidores".equals(name)))
        || (item.getType() == Material.SKULL_ITEM
            && ("§aPerfil".equals(name) || "§aMeu perfil".equals(name)))
        || (item.getType() == Material.INK_SACK
            && ("§aVisibilidade dos jogadores".equals(name)
                || "§fJogadores: §aON".equals(name)
                || "§fJogadores: §cOFF".equals(name)))
        || (item.getType() == Material.WATCH && "§aSeletor de lobbies".equals(name));
  }

  private boolean slot(int slot) {
    return slot == 0 || slot == 1 || slot == 7 || slot == 8;
  }

  private void give(Player player) {
    for (int i = 0; i < player.getInventory().getSize(); i++)
      if (locked(player.getInventory().getItem(i))) player.getInventory().setItem(i, null);
    player
        .getInventory()
        .setItem(
            0, item(Material.COMPASS, (short) 0, "§aSelecionar jogo", "§7Abra o menu de jogos!"));
    ItemStack head =
        item(Material.SKULL_ITEM, (short) 3, "§aPerfil", "§7Veja algumas de suas informações.");
    SkullMeta meta = (SkullMeta) head.getItemMeta();
    meta.setOwner(player.getName());
    head.setItemMeta(meta);
    player.getInventory().setItem(1, head);
    player
        .getInventory()
        .setItem(7, item(Material.INK_SACK, (short) 10, "§aVisibilidade dos jogadores"));
    player
        .getInventory()
        .setItem(
            8,
            item(Material.WATCH, (short) 0, "§aSeletor de lobbies", "§7Escolha um outro lobby!"));
  }

  @EventHandler
  public void join(PlayerJoinEvent e) {
    give(e.getPlayer());
  }

  @EventHandler
  public void respawn(PlayerRespawnEvent e) {
    Bukkit.getScheduler()
        .runTask(
            plugin,
            () -> {
              if (e.getPlayer().isOnline()) give(e.getPlayer());
            });
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  public void drop(PlayerDropItemEvent e) {
    if (locked(e.getItemDrop().getItemStack())) e.setCancelled(true);
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  public void click(InventoryClickEvent e) {
    if (locked(e.getCurrentItem())
        || locked(e.getCursor())
        || (e.getClickedInventory() instanceof PlayerInventory && slot(e.getSlot()))
        || (e.getClick() == ClickType.NUMBER_KEY && slot(e.getHotbarButton())))
      e.setCancelled(true);
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  public void drag(InventoryDragEvent e) {
    if (locked(e.getOldCursor())) {
      e.setCancelled(true);
      return;
    }
    for (int raw : e.getRawSlots()) {
      if (raw >= e.getView().getTopInventory().getSize() && slot(e.getView().convertSlot(raw))) {
        e.setCancelled(true);
        return;
      }
    }
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  public void use(PlayerInteractEvent e) {
    if (locked(e.getItem())) {
      e.setUseInteractedBlock(Event.Result.DENY);
      e.setUseItemInHand(Event.Result.DENY);
    }
  }

  @EventHandler
  public void death(PlayerDeathEvent e) {
    e.getDrops().removeIf(this::locked);
  }
}
