package br.com.wildmc.duels.gladiator;

/** Expand an arena until every face has an empty layer, preserving connected geometry. */
final class ArenaBounds {
  interface Blocks { boolean occupied(int x,int y,int z); }
  static int[] expand(int[] original,Blocks blocks) {
    int[] b=original.clone();
    for(int step=0;step<256;step++) {
      ArenaMap.volume(b[3]-b[0]+1,b[4]-b[1]+1,b[5]-b[2]+1);
      boolean[] grow=new boolean[6];boolean changed=false;
      for(int face=0;face<6;face++) {
        int axis=face%3,at=b[face];
        int first=(axis+1)%3,second=(axis+2)%3;
        search: for(int distance=0;distance<=8;distance++)for(int a=b[first];a<=b[first+3];a++)for(int c=b[second];c<=b[second+3];c++) {
          int[] pos=new int[3];pos[axis]=at+(face<3?-distance:distance);pos[first]=a;pos[second]=c;
          if(pos[1]>=0&&pos[1]<=255&&blocks.occupied(pos[0],pos[1],pos[2])){grow[face]=true;break search;}
        }
      }
      for(int face=0;face<6;face++)if(grow[face]) {
        if((face==1&&b[1]==0)||(face==4&&b[4]==255))continue;
        b[face]+=face<3?-1:1;changed=true;
      }
      if(!changed)return b;
    }
    throw new IllegalArgumentException("Não foi possível encontrar as bordas da arena. Verifique se o mapa está isolado no void.");
  }
}
