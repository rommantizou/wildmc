package br.com.wildmc.hg.room.crafting;

import java.util.Iterator;
import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.ShapelessRecipe;

public final class SoupRecipes {
  private SoupRecipes() {}

  public static void register() {
    add(Material.CACTUS, 0);
    add(Material.INK_SACK, 3);
  }

  private static void add(Material ingredient, int data) {
    Iterator<Recipe> recipes = Bukkit.recipeIterator();
    while (recipes.hasNext()) {
      Recipe recipe = recipes.next();
      if (!(recipe instanceof ShapelessRecipe)
          || recipe.getResult().getType() != Material.MUSHROOM_SOUP) continue;
      List<ItemStack> items = ((ShapelessRecipe) recipe).getIngredientList();
      if (items.size() == 2
          && items.stream().anyMatch(item -> item.getType() == Material.BOWL)
          && items.stream()
              .anyMatch(item -> item.getType() == ingredient && item.getDurability() == data))
        return;
    }
    Bukkit.addRecipe(
        new ShapelessRecipe(new ItemStack(Material.MUSHROOM_SOUP))
            .addIngredient(Material.BOWL)
            .addIngredient(ingredient, data));
  }
}
