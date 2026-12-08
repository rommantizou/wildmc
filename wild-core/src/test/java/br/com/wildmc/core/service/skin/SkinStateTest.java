package br.com.wildmc.core.service.skin;

import static org.junit.Assert.*;

import java.util.Collections;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.Test;

public class SkinStateTest {
  private final SkinTexture initial = new SkinTexture("initial", "initial-signature");
  private final SkinTexture custom = new SkinTexture("custom", "custom-signature");
  private final SkinTexture original = new SkinTexture("original", "original-signature");

  @Test
  public void initialSkinIsNotACustomSelectionAndSurvivesRestore() {
    SkinState state = new SkinState(initial, null);
    assertNull(state.custom);
    assertEquals(initial, state.withCustom(custom).withCustom(null).effective(null));
  }

  @Test
  public void premiumRestoreUsesFreshOriginalInsteadOfPreviousCustomSkin() {
    SkinState state = new SkinState(null, custom);
    assertEquals(custom, state.effective(original));
    assertEquals(original, state.withCustom(null).effective(original));
    SkinTexture changedOriginal = new SkinTexture("new-original", "signature");
    assertEquals(changedOriginal, state.withCustom(null).effective(changedOriginal));
  }

  @Test
  public void legacyRandomSkinIsMigratedWithoutShowingRestoreButton() {
    YamlConfiguration row = new YamlConfiguration();
    row.set("value", initial.value);
    row.set("signature", initial.signature);
    row.set("initial-assigned", true);
    SkinState state = SkinState.read(row, Collections.singleton(initial)::contains);
    assertEquals(initial, state.initial);
    assertNull(state.custom);
  }

  @Test
  public void legacyCustomSkinIsKeptEvenWhenInitialFlagRemains() {
    YamlConfiguration row = new YamlConfiguration();
    row.set("value", custom.value);
    row.set("signature", custom.signature);
    row.set("initial-assigned", true);
    SkinState state = SkinState.read(row, Collections.singleton(initial)::contains);
    assertNull(state.initial);
    assertEquals(custom, state.custom);
  }

  @Test
  public void savedStatePreservesBothTexturesAcrossReconnectAndKeepsLegacyFields()
      throws Exception {
    YamlConfiguration row = new YamlConfiguration();
    row.set("other-setting", 42);
    new SkinState(initial, custom).write(row);
    YamlConfiguration restored = new YamlConfiguration();
    restored.loadFromString(row.saveToString());
    SkinState state = SkinState.read(restored, texture -> false);
    assertEquals(initial, state.initial);
    assertEquals(custom, state.custom);
    assertEquals(custom.value, restored.getString("value"));
    state.withCustom(null).write(restored);
    assertEquals(initial.value, restored.getString("value"));
    assertFalse(restored.contains("custom.value"));
    assertEquals(42, restored.getInt("other-setting"));
  }

  @Test
  public void restoringPremiumSkinDoesNotStoreAnOutdatedOriginalTexture() {
    YamlConfiguration row = new YamlConfiguration();
    new SkinState(null, custom).withCustom(null).write(row);
    SkinState state = SkinState.read(row, texture -> false);
    assertNull(state.initial);
    assertNull(state.custom);
    assertNull(row.get("value"));
    assertNull(row.get("signature"));
  }
}
