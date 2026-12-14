package com.h8.irda;
import java.util.*;
import java.io.*;
final class C2Settings {
 static final class Tube {
  final char name; final int denomination,min,max; final String record;
  Tube(char n,int d,int lo,int hi,String r){name=n;denomination=d;min=lo;max=hi;record=r;}
 }
 static String[] find(byte[] data,String... ids){if(data!=null)for(String line:Eva.text(data).split("\\r\\n|\\r|\\n")){String[] r=line.split("\\*",-1);for(String id:ids)if(r[0].equals(id))return r;}return new String[0];}
 static String get(String[] a,int i){return i<a.length&&!a[i].isEmpty()?a[i]:"";}
 static String currency(byte[] data){String code=get(find(data,"ID4","IC4"),2);return code.equals("1008")||code.equals("008")?"ALL":code.equals("1978")||code.equals("978")?"EUR":"Unknown ("+code+")";}
 static Tube[] tubes(byte[] data){Tube[] out=new Tube[6];if(data==null)return out;
  for(String line:Eva.text(data).split("\\r\\n|\\r|\\n")){String[] r=line.split("\\*",-1);if(r.length<6||!r[0].equals("MA5")||!r[2].matches("MinMax [A-F]"))continue;
   try{char ch=r[2].charAt(7);int d=Integer.parseInt(r[3]),lo=Integer.parseInt(r[4]),hi=Integer.parseInt(r[5]);if(d>0&&d<=10000&&lo>=0&&hi>=lo&&hi<=1000)out[ch-'A']=new Tube(ch,d,lo,hi,line);}catch(RuntimeException ignored){}
  }return out;
 }
 static String display(String value){return value.isEmpty()?"Not reported":value;}
 static String amount(byte[] data,String raw){if(raw.isEmpty())return "Not reported";try{int scale=Integer.parseInt(get(find(data,"ID4","IC4"),1));if(scale<0||scale>4)return raw+" (raw units)";return new java.math.BigDecimal(raw).movePointLeft(scale).toPlainString()+" "+currency(data);}catch(Exception ex){return raw+" (raw units)";}}
 static String inventory(byte[] data){return amount(data,get(find(data,"CA15"),1));}
 static String firmware(byte[] data){String[] am=find(data,"AM1"),id=find(data,"ID1","IC1");return "Audit module: "+display(get(am,2))+"\nAudit firmware: "+display(get(am,3))+"\nDevice model: "+display(get(id,2))+"\nDevice software identification (ID103): "+display(get(id,3))+"\nCoin changer firmware: Not separately identified\nCoin validator firmware: Not separately identified\nDisplay firmware: Not separately identified";}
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
