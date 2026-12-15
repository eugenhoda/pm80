package com.h8.irda;
import java.util.*;
import java.math.BigDecimal;
import java.io.IOException;
final class PriceRead {
 final String raw;final int pc1,pc7,pa1,la1;final boolean nativeConfig;
 PriceRead(String raw,int p,int q,int a,int l,boolean n){this.raw=raw;pc1=p;pc7=q;pa1=a;la1=l;nativeConfig=n;}
 static PriceRead parse(byte[] data){return parse(data,true);}
 static PriceRead parse(byte[] data,boolean nativeConfig){String raw=Eva.text(data);int p=0,q=0,a=0,l=0;StringBuilder selected=new StringBuilder();for(String line:raw.split("\\r\\n|\\r|\\n")){if(line.startsWith("PC1*"))p++;if(line.startsWith("PC7*"))q++;if(line.startsWith("PA1*"))a++;if(line.startsWith("LA1*"))l++;if(line.matches("^(ID1|ID4|PA1|LA1|PC1|PC7)\\*.*"))selected.append(line).append('\n');}return new PriceRead(nativeConfig?raw:selected.toString(),p,q,a,l,nativeConfig);}
 String summary(){return (nativeConfig?"List 64":"List 2 fallback")+" · PC1: "+pc1+" · PC7: "+pc7+" · PA1: "+pa1+" · LA1: "+la1+" · native mapping pending";}
 java.util.List<PricePlan.Row> rows() throws IOException {
    int scale=-1;Map<Integer,BigDecimal> values=new TreeMap<>();
    for(String line:raw.split("\\r\\n|\\r|\\n")){
        String[] r=line.trim().split("\\*",-1);
        if(r[0].equals("ID4")&&r.length>1&&r[1].matches("[0-4]")){
            int s=Integer.parseInt(r[1]);if(scale>=0&&s!=scale)throw new IOException("Conflicting ID4 scales");scale=s;
        }
        if(!r[0].equals("LA1")||r.length<4||!r[1].matches("[01]")||!r[2].matches("[0-9]{1,3}")||!r[3].matches("[0-9]{1,8}"))continue;
        int n=Integer.parseInt(r[2]),bank=Integer.parseInt(r[1]);if(n<1||n>(bank==0?200:100))continue;
        int k=n+100*Integer.parseInt(r[1]);BigDecimal price=new BigDecimal(r[3]);
        BigDecimal previous=values.put(k,price);if(previous!=null&&previous.compareTo(price)!=0)throw new IOException("Conflicting LA1 price: "+k);
    }
    if(scale<0)throw new IOException("ID4 decimal scale missing");
    List<PricePlan.Row> result=new ArrayList<>();
    for(int n=1;n<=100;n++){
        BigDecimal c=values.get(n),k=values.get(n+100);
        if(c!=null||k!=null)result.add(new PricePlan.Row(n,n+100,c==null?null:c.movePointLeft(scale),k==null?null:k.movePointLeft(scale)));
    }
    if(result.isEmpty())throw new IOException("No supported LA1 price records");
    return result;
 }
 boolean flat200(){if((bankMask()&2)!=0)return false;for(String l:raw.split("\\r\\n|\\r|\\n")){String[] r=l.split("\\*",-1);if(r.length>=4&&r[0].equals("LA1")&&r[1].equals("0")&&r[2].matches("[0-9]{1,3}")&&r[3].matches("[0-9]{1,8}")){int n=Integer.parseInt(r[2]);if(n>100&&n<=200)return true;}}return false;}
 int bankMask(){int mask=0;for(String l:raw.split("\\r\\n|\\r|\\n")){String[] r=l.split("\\*",-1);if(r.length>=4&&r[0].equals("LA1")&&r[1].matches("[01]")&&r[2].matches("[0-9]{1,3}")&&r[3].matches("[0-9]{1,8}")){int n=Integer.parseInt(r[2]);if(n>=1&&n<=100)mask|=1<<Integer.parseInt(r[1]);}}return mask;}
 static boolean mappingVerified(byte[] data){return false;}
}
