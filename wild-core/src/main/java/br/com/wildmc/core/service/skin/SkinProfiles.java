package br.com.wildmc.core.service.skin;

import java.lang.reflect.*;
import java.util.Collection;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

final class SkinProfiles {
  private final Method profile, properties, get, removeAll, put, value, signature;
  private final Constructor<?> property;

  SkinProfiles() throws ReflectiveOperationException {
    String version = Bukkit.getServer().getClass().getPackage().getName().split("\\.")[3];
    profile =
        Class.forName("org.bukkit.craftbukkit." + version + ".entity.CraftPlayer")
            .getMethod("getProfile");
    properties = Class.forName("com.mojang.authlib.GameProfile").getMethod("getProperties");
    Class<?> map = Class.forName("com.mojang.authlib.properties.PropertyMap");
    get = map.getMethod("get", Object.class);
    removeAll = map.getMethod("removeAll", Object.class);
    put = map.getMethod("put", Object.class, Object.class);
    Class<?> type = Class.forName("com.mojang.authlib.properties.Property");
    value = type.getMethod("getValue");
    signature = type.getMethod("getSignature");
    property = type.getConstructor(String.class, String.class, String.class);
  }

  SkinTexture read(Player player) throws ReflectiveOperationException {
    Collection<?> textures =
        (Collection<?>) get.invoke(properties.invoke(profile.invoke(player)), "textures");
    if (textures.isEmpty()) return null;
    Object texture = textures.iterator().next();
    return new SkinTexture((String) value.invoke(texture), (String) signature.invoke(texture));
  }

  void apply(Player player, SkinTexture texture) throws ReflectiveOperationException {
    Object map = properties.invoke(profile.invoke(player));
    removeAll.invoke(map, "textures");
    if (texture != null)
      put.invoke(
          map, "textures", property.newInstance("textures", texture.value, texture.signature));
  }
}
