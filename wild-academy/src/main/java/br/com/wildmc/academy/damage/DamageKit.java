package br.com.wildmc.academy.damage;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

final class DamageKit {
  private DamageKit() {}

  static ItemStack[] contents(DamageSettings settings) {
    ItemStack[] items = new ItemStack[36];
    for (int i = 1; i < 9; i++) items[i] = new ItemStack(Material.MUSHROOM_SOUP);
    if (settings.full) {
      for (int i = 9; i < 36; i++) items[i] = recraft(settings.cocoa, (i - 9) % 3);
    } else {
      for (int i = 0; i < 3; i++) items[13 + i] = recraft(settings.cocoa, i);
    }
    return items;
  }

  private static ItemStack recraft(boolean cocoa, int slot) {
    if (slot == 0) return new ItemStack(Material.BOWL, 64);
    return cocoa
        ? new ItemStack(Material.INK_SACK, 64, (short) 3)
        : new ItemStack(slot == 1 ? Material.RED_MUSHROOM : Material.BROWN_MUSHROOM, 64);
  }

  static ItemStack[] armor(boolean enabled) {
    return enabled
        ? new ItemStack[] {
          new ItemStack(Material.IRON_BOOTS),
          new ItemStack(Material.IRON_LEGGINGS),
          new ItemStack(Material.IRON_CHESTPLATE),
          new ItemStack(Material.IRON_HELMET)
        }
        : new ItemStack[4];
  }
}
