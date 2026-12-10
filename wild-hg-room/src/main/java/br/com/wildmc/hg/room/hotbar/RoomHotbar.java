package br.com.wildmc.hg.room.hotbar;

import br.com.wildmc.platform.menu.MenuItems;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.PlayerInventory;

public final class RoomHotbar {
  private RoomHotbar() {}

  public static void give(Player player) {
    PlayerInventory inventory = player.getInventory();
    inventory.setItem(0, MenuItems.item(Material.CHEST, "§aSelecionar kit 1"));
    inventory.setItem(1, MenuItems.item(Material.CHEST, "§aSelecionar kit 2"));
    inventory.setItem(2, MenuItems.item(Material.EMERALD, "§aComprar kits"));
    inventory.setItem(4, MenuItems.item(Material.ENCHANTED_BOOK, "§aKit Diário"));
    inventory.setItem(5, MenuItems.item(Material.REDSTONE_COMPARATOR, "§aPreferências do HG"));
    inventory.setItem(
        8,
        MenuItems.item(
            Material.DIAMOND,
            "§bFila Automática",
            "§7Jogue outro modo enquanto espera e",
            "§7volte automaticamente para a partida.",
            "",
            "§eClique para entrar."));
  }
}
