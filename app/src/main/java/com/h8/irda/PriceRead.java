package com.h8.irda;
final class PriceRead {
 final String raw;final int pc1,pc7,pa1,la1;final boolean nativeConfig;
 PriceRead(String raw,int p,int q,int a,int l,boolean n){this.raw=raw;pc1=p;pc7=q;pa1=a;la1=l;nativeConfig=n;}
 static PriceRead parse(byte[] data){return parse(data,true);}
 static PriceRead parse(byte[] data,boolean nativeConfig){String raw=Eva.text(data);int p=0,q=0,a=0,l=0;StringBuilder selected=new StringBuilder();for(String line:raw.split("\\r\\n|\\r|\\n")){if(line.startsWith("PC1*"))p++;if(line.startsWith("PC7*"))q++;if(line.startsWith("PA1*"))a++;if(line.startsWith("LA1*"))l++;if(line.matches("^(ID1|ID4|PA1|LA1|PC1|PC7)\\*.*"))selected.append(line).append('\n');}return new PriceRead(nativeConfig?raw:selected.toString(),p,q,a,l,nativeConfig);}
 String summary(){return (nativeConfig?"List 64":"List 2 fallback")+" · PC1: "+pc1+" · PC7: "+pc7+" · PA1: "+pa1+" · LA1: "+la1+" · native mapping pending";}
 static boolean mappingVerified(byte[] data){return false;}
}
