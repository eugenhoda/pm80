package com.h8.irda;
final class PriceRead {
 final String raw;final int pc1,pc7;
 PriceRead(String raw,int p,int q){this.raw=raw;pc1=p;pc7=q;}
 static PriceRead parse(byte[] data){String raw=Eva.text(data);int p=0,q=0;for(String line:raw.split("\\r\\n|\\r|\\n")){if(line.startsWith("PC1*"))p++;if(line.startsWith("PC7*"))q++;}return new PriceRead(raw,p,q);}
 String summary(){return "List 64 · PC1: "+pc1+" · PC7: "+pc7+" · native mapping pending";}
 // Discovery build: no automatic assumption about the payment bank or price scale.
 static boolean mappingVerified(byte[] data){return false;}
}
