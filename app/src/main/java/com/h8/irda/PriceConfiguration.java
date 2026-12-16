package com.h8.irda;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.math.BigDecimal;
import java.util.*;
final class PriceConfiguration {
 static byte[] build(List<PricePlan.Row> rows,byte[] audit)throws IOException{
  Map<Integer,String> ids=new HashMap<>();int decimals=-1;
  for(String line:Eva.text(audit).split("\\r\\n|\\r|\\n")){
   String[] r=line.split("\\*",-1);
   if(r[0].equals("ID4")&&r.length>1&&r[1].matches("[0-4]"))decimals=Integer.parseInt(r[1]);
   if(r[0].equals("PA1")&&r.length>2&&r[1].matches("[0-9]{1,3}")){
    int n=Integer.parseInt(r[1]);String previous=ids.put(n,r[1]);if(previous!=null)throw new IOException("Ambiguous selection "+n);
   }
  }
  if(decimals<0)throw new IOException("ID4 decimal position missing; cannot safely convert prices");
  StringBuilder body=new StringBuilder("ST*001*0001\r\n");int count=1;
  for(PricePlan.Row r:rows){
   if(r.price!=null){append(body,ids,r.cash,r.price,decimals);count++;}
   if(r.keyPrice!=null){append(body,ids,r.key,r.keyPrice,decimals);count++;}
  }
  byte[] data=body.toString().getBytes(StandardCharsets.US_ASCII);
  return ("DXS*H8IRDA0001*VA*V0/6*1\r\n"+body+String.format(Locale.ROOT,"G85*%04X\r\nSE*%d*0001\r\nDXE*1*1\r\n",Ddcmp.crc(data,0,data.length),count+2)).getBytes(StandardCharsets.US_ASCII);
 }
 static void append(StringBuilder s,Map<Integer,String> ids,int n,BigDecimal p,int decimals)throws IOException{
  if(!ids.containsKey(n))throw new IOException("Selection absent in current audit: "+n);
  try{String raw=p.movePointRight(decimals).toBigIntegerExact().toString();if(!raw.matches("[0-9]{1,8}"))throw new IOException("PC102 exceeds eight digits: "+n);s.append("PC1*").append(ids.get(n)).append('*').append(raw).append("\r\n");}catch(ArithmeticException ex){throw new IOException("Price precision exceeds device scale: "+n);}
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
 static Map<Integer,BigDecimal> bankValues(byte[] data)throws IOException{
    Map<Integer,BigDecimal> map=new TreeMap<>();
    for(PricePlan.Row r:PriceRead.parse(data,false).rows()){if(r.price!=null)map.put(r.cash,r.price);if(r.keyPrice!=null)map.put(r.key,r.keyPrice);}
    return map;
 }
 static List<PricePlan.Row> changes(List<PricePlan.Row> rows,byte[] baseline)throws IOException{
    Map<Integer,BigDecimal> old=bankValues(baseline);List<PricePlan.Row> out=new ArrayList<>();
    for(PricePlan.Row r:rows){BigDecimal c=changed(old,r.cash,r.price),k=changed(old,r.key,r.keyPrice);if(c!=null||k!=null)out.add(new PricePlan.Row(r.cash,r.key,c,k));}
    return out;
 }
 static BigDecimal changed(Map<Integer,BigDecimal> old,int n,BigDecimal wanted)throws IOException{
    if(wanted==null)return null;if(!old.containsKey(n))throw new IOException("Selection not reported: "+n);return old.get(n).compareTo(wanted)==0?null:wanted;
 }
 static String identity(byte[] data)throws IOException{
    for(String l:Eva.text(data).split("\\r\\n|\\r|\\n"))if(l.startsWith("ID1*"))return l;
    throw new IOException("Device ID missing");
 }
 static String serial(byte[] data)throws IOException{
    String[] fields=identity(data).split("\\*",-1);
    if(fields.length<2||!fields[1].matches("[A-Za-z0-9]{1,8}")||fields[1].matches("0+"))throw new IOException("Unsupported device serial; cannot confirm write target");
    return fields[1];
 }
 static byte[] buildBanks(List<PricePlan.Row> rows,byte[] baseline)throws IOException{
    identity(baseline);int scale=-1;Map<Integer,String> ids=new HashMap<>();
    for(String l:Eva.text(baseline).split("\\r\\n|\\r|\\n")){String[] r=l.split("\\*",-1);
       if(r[0].equals("ID4")&&r.length>1&&r[1].matches("[0-4]"))scale=Integer.parseInt(r[1]);
       if(r[0].equals("LA1")&&r.length>3&&r[1].matches("[01]")&&r[2].matches("[0-9]{1,3}"))ids.put(Integer.parseInt(r[2])+100*Integer.parseInt(r[1]),r[2]);
    }
    if(scale<0)throw new IOException("Price scale missing");
    StringBuilder body=new StringBuilder("ST*001*0001\r\n");int count=1;
    boolean flat=PriceRead.parse(baseline,false).flat200();
     for(PricePlan.Row r:rows){if(r.price!=null){bank(body,ids,r.cash,0,r.price,scale);count++;}if(r.keyPrice!=null){bank(body,ids,r.key,flat?0:1,r.keyPrice,scale);count++;}}
    byte[] bytes=body.toString().getBytes(StandardCharsets.US_ASCII);
    return ("DXS*H8IRDA0001*VA*V0/6*1\r\n"+body+String.format(Locale.ROOT,"G85*%04X\r\nSE*%d*0001\r\nDXE*1*1\r\n",Ddcmp.crc(bytes,0,bytes.length),count+2)).getBytes(StandardCharsets.US_ASCII);
 }
 static void bank(StringBuilder b,Map<Integer,String> ids,int n,int list,BigDecimal price,int scale)throws IOException{
    if(!ids.containsKey(n))throw new IOException("Missing native selection "+n);
    String raw;try{raw=price.movePointRight(scale).toBigIntegerExact().toString();}catch(ArithmeticException e){throw new IOException("Price precision "+n);}
    if(!raw.matches("[0-9]{1,8}"))throw new IOException("Invalid price "+n);
    b.append("LC1*").append(list).append('*').append(ids.get(n)).append('*').append(raw).append("\r\n");
 }
 static byte[] buildDirect(List<PricePlan.Row> rows)throws IOException{
    Map<Integer,String> ids=new HashMap<>();for(int n=1;n<=100;n++){ids.put(n,Integer.toString(n));ids.put(n+100,Integer.toString(n));}
    StringBuilder body=new StringBuilder("ST*001*0001\r\n");int count=1;
    for(PricePlan.Row r:rows){if(r.price!=null){bank(body,ids,r.cash,0,r.price,0);count++;}if(r.keyPrice!=null){bank(body,ids,r.key,1,r.keyPrice,0);count++;}}
    byte[] bytes=body.toString().getBytes(StandardCharsets.US_ASCII);
    return ("DXS*H8IRDA0001*VA*V0/6*1\r\n"+body+String.format(Locale.ROOT,"G85*%04X\r\nSE*%d*0001\r\nDXE*1*1\r\n",Ddcmp.crc(bytes,0,bytes.length),count+2)).getBytes(StandardCharsets.US_ASCII);
 }
 static byte[] buildDirectForDevice(List<PricePlan.Row> rows,byte[] before)throws IOException{
     if(before==null||!"0".equals(C2Settings.get(C2Settings.find(before,"ID4"),1)))throw new IOException("Direct prices require device scale 0");
     PriceRead read=PriceRead.parse(before,false);boolean flat=read.flat200(),dual=(read.bankMask()&2)!=0;
     if(!flat&&!dual){for(PricePlan.Row r:rows)if(r.keyPrice!=null)throw new IOException("Second price range not reported; read configured C2 first");}
     if(!flat)return buildDirect(rows);
     Map<Integer,String> ids=new HashMap<>();for(int n=1;n<=200;n++)ids.put(n,Integer.toString(n));
     StringBuilder body=new StringBuilder("ST*001*0001\r\n");int count=1;
     for(PricePlan.Row r:rows){if(r.price!=null){bank(body,ids,r.cash,0,r.price,0);count++;}if(r.keyPrice!=null){bank(body,ids,r.key,0,r.keyPrice,0);count++;}}
     byte[] b=body.toString().getBytes(StandardCharsets.US_ASCII);
     return ("DXS*H8IRDA0001*VA*V0/6*1\r\n"+body+String.format(Locale.ROOT,"G85*%04X\r\nSE*%d*0001\r\nDXE*1*1\r\n",Ddcmp.crc(b,0,b.length),count+2)).getBytes(StandardCharsets.US_ASCII);
 }
 static byte[] withAsset(byte[] payload,String machineSerial,String asset)throws IOException{
    if(asset==null||!asset.matches("[0-9]{1,10}"))throw new IOException("Machine number must be 1–10 digits");
    if(machineSerial==null||!machineSerial.matches("[A-Za-z0-9 _.-]{1,20}"))throw new IOException("Existing ID101 not available; read the target C2");
    String text=new String(payload,StandardCharsets.US_ASCII);int st=text.indexOf("ST*001*0001\r\n"),end=text.indexOf("G85*",st);
    if(st<0||end<0)throw new IOException("Invalid configuration envelope");
    String body=text.substring(st,end)+"IC1*"+machineSerial+"*****"+asset+"\r\n";byte[] bytes=body.getBytes(StandardCharsets.US_ASCII);
    int count=body.split("\r\n").length;return (text.substring(0,st)+body+String.format(Locale.ROOT,"G85*%04X\r\nSE*%d*0001\r\nDXE*1*1\r\n",Ddcmp.crc(bytes,0,bytes.length),count+2)).getBytes(StandardCharsets.US_ASCII);
 }
 static byte[] withClock(byte[] payload,java.time.LocalDateTime time)throws IOException{return withClock(payload,time,false);}
 static byte[] withClock(byte[] payload,java.time.LocalDateTime time,boolean fullYear)throws IOException{
    String text=new String(payload,StandardCharsets.US_ASCII);
    int st=text.indexOf("ST*001*0001\r\n"),end=text.indexOf("G85*",st);
    if(st<0||end<0)throw new IOException("Invalid configuration envelope");
    String clock="IC5*"+time.format(java.time.format.DateTimeFormatter.ofPattern("yyMMdd*HHmm*ss",Locale.ROOT))+"\r\n";
    String body=text.substring(st,end)+clock;
    int count=body.split("\r\n").length;
    byte[] bytes=body.getBytes(StandardCharsets.US_ASCII);
    return (text.substring(0,st)+body+String.format(Locale.ROOT,"G85*%04X\r\nSE*%d*0001\r\nDXE*1*1\r\n",Ddcmp.crc(bytes,0,bytes.length),count+2)).getBytes(StandardCharsets.US_ASCII);
 }
 static boolean clockNear(byte[] data,java.time.LocalDateTime sent){
    java.time.LocalDateTime observed=C2Settings.reportedDateTime(data,true);if(observed==null)observed=C2Settings.reportedDateTime(data,false);
    return observed!=null&&Math.abs(java.time.Duration.between(observed,sent).getSeconds())<=120;
 }
 static String verifyClock(byte[] data,java.time.LocalDateTime sent){
    for(String l:Eva.text(data).split("\\r\\n|\\r|\\n")){
       if(!l.startsWith("ID5*"))continue;
       try{
          String[] r=l.split("\\*",-1);String date=r[1],time=r[2];
          if(date.length()==6)date="20"+date;
          if(time.length()==4)time+=r.length>3&&r[3].matches("[0-9]{1,2}")?String.format(Locale.ROOT,"%02d",Integer.parseInt(r[3])):"00";
          java.time.LocalDateTime actual=java.time.LocalDateTime.parse(date+time,java.time.format.DateTimeFormatter.ofPattern("uuuuMMddHHmmss",Locale.ROOT));
          long delta=Math.abs(java.time.Duration.between(actual,sent).getSeconds());
          return delta<=120?"Clock verified (ID5): "+actual:"Clock mismatch (ID5): "+actual+" · expected near "+sent;
       }catch(Exception ex){return "Clock not verified: invalid ID5";}
    }
    java.time.LocalDateTime observed=C2Settings.reportedDateTime(data,false);if(observed==null)return "Clock not verified: ID5 and usable EA3 absent";
    boolean dateOk=observed.toLocalDate().equals(sent.toLocalDate());long delta=Math.abs(java.time.Duration.between(sent.toLocalTime(),observed.toLocalTime()).getSeconds());delta=Math.min(delta,86400-delta);return "Clock not independently verified: ID5 absent. EA3 date "+(dateOk?"matches":"DIFFERS")+"; time "+(delta<=120?"matches":"DIFFERS")+" ("+observed+"; requested "+sent+")";
 }
 static byte[] normalizeNative(byte[] data){
    StringBuilder s=new StringBuilder();
    for(String line:Eva.text(data).split("\\r\\n|\\r|\\n")){
        if(line.startsWith("LC1*"))line="LA1"+line.substring(3);
        else if(line.startsWith("IC4*"))line="ID4"+line.substring(3);
        else if(line.startsWith("IC1*"))line="ID1"+line.substring(3);
        s.append(line).append("\r\n");
    }
    return s.toString().getBytes(StandardCharsets.US_ASCII);
 }
 static String nativeReport(byte[] data){
    StringBuilder out=new StringBuilder("Native configuration · List 64\n");
    for(String line:Eva.text(data).split("\\r\\n|\\r|\\n")){
        if(line.matches("^(IC|ID|LC|PC|CC|CA15\\*|CA17\\*)[A-Z0-9*].*"))out.append(line).append('\n');
    }
    if(out.toString().equals("Native configuration · List 64\n"))out.append("No recognized configuration fields were returned.");
    return out.toString();
 }
 static String deviceReport(byte[] data){
    StringBuilder info=new StringBuilder(),tubes=new StringBuilder();
    for(String l:Eva.text(data).split("\\r\\n|\\r|\\n")){
        if(l.matches("^(ID1|ID2|ID4|ID5|ID7)\\*.*"))info.append(l).append('\n');
        if(l.matches("^(CA15|CA17)\\*.*"))tubes.append(l).append('\n');
    }
    return "DEVICE / CLOCK\n"+(info.length()==0?"Not reported\n":info.toString())+"\nCOIN TUBES · native audit records\n"+(tubes.length()==0?"Not reported":tubes.toString());
 }
 static List<PricePlan.Row> requestedChanges(List<PricePlan.Row> entries,byte[] data){
   Map<Integer,BigDecimal> old;try{old=data==null?Collections.emptyMap():bankValues(data);}catch(Exception ex){old=Collections.emptyMap();}
   List<PricePlan.Row> result=new ArrayList<>();for(PricePlan.Row r:entries){BigDecimal a=r.price,b=r.keyPrice;if(a!=null&&old.containsKey(r.cash)&&a.compareTo(old.get(r.cash))==0)a=null;if(b!=null&&old.containsKey(r.key)&&b.compareTo(old.get(r.key))==0)b=null;if(a!=null||b!=null)result.add(new PricePlan.Row(r.cash,r.key,a,b));}return result;
 }
 static boolean baselineCovers(List<PricePlan.Row> entries,byte[] data){if(data==null)return false;try{Map<Integer,BigDecimal> old=bankValues(data);for(PricePlan.Row r:entries)if((r.price!=null&&!old.containsKey(r.cash))||(r.keyPrice!=null&&!old.containsKey(r.key)))return false;return true;}catch(Exception ex){return false;}}
 static final class Verification {int verified,missing,mismatch;final StringBuilder details=new StringBuilder();boolean complete(){return missing==0&&mismatch==0;}String report(){return "Prices: "+verified+" verified, "+missing+" not reported, "+mismatch+" different\n"+details;}}
 static Verification inspectPrices(List<PricePlan.Row> rows,byte[] after){
   Verification v=new Verification();Map<Integer,BigDecimal> actual;
   try{actual=bankValues(after);}catch(Exception ex){actual=Collections.emptyMap();v.details.append("Readback parser: ").append(ex.getMessage()).append('\n');}
   for(PricePlan.Row r:rows){inspectValue(v,actual,r.cash,r.price);inspectValue(v,actual,r.key,r.keyPrice);}return v;
 }
 static void inspectValue(Verification v,Map<Integer,BigDecimal> actual,int n,BigDecimal desired){
   if(desired==null)return;BigDecimal found=actual.get(n);if(found==null){v.missing++;v.details.append(n).append(": not reported; requested ").append(desired).append('\n');}else if(found.compareTo(desired)!=0){v.mismatch++;v.details.append(n).append(": expected ").append(desired).append(", reported ").append(found).append('\n');}else{v.verified++;v.details.append(n).append(": verified ").append(found).append('\n');}
 }
 static void verifyDirect(List<PricePlan.Row> rows,byte[] after)throws IOException{
    Map<Integer,BigDecimal> actual=bankValues(after);for(PricePlan.Row r:rows){check(actual,r.cash,r.price,0);check(actual,r.key,r.keyPrice,0);}
 }
 static void verifyBanks(List<PricePlan.Row> rows,byte[] before,byte[] after)throws IOException{
    if(!identity(before).equals(identity(after)))throw new IOException("Device identity changed");verifyBankValues(rows,before,after);
 }
 static void verifyBankValues(List<PricePlan.Row> rows,byte[] before,byte[] after)throws IOException{
    Map<Integer,BigDecimal> expected=bankValues(before),actual=bankValues(after);
    for(PricePlan.Row r:rows){if(r.price!=null)expected.put(r.cash,r.price);if(r.keyPrice!=null)expected.put(r.key,r.keyPrice);}
    for(Map.Entry<Integer,BigDecimal> x:expected.entrySet())if(!actual.containsKey(x.getKey())||actual.get(x.getKey()).compareTo(x.getValue())!=0)throw new IOException("Readback mismatch: "+x.getKey()+" expected="+x.getValue()+" actual="+actual.get(x.getKey()));
 }
 static void check(Map<Integer,BigDecimal> found,int n,BigDecimal wanted,int scale)throws IOException{if(wanted!=null&&(found.get(n)==null||found.get(n).movePointLeft(scale).compareTo(wanted)!=0))throw new IOException("Readback mismatch: "+n);}
}
