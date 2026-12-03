package com.h8.irda;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.math.BigDecimal;
import java.util.*;
final class PriceConfiguration {
 static byte[] build(List<PricePlan.Row> rows,byte[] audit)throws IOException{
  Map<Integer,String> ids=new HashMap<>();int decimals=-1;String asset="";
  for(String line:Eva.text(audit).split("\\r\\n|\\r|\\n")){
   String[] r=line.split("\\*",-1);
   if(r[0].equals("ID4")&&r.length>1&&r[1].matches("[0-4]"))decimals=Integer.parseInt(r[1]);
   if(r[0].equals("ID1")&&r.length>6)asset=r[6];
   if(r[0].equals("PA1")&&r.length>2&&r[1].matches("[0-9]{1,3}")){
    int n=Integer.parseInt(r[1]);String previous=ids.put(n,r[1]);if(previous!=null&&!previous.equals(r[1]))throw new IOException("Ambiguous selection "+n);
   }
  }
  if(decimals<0)throw new IOException("ID4 decimal position missing; cannot safely convert prices");
  if(!asset.matches("[A-Za-z0-9 ._-]{1,30}"))throw new IOException("ID1 asset identifier missing; configuration target not verified");
  StringBuilder body=new StringBuilder("ST*001*0001\r\nIC1******"+asset+"\r\n");int count=2;
  for(PricePlan.Row r:rows){
   if(r.price!=null){append(body,ids,r.cash,r.price,decimals);count++;}
   if(r.keyPrice!=null){append(body,ids,r.key,r.keyPrice,decimals);count++;}
  }
  byte[] data=body.toString().getBytes(StandardCharsets.US_ASCII);
  return ("DXS*H8IRDA0001*VA*V0/6*1\r\n"+body+String.format(Locale.ROOT,"G85*%04X\r\nSE*%d*0001\r\nDXE*1*1\r\n",Ddcmp.crc(data,0,data.length),count+2)).getBytes(StandardCharsets.US_ASCII);
 }
 static void append(StringBuilder s,Map<Integer,String> ids,int n,BigDecimal p,int decimals)throws IOException{
  if(!ids.containsKey(n))throw new IOException("Selection absent in current audit: "+n);
  try{s.append("PC1*").append(ids.get(n)).append('*').append(p.movePointRight(decimals).toBigIntegerExact()).append("\r\n");}catch(ArithmeticException ex){throw new IOException("Price precision exceeds device scale: "+n);}
 }
 static void verify(List<PricePlan.Row> rows,byte[] audit)throws IOException{
  Map<Integer,BigDecimal> found=new HashMap<>();int decimals=-1;
  for(String l:Eva.text(audit).split("\\r\\n|\\r|\\n")){
   String[] r=l.split("\\*",-1);
   if(r[0].equals("ID4")&&r.length>1&&r[1].matches("[0-4]"))decimals=Integer.parseInt(r[1]);
   if(r[0].equals("PA1")&&r.length>2&&r[1].matches("[0-9]{1,3}")&&r[2].matches("[0-9]+")){int n=Integer.parseInt(r[1]);BigDecimal v=new BigDecimal(r[2]);BigDecimal old=found.put(n,v);if(old!=null&&old.compareTo(v)!=0)throw new IOException("Ambiguous readback: "+n);}
  }
  if(decimals<0)throw new IOException("Readback scale missing");
  for(PricePlan.Row r:rows){check(found,r.cash,r.price,decimals);check(found,r.key,r.keyPrice,decimals);}
 }
 static void check(Map<Integer,BigDecimal> found,int n,BigDecimal wanted,int scale)throws IOException{if(wanted!=null&&(found.get(n)==null||found.get(n).movePointLeft(scale).compareTo(wanted)!=0))throw new IOException("Readback mismatch: "+n);}
}
