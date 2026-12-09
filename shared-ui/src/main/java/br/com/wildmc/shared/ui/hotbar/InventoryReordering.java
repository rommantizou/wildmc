package br.com.wildmc.shared.ui.hotbar;

import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.InventoryView;

public final class InventoryReordering {
  private InventoryReordering() {}

  private static boolean storage(InventoryView view, int rawSlot) {
    return view.getTopInventory().getType() == InventoryType.CRAFTING
        && rawSlot >= view.getTopInventory().getSize()
        && rawSlot < 45
        && view.convertSlot(rawSlot) >= 0
        && view.convertSlot(rawSlot) < 36;
  }

  public static boolean allows(InventoryClickEvent event) {
    if (!storage(event.getView(), event.getRawSlot())) return false;
    switch (event.getClick()) {
      case LEFT:
      case RIGHT:
      case SHIFT_LEFT:
      case SHIFT_RIGHT:
      case NUMBER_KEY:
      case DOUBLE_CLICK:
        return true;
      default:
        return false;
    }
  }

  public static boolean allows(InventoryDragEvent event) {
    return !event.getRawSlots().isEmpty()
        && event.getRawSlots().stream().allMatch(slot -> storage(event.getView(), slot));
  }
}
