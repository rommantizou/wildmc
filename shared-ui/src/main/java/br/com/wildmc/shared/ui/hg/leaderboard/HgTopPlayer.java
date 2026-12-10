package br.com.wildmc.shared.ui.hg.leaderboard;

import br.com.wildmc.core.service.skin.SkinTexture;
import java.util.UUID;

public final class HgTopPlayer {
  public final UUID id;
  public final String name;
  public final long xp;
  public final SkinTexture skin;

  HgTopPlayer(UUID id, String name, long xp, SkinTexture skin) {
    this.id = id;
    this.name = name;
    this.xp = xp;
    this.skin = skin;
  }
}
