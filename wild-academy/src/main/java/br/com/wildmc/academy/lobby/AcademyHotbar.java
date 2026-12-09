package br.com.wildmc.academy.lobby;

import br.com.wildmc.academy.WildAcademy;
import br.com.wildmc.shared.ui.hotbar.InventoryReordering;
import java.util.Arrays;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.*;

public final class AcademyHotbar implements Listener {
  private final WildAcademy plugin;

  public AcademyHotbar(WildAcademy plugin) {
    this.plugin = plugin;
  }

  public void start() {
    Bukkit.getPluginManager().registerEvents(this, plugin);
    for (Player player : Bukkit.getOnlinePlayers()) give(player);
  }

  private ItemStack item(Material type, int data, String name, String... lore) {
    ItemStack item = new ItemStack(type, 1, (short) data);
    ItemMeta meta = item.getItemMeta();
    meta.setDisplayName(name);
    meta.setLore(Arrays.asList(lore));
    item.setItemMeta(meta);
    return item;
  }

  private boolean locked(ItemStack item) {
    if (item == null || !item.hasItemMeta()) return false;
    String name = item.getItemMeta().getDisplayName();
    return (item.getType() == Material.COMPASS && "§aSelecionar jogo".equals(name))
        || (item.getType() == Material.SKULL_ITEM && "§aPerfil".equals(name))
        || (item.getType() == Material.BLAZE_ROD && "§aDesafiar jogador".equals(name))
        || (item.getType() == Material.ANVIL && "§aEditar inventário".equals(name))
        || (item.getType() == Material.EMERALD && "§aLoja".equals(name));
  }

  private void give(Player player) {
    for (int i = 0; i < player.getInventory().getSize(); i++)
      if (locked(player.getInventory().getItem(i))) player.getInventory().setItem(i, null);
    player
        .getInventory()
        .setItem(0, item(Material.COMPASS, 0, "§aSelecionar jogo", "§7Abra o menu de jogos!"));
    ItemStack head =
        item(Material.SKULL_ITEM, 3, "§aPerfil", "§7Veja algumas de suas informações.");
    SkullMeta meta = (SkullMeta) head.getItemMeta();
    meta.setOwner(player.getName());
    head.setItemMeta(meta);
    player.getInventory().setItem(1, head);
    player
        .getInventory()
        .setItem(
            4,
            item(
                Material.BLAZE_ROD,
                0,
                "§aDesafiar jogador",
                "§7Convite jogadores para diferentes",
                "§7modos de duelo."));
    player
        .getInventory()
        .setItem(
            7,
            item(
                Material.ANVIL,
                0,
                "§aEditar inventário",
                "§7Edite o formato do inventário",
                "§7para diferentes modos de duelo."));
    player
        .getInventory()
        .setItem(8, item(Material.EMERALD, 0, "§aLoja", "§7Compre kits usando seus coins."));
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

  @EventHandler
  public void drop(PlayerDropItemEvent e) {
    if (locked(e.getItemDrop().getItemStack())) e.setCancelled(true);
  }

  @EventHandler
  public void death(PlayerDeathEvent e) {
    e.getDrops().removeIf(this::locked);
  }

  @EventHandler
  public void click(InventoryClickEvent e) {
    ItemStack key =
        e.getClick() == ClickType.NUMBER_KEY && e.getHotbarButton() >= 0
            ? e.getWhoClicked().getInventory().getItem(e.getHotbarButton())
            : null;
    if (!InventoryReordering.allows(e)
        && (locked(e.getCurrentItem()) || locked(e.getCursor()) || locked(key)))
      e.setCancelled(true);
  }

  @EventHandler
  public void drag(InventoryDragEvent e) {
    if (locked(e.getOldCursor()) && !InventoryReordering.allows(e)) e.setCancelled(true);
  }

  @EventHandler
  public void use(PlayerInteractEvent e) {
    if (locked(e.getItem())) {
      e.setUseInteractedBlock(Event.Result.DENY);
      e.setUseItemInHand(Event.Result.DENY);
    }
  }
}
