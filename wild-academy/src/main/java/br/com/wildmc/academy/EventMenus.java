package br.com.wildmc.academy;

import br.com.wildmc.core.WildCorePlugin;
import br.com.wildmc.core.service.TagService;
import java.util.Arrays;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;

final class EventMenus implements Listener {
  private final WildAcademy plugin;

  EventMenus(WildAcademy plugin) {
    this.plugin = plugin;
    Bukkit.getPluginManager().registerEvents(this, plugin);
  }

  private boolean canCreate(Player player) {
    TagService tags =
        ((WildCorePlugin) Bukkit.getPluginManager().getPlugin("wild-core"))
            .services()
            .get(TagService.class);
    return player.hasPermission("wild.academy.events.create") || tags.hasAccess(player, "savage");
  }

  private ItemStack item(Material type, String name, String... lore) {
    ItemStack item = new ItemStack(type);
    ItemMeta meta = item.getItemMeta();
    meta.setDisplayName(name);
    if (lore.length > 0) meta.setLore(Arrays.asList(lore));
    item.setItemMeta(meta);
    return item;
  }

  void open(Player player) {
    Menu menu = new Menu(false, 27, "Eventos");
    menu.inventory.setItem(
        12,
        item(
            Material.BREWING_STAND_ITEM,
            "§aCriar um evento",
            "§7Crie uma sala customizada.",
            "",
            "§7Exclusivo ao rank §c§lSAVAGE",
            "",
            canCreate(player) ? "§eClique para criar!" : "§cVocê não tem permissão para criar."));
    menu.inventory.setItem(
        14,
        item(
            Material.COMPASS,
            "§aEntrar em um evento",
            "§7Veja todas as salas disponíveis.",
            "",
            "§eClique para ver!"));
    player.openInventory(menu.inventory);
  }

  private void rooms(Player player) {
    Menu menu = new Menu(true, 54, "Salas disponíveis");
    menu.inventory.setItem(22, item(Material.WEB, "§cNenhuma sala foi encontrada."));
    menu.inventory.setItem(45, item(Material.ARROW, "§aVoltar", "§7Para Eventos."));
    player.openInventory(menu.inventory);
  }

  @EventHandler
  public void click(InventoryClickEvent event) {
    if (!(event.getView().getTopInventory().getHolder() instanceof Menu)) return;
    event.setCancelled(true);
    if (!(event.getWhoClicked() instanceof Player)) return;
    Player player = (Player) event.getWhoClicked();
    Menu menu = (Menu) event.getView().getTopInventory().getHolder();
    if (menu.rooms && event.getRawSlot() == 45) open(player);
    else if (!menu.rooms && event.getRawSlot() == 14) rooms(player);
    else if (!menu.rooms && event.getRawSlot() == 12) {
      player.sendMessage(
          canCreate(player)
              ? "§eA criação de salas de eventos ainda não está disponível."
              : "§cVocê não tem permissão para criar.");
    }
  }

  @EventHandler
  public void drag(InventoryDragEvent event) {
    if (event.getView().getTopInventory().getHolder() instanceof Menu) event.setCancelled(true);
  }

  private static final class Menu implements InventoryHolder {
    final boolean rooms;
    final Inventory inventory;

    Menu(boolean rooms, int size, String title) {
      this.rooms = rooms;
      inventory = Bukkit.createInventory(this, size, title);
    }

    @Override
    public Inventory getInventory() {
      return inventory;
    }
  }
}
