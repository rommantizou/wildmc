package br.com.wildmc.duels.gladiator;

/** Title frames sampled from the reference, and timing shared with the fireworks. */
public final class VictoryPresentation {
  public static final int BURSTS=6,INTERVAL=20,DETONATION_DELAY=7;
  // Full Minecraft 1.8 audio files: launch 1.625 s; blast 1.000 s.
  private static final int LAUNCH_AUDIO_TICKS=33,BLAST_AUDIO_TICKS=20;
  private static final int[] TICKS={0,1,2,3,4,5,6,7,28,32,33,37,41,43,49,50,51,52,53,54,55,56,92,93,94,95,97,98,99,103};
  private static final String[] COLORS={
    "feeeeee","6feeeee","66feeee","666feee","6666fee","66666fe","666666f","6666666",
    "fffffff","6666666","fffffff","6666666","fffffff","6666666",
    "f666666","ef66666","eef6666","eeef666","eeeef66","eeeeef6","eeeeeef","eeeeeee",
    "eeeeeef","eeeeef6","eeeef66","eeef666","eef6666","ef66666","f666666","6666666"
  };
  private VictoryPresentation() {}
  public static int durationTicks() {
    return (BURSTS-1)*INTERVAL+Math.max(LAUNCH_AUDIO_TICKS,DETONATION_DELAY+1+BLAST_AUDIO_TICKS);
  }
  public static String title(int elapsedTicks) {
    int tick=Math.floorMod(elapsedTicks,104),index=0;
    while(index+1<TICKS.length&&TICKS[index+1]<=tick)index++;
    String text="VITÓRIA",colors=COLORS[index];StringBuilder title=new StringBuilder();
    for(int i=0;i<text.length();i++)title.append('§').append(colors.charAt(i)).append("§l").append(text.charAt(i));
    return title.toString();
  }
}
