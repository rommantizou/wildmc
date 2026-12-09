package br.com.wildmc.shared.ui.kit;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

public final class KitDefaults {
  private KitDefaults() {}

  private static ItemStack stack(Material material, int amount) {
    return new ItemStack(material, amount);
  }

  public static ItemStack[] defaults(int mode) {
    ItemStack[] items = new ItemStack[45];
    if (mode == 5 || mode == 6) {
      for (int base : new int[] {0, 9}) {
        items[base] = stack(Material.IRON_HELMET, 1);
        items[base + 1] = stack(Material.IRON_CHESTPLATE, 1);
        items[base + 2] = stack(Material.IRON_LEGGINGS, 1);
        items[base + 3] = stack(Material.IRON_BOOTS, 1);
        items[base + 4] = stack(Material.BOWL, 64);
        for (int col = 5; col <= 7; col++)
          items[base + col] = new ItemStack(Material.INK_SACK, 64, (short) 3);
      }
      if (mode == 5) {
        items[8] = stack(Material.STONE_AXE, 1);
        items[17] = stack(Material.STONE_PICKAXE, 1);
        items[18] = stack(Material.LAVA_BUCKET, 1);
        items[19] = stack(Material.LAVA_BUCKET, 1);
        items[37] = stack(Material.WOOD, 64);
        items[38] = stack(Material.LAVA_BUCKET, 1);
        items[39] = stack(Material.WATER_BUCKET, 1);
        items[44] = stack(Material.COBBLE_WALL, 64);
      } else {
        items[7] = stack(Material.STONE_AXE, 1);
        items[8] = stack(Material.LAVA_BUCKET, 1);
        items[14] = stack(Material.RED_MUSHROOM, 64);
        items[15] = stack(Material.BROWN_MUSHROOM, 64);
        items[16] = stack(Material.STONE_PICKAXE, 1);
        items[17] = stack(Material.LAVA_BUCKET, 1);
        items[25] = stack(Material.WEB, 3);
        items[26] = stack(Material.WOOD, 64);
        items[37] = stack(Material.COBBLE_WALL, 64);
        items[38] = stack(Material.WATER_BUCKET, 1);
        items[39] = stack(Material.LAVA_BUCKET, 1);
      }
      items[36] = stack(mode == 5 ? Material.DIAMOND_SWORD : Material.IRON_SWORD, 1);
      return items;
    }
    if (mode == 2 || mode == 3 || mode == 4) {
      if (mode == 4) {
        for (int row = 0; row < 2; row++) {
          int base = row * 9;
          items[base + 4] = stack(Material.BOWL, 64);
          items[base + 5] = stack(Material.RED_MUSHROOM, 64);
          items[base + 6] = stack(Material.BROWN_MUSHROOM, 64);
          items[base + 7] = stack(Material.LAVA_BUCKET, 1);
        }
        items[8] = stack(Material.STONE_PICKAXE, 1);
        items[17] = stack(Material.STONE_AXE, 1);
        items[18] = stack(Material.IRON_HELMET, 1);
        items[19] = stack(Material.IRON_LEGGINGS, 1);
        items[20] = stack(Material.IRON_CHESTPLATE, 1);
        items[21] = stack(Material.IRON_BOOTS, 1);
        items[36] = stack(Material.DIAMOND_SWORD, 1);
        items[37] = stack(Material.COBBLE_WALL, 64);
        items[38] = stack(Material.WATER_BUCKET, 1);
        items[39] = stack(Material.LAVA_BUCKET, 1);
        items[40] = stack(Material.WOOD, 64);
      } else {
        for (int row = 0; row < 3; row++) {
          int base = row * 9;
          items[base] = stack(Material.IRON_HELMET, 1);
          items[base + 1] = stack(Material.IRON_CHESTPLATE, 1);
          items[base + 2] = stack(Material.IRON_LEGGINGS, 1);
          items[base + 3] = stack(Material.IRON_BOOTS, 1);
        }
        for (int base : new int[] {0, 9}) {
          items[base + 4] = stack(Material.BOWL, 64);
          for (int col = 5; col <= 7; col++)
            items[base + col] =
                mode == 2
                    ? new ItemStack(Material.INK_SACK, 64, (short) 3)
                    : stack(col == 6 ? Material.BROWN_MUSHROOM : Material.RED_MUSHROOM, 64);
        }
        items[8] = stack(mode == 2 ? Material.BOWL : Material.BROWN_MUSHROOM, 64);
        items[17] =
            stack(mode == 2 ? Material.IRON_INGOT : Material.BROWN_MUSHROOM, mode == 2 ? 30 : 64);
        if (mode == 3) items[26] = stack(Material.BOWL, 64);
        items[36] = stack(Material.DIAMOND_SWORD, 1);
        items[37] = stack(Material.IRON_CHESTPLATE, 1);
        items[44] = stack(Material.IRON_LEGGINGS, 1);
      }
      return items;
    }
    items[0] = stack(Material.IRON_HELMET, 1);
    items[1] = stack(Material.IRON_CHESTPLATE, 1);
    items[2] = stack(Material.IRON_LEGGINGS, 1);
    items[3] = stack(Material.IRON_BOOTS, 1);
    items[4] = stack(Material.BOWL, 64);
    items[5] = stack(Material.BROWN_MUSHROOM, 64);
    items[6] = stack(Material.RED_MUSHROOM, 64);
    items[7] = new ItemStack(Material.INK_SACK, 64, (short) 3);
    items[8] = stack(Material.LAVA_BUCKET, 1);
    items[16] = stack(Material.WOOD_PICKAXE, 1);
    items[17] = stack(Material.LAVA_BUCKET, 1);
    items[25] = stack(Material.STONE_AXE, 1);
    items[26] = stack(Material.WEB, 3);
    items[36] = stack(Material.DIAMOND_SWORD, 1);
    items[37] = stack(Material.COBBLE_WALL, 64);
    items[38] = stack(Material.LAVA_BUCKET, 1);
    items[39] = stack(Material.WATER_BUCKET, 1);
    items[44] = stack(Material.WOOD, 64);
    if (mode == 4) items[37] = stack(Material.DIAMOND_PICKAXE, 1);
    return items;
  }
}
