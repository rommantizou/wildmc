package br.com.wildmc.core.service.skin;

import java.util.function.Predicate;
import org.bukkit.configuration.ConfigurationSection;

public final class SkinState {
  public final SkinTexture initial;
  public final SkinTexture custom;

  public SkinState(SkinTexture initial, SkinTexture custom) {
    this.initial = initial;
    this.custom = custom;
  }

  public static SkinState read(ConfigurationSection data, Predicate<SkinTexture> initialCatalog) {
    if (data.getInt("state-version") >= 1)
      return new SkinState(SkinTexture.read(data, "initial"), SkinTexture.read(data, "custom"));
    SkinTexture legacy = SkinTexture.read(data, "");
    boolean assigned =
        legacy != null && data.getBoolean("initial-assigned") && initialCatalog.test(legacy);
    return new SkinState(assigned ? legacy : null, assigned ? null : legacy);
  }

  public SkinState withInitial(SkinTexture texture) {
    return new SkinState(texture, custom);
  }

  public SkinState withCustom(SkinTexture texture) {
    return new SkinState(initial, texture);
  }

  public SkinTexture effective(SkinTexture original) {
    return custom != null ? custom : initial != null ? initial : original;
  }

  public void write(ConfigurationSection data) {
    data.set("state-version", 1);
    data.set("initial-assigned", initial != null);
    SkinTexture.write(data, "initial", initial);
    SkinTexture.write(data, "custom", custom);
    SkinTexture.write(data, "", custom != null ? custom : initial);
  }
}
