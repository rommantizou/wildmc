package br.com.wildmc.duels.gladiator;

import java.util.*;
import org.bukkit.*;
import org.bukkit.inventory.*;
import br.com.wildmc.shared.ui.kit.KitDefaults;

public final class GladiatorKit {
  private GladiatorKit() {}
  public static ItemStack[] contents(List<?> saved) {
    return contents(saved,5);
  }
  public static ItemStack[] contents(List<?> saved,int template) {
    ItemStack[] defaults=KitDefaults.defaults(template),items=new ItemStack[36];
    for(int i=0;i<45;i++)if(i<27||i>=36) {
      Object value=saved==null?defaults[i]:i<saved.size()?saved.get(i):null;
      if(value instanceof ItemStack)items[i>=36?i-36:i+9]=((ItemStack)value).clone();
    }
    for(int i=0;i<items.length;i++)if(items[i]==null||items[i].getType()==Material.AIR)
      items[i]=new ItemStack(Material.MUSHROOM_SOUP);
    return items;
  }
  public static void registerRecipes() {
    for(Material ingredient:new Material[]{Material.INK_SACK,Material.CACTUS}) {
      int durability=ingredient==Material.INK_SACK?3:0;boolean exists=false;
      Iterator<Recipe> recipes=Bukkit.recipeIterator();
      while(recipes.hasNext()) {
        Recipe recipe=recipes.next();
        if(!(recipe instanceof ShapelessRecipe)||recipe.getResult().getType()!=Material.MUSHROOM_SOUP)continue;
        List<ItemStack> items=((ShapelessRecipe)recipe).getIngredientList();
        if(items.size()==2&&items.stream().anyMatch(i->i.getType()==Material.BOWL)
            &&items.stream().anyMatch(i->i.getType()==ingredient&&i.getDurability()==durability)){exists=true;break;}
      }
      if(!exists)Bukkit.addRecipe(new ShapelessRecipe(new ItemStack(Material.MUSHROOM_SOUP))
          .addIngredient(Material.BOWL).addIngredient(ingredient,durability));
    }
  }
}
