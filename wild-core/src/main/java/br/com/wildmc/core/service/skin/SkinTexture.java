package br.com.wildmc.core.service.skin;

import java.util.Objects;
import org.bukkit.configuration.ConfigurationSection;

public final class SkinTexture {
  public final String value;
  public final String signature;

  public SkinTexture(String value, String signature) {
    if (value == null || value.isEmpty()) throw new IllegalArgumentException("Textura vazia.");
    this.value = value;
    this.signature = signature;
  }

  static SkinTexture read(ConfigurationSection data, String path) {
    String prefix = path.isEmpty() ? "" : path + ".";
    String value = data.getString(prefix + "value");
    String signature = data.getString(prefix + "signature");
    return value == null || value.isEmpty() || signature == null || signature.isEmpty()
        ? null
        : new SkinTexture(value, signature);
  }

  static void write(ConfigurationSection data, String path, SkinTexture texture) {
    String prefix = path.isEmpty() ? "" : path + ".";
    data.set(prefix + "value", texture == null ? null : texture.value);
    data.set(prefix + "signature", texture == null ? null : texture.signature);
  }

  public boolean signed() {
    return signature != null && !signature.isEmpty();
  }

  @Override
  public boolean equals(Object other) {
    if (!(other instanceof SkinTexture)) return false;
    SkinTexture texture = (SkinTexture) other;
    return value.equals(texture.value) && Objects.equals(signature, texture.signature);
  }

  @Override
  public int hashCode() {
    return Objects.hash(value, signature);
  }
}
