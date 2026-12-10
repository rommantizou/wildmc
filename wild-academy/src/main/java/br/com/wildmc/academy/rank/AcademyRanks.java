package br.com.wildmc.academy.rank;

import br.com.wildmc.academy.WildAcademy;
import br.com.wildmc.core.service.rank.RankRepository;
import br.com.wildmc.shared.ui.rank.ModeRanks;

public final class AcademyRanks extends ModeRanks {
  public AcademyRanks(WildAcademy plugin) {
    super(plugin, RankRepository.Mode.ACADEMY);
  }
}