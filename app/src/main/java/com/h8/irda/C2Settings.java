package com.h8.irda;
import java.util.*;
import java.io.*;
final class C2Settings {
 static final class Tube {
  final char name; final int denomination,min,max; final String record;
  boolean orderedRange(){return min<=max&&min!=255&&max!=255;}
  Tube(char n,int d,int lo,int hi,String r){name=n;denomination=d;min=lo;max=hi;record=r;}
 }
 static String[] find(byte[] data,String... ids){if(data!=null)for(String line:Eva.text(data).split("\\r\\n|\\r|\\n")){String[] r=line.split("\\*",-1);for(String id:ids)if(r[0].equals(id))return r;}return new String[0];}
 static String get(String[] a,int i){return i<a.length&&!a[i].isEmpty()?a[i]:"";}
 static String currency(byte[] data){String code=get(find(data,"ID4","IC4"),2);return code.equals("1008")||code.equals("008")?"ALL":code.equals("1978")||code.equals("978")?"EUR":"Unknown ("+code+")";}
 static Tube[] tubes(byte[] data){Tube[] out=new Tube[6];if(data==null)return out;
  for(String line:Eva.text(data).split("\\r\\n|\\r|\\n")){String[] r=line.split("\\*",-1);if(r.length<6||!r[0].equals("MA5")||!r[2].matches("MinMax [A-F]"))continue;
   try{char ch=r[2].charAt(7);int d=Integer.parseInt(r[3]),lo=Integer.parseInt(r[4]),hi=Integer.parseInt(r[5]);if(d>0&&d<=10000&&lo>=0&&lo<=1000&&hi>=0&&hi<=1000)out[ch-'A']=new Tube(ch,d,lo,hi,line);}catch(RuntimeException ignored){}
  }return out;
 }
 static String display(String value){return value.isEmpty()?"Not reported":value;}
 static String amount(byte[] data,String raw){if(raw.isEmpty())return "Not reported";try{int scale=Integer.parseInt(get(find(data,"ID4","IC4"),1));if(scale<0||scale>4)return raw+" (raw units)";return new java.math.BigDecimal(raw).movePointLeft(scale).toPlainString()+" "+currency(data);}catch(Exception ex){return raw+" (raw units)";}}
 static String inventory(byte[] data){return amount(data,get(find(data,"CA15"),1));}
 static boolean meaningful(String s){return s!=null&&!s.trim().isEmpty()&&!s.trim().matches("0+");}
 static boolean sameDevice(byte[] a,byte[] b,String wa,String wb){
  String x=get(find(a,"CA1"),1),y=get(find(b,"CA1"),1);
  if(meaningful(wa)&&meaningful(wb)&&!wa.replaceFirst("^0+","").equals(wb.replaceFirst("^0+","")))return false;
  if(meaningful(x)&&meaningful(y))return x.equals(y);
  return meaningful(wa)&&meaningful(wb)&&wa.replaceFirst("^0+","").equals(wb.replaceFirst("^0+",""));
 }
 // Only supplement record families absent from the primary capture; never overwrite
 // List 2 records, invent an identity, or use the combined view as a write baseline.
 static byte[] viewData(byte[] primary,byte[] extra){
  if(primary==null)return null;
  if(extra==null)return PriceConfiguration.normalizeNative(primary);
  byte[] p=PriceConfiguration.normalizeNative(primary),q=PriceConfiguration.normalizeNative(extra);
  String[] a4=find(p,"ID4"),b4=find(q,"ID4");boolean conflict=false;for(int i=1;i<=2;i++){String a=get(a4,i),b=get(b4,i);if(!a.isEmpty()&&!b.isEmpty()&&!a.equals(b))conflict=true;}
  StringBuilder out=new StringBuilder(Eva.text(p)).append("\r\n");Set<String> existing=new HashSet<>();
  Set<String> priceKeys=new HashSet<>();for(String l:Eva.text(p).split("\\r\\n|\\r|\\n")){String[] r=l.split("\\*",-1);existing.add(r[0]);if(r.length>=4&&r[0].equals("LA1"))priceKeys.add(r[1]+":"+r[2]);}
  for(String l:Eva.text(q).split("\\r\\n|\\r|\\n")){String[] r=l.split("\\*",-1);String k=r[0];if(k.equals("LA1")&&r.length>=4&&!conflict&&priceKeys.add(r[1]+":"+r[2])){out.append(l).append("\r\n");continue;}if(!k.equals("LA1")&&!existing.contains(k)&&(!conflict||!k.matches("CA15|CA17|MA[1-5]|MC[1-5]|LA1|PA1"))&&k.matches("ID[1-7]|CA1|CA15|CA17|AM1|MA[1-5]|MC[1-5]|LA1|PA1|CC1"))out.append(l).append("\r\n");}
  return out.toString().getBytes(java.nio.charset.StandardCharsets.ISO_8859_1);
 }
 static String coinSummary(byte[] data){
  if(data==null)return "Read C2 first";StringBuilder b=new StringBuilder();
  for(String l:Eva.text(data).split("\\r\\n|\\r|\\n")){String[] r=l.split("\\*",-1);
   if(r[0].equals("CA11"))b.append(amount(data,get(r,1))).append(": accepted ").append(display(get(r,2))).append(" · cashbox ").append(display(get(r,3))).append(" · tubes ").append(display(get(r,4))).append('\n');
  }
  return b.length()==0?"No coin acceptance counters reported.":b.toString();
 }
 // C2 CA15: total, flag, then six tube counters. Accept only if
 // the exact six denominations and counters reconcile to the monetary total.
 static int[] currentTubeCounts(byte[] data){
  String[] r=find(data,"CA15");Tube[] ts=tubes(data);if(r.length!=9)return null;
  int[] n=new int[6],v=new int[6];try{long expected=Long.parseLong(r[1]);for(int i=0;i<6;i++){if(ts[i]==null)return null;v[i]=ts[i].denomination;n[i]=Integer.parseInt(r[i+3]);if(n[i]<0||n[i]>1000)return null;}return total(v,n)==expected?n:null;}catch(Exception ex){return null;}
 }
 static String inventoryCounts(byte[] data){
  if(data==null)return "Not reported";StringBuilder b=new StringBuilder();int[] counts=currentTubeCounts(data);if(counts!=null){Tube[] ts=tubes(data);for(int i=0;i<6;i++)b.append("Tube ").append(ts[i].name).append(": ").append(counts[i]).append(" coins\n");return b.toString();}
  for(String l:Eva.text(data).split("\\r\\n|\\r|\\n")){String[] r=l.split("\\*",-1);if(r[0].equals("CA17"))b.append(amount(data,get(r,2))).append(" · ").append(display(get(r,3))).append(" coins (type ").append(get(r,1)).append(")\n");}
  return b.length()==0?"Current individual coin counts not reported":b.toString();
 }
 static String paymentSerial(byte[] data){return display(get(find(data,"CA1"),1));}
 static String machineNumber(byte[] data){return display(get(find(data,"ID1","IC1"),6));}
 static boolean machineNumberMatches(byte[] data,String requested){
  String reported=machineNumber(data);
  return requested!=null&&requested.matches("[0-9]{1,10}")&&reported.matches("[0-9]{1,20}")&&new java.math.BigInteger(requested).equals(new java.math.BigInteger(reported));
 }
 static String model(byte[] data){String s=get(find(data,"CA1"),2).trim();return s.isEmpty()?display(get(find(data,"ID1","IC1"),2)):s.replaceAll("\\s+"," ");}
 static String changerRevision(byte[] data){return display(get(find(data,"CA1"),3));}
 static String tubeSummary(byte[] data){StringBuilder b=new StringBuilder();int n=0;for(Tube t:tubes(data))if(t!=null){n++;b.append("Tube ").append(t.name).append(" · ").append(amount(data,""+t.denomination)).append(" · MA5 ").append(t.min).append(" / ").append(t.max).append('\n');}return n==0?"MA5 tube data not reported":b+"Reported tubes: "+n+"/6";}
 static long tubeHighTotalRaw(byte[] data){long total=0;for(Tube t:tubes(data)){if(t==null||!t.orderedRange())return -1;total+=(long)t.denomination*t.max;}return total;}
 static String tubeHighTotal(byte[] data){long n=tubeHighTotalRaw(data);return n<0?"Not reported":amount(data,""+n);}
 static java.time.LocalDateTime reportedDateTime(byte[] data,boolean system){
  String[] r=system?find(data,"ID5","IC5"):find(data,"EA3");int i=system?1:2;String d=get(r,i),v=get(r,i+1);
  try{if(d.matches("[0-9]{6}"))d="20"+d;if(!d.matches("[0-9]{8}"))return null;
  if(v.matches("[0-9]{4}"))v+=system&&get(r,i+2).matches("[0-9]{1,2}")?String.format(Locale.ROOT,"%02d",Integer.parseInt(get(r,i+2))):"00";
  if(!v.matches("[0-9]{6}"))return null;return java.time.LocalDateTime.parse(d+v,java.time.format.DateTimeFormatter.ofPattern("uuuuMMddHHmmss",Locale.ROOT).withResolverStyle(java.time.format.ResolverStyle.STRICT));}catch(Exception ex){return null;}
 }
 static String clockReport(byte[] data){java.time.LocalDateTime d=reportedDateTime(data,true);boolean system=d!=null;if(d==null)d=reportedDateTime(data,false);return d==null?"Device date/time not reported":(system?"System clock (ID5): ":"Reported interrogation (EA3): ")+d.format(java.time.format.DateTimeFormatter.ofPattern(system?"dd/MM/uuuu HH:mm:ss":"dd/MM/uuuu HH:mm",Locale.ROOT))+(system?"":" · live RTC not independently reported");}
 static String firmware(byte[] data){String[] am=find(data,"AM1");return "Coin changer: "+model(data)+"\nChanger software revision (CA103): "+changerRevision(data)+"\nAudit module: "+display(get(am,2))+"\nAudit firmware: "+display(get(am,3))+"\nCoin validator firmware: Not separately reported\nDisplay firmware: Not separately reported";}
 static int tubeCount(byte[] data){int n=0;for(Tube t:tubes(data))if(t!=null)n++;return n;}
 static long total(int[] den,int[] counts){long sum=0;for(int i=0;i<6;i++)sum+=(long)den[i]*counts[i];return sum;}
 // Bounded exact-sum dynamic programming, closest reachable value at or below target.
 static int[] allocate(int target,int[] den,int[] caps)throws IOException{
  if(target<0||target>100000||den.length!=6||caps.length!=6)throw new IOException("Target must be 0–100000");
  int limit=target;boolean[] reachable=new boolean[limit+1];reachable[0]=true;int[][] chosen=new int[6][limit+1];for(int[] a:chosen)Arrays.fill(a,-1);
  for(int i=0;i<6;i++){if(den[i]<=0||den[i]>10000||caps[i]<0||caps[i]>1000)throw new IOException("Invalid tube capacity");boolean[] next=new boolean[limit+1];
   for(int r=0;r<den[i]&&r<=limit;r++){int last=-1;for(int s=r;s<=limit;s+=den[i]){if(reachable[s])last=s;if(last>=0&&(s-last)/den[i]<=caps[i]){next[s]=true;chosen[i][s]=(s-last)/den[i];}}}reachable=next;
  }int sum=limit;while(sum>0&&!reachable[sum])sum--;int[] result=new int[6];for(int i=5;i>=0;i--){result[i]=chosen[i][sum];sum-=result[i]*den[i];}return result;
 }
}
