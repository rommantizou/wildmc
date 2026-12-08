package br.com.wildmc.platform.menu;

import java.util.Arrays;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.craftbukkit.v1_8_R3.inventory.CraftItemStack;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

public final class MenuItems {
  private MenuItems() {}

  public static ItemStack item(Material type, String name, String... lore) {
    return item(type, 1, 0, name, lore);
  }

  public static ItemStack item(Material type, String name, List<String> lore) {
    return item(type, name, lore.toArray(new String[0]));
  }

  public static ItemStack item(Material type, int data, String name, String... lore) {
    return item(type, 1, data, name, lore);
  }

  public static ItemStack item(Material type, int amount, int data, String name, String... lore) {
    ItemStack item = new ItemStack(type, amount, (short) data);
    ItemMeta meta = item.getItemMeta();
    meta.setDisplayName(name);
    if (lore.length > 0) meta.setLore(Arrays.asList(lore));
    item.setItemMeta(meta);
    return item;
  }

  public static ItemStack counter(ItemStack item, int count) {
    net.minecraft.server.v1_8_R3.ItemStack handle = CraftItemStack.asNMSCopy(item);
    handle.count = Math.max(0, Math.min(127, count));
    return CraftItemStack.asCraftMirror(handle);
  }
}
