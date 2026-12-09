package br.com.wildmc.duels.service;

import br.com.wildmc.core.service.data.PlayerDataService;
import br.com.wildmc.duels.model.DuelsHistory;
import br.com.wildmc.duels.model.DuelsMode;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public final class DuelsActivity {
  private final PlayerDataService data;

  public DuelsActivity(PlayerDataService data) {
    this.data = data;
  }

  public CompletableFuture<Void> started(UUID player, DuelsMode mode) {
    Objects.requireNonNull(player, "Jogador obrigatório.");
    Objects.requireNonNull(mode, "Modalidade obrigatória.");
    return data.update(player, "profile", profile -> DuelsHistory.record(profile, mode));
  }
}
