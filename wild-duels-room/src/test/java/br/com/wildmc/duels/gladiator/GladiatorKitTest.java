package br.com.wildmc.duels.gladiator;

import java.util.*;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.junit.Test;
import static org.junit.Assert.*;

public class GladiatorKitTest {
  @Test public void emptySlotsReceiveSoupWithoutChangingSavedEquipmentOrLayout() {
    List<ItemStack> saved=new ArrayList<>(Collections.nCopies(45,null));
    saved.set(40,new ItemStack(Material.DIAMOND_SWORD));
    saved.set(0,new ItemStack(Material.BOWL,64));
    saved.set(1,new ItemStack(Material.INK_SACK,64,(short)3));
    ItemStack[] contents=GladiatorKit.contents(saved);
    assertEquals(Material.DIAMOND_SWORD,contents[4].getType());
    assertEquals(Material.BOWL,contents[9].getType());assertEquals(64,contents[9].getAmount());
    assertEquals(Material.INK_SACK,contents[10].getType());assertEquals(3,contents[10].getDurability());
    for(int slot=0;slot<36;slot++)if(slot!=4&&slot!=9&&slot!=10) {
      assertEquals(Material.MUSHROOM_SOUP,contents[slot].getType());assertEquals(1,contents[slot].getAmount());
    }
    contents[9].setAmount(1);assertEquals(64,saved.get(0).getAmount());assertNull(saved.get(36));
  }
}
