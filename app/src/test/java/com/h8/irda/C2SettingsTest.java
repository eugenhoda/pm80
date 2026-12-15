package com.h8.irda;
import org.junit.Test;
import static org.junit.Assert.*;
public class C2SettingsTest {
 @Test public void oldAuditModuleIdentification()throws Exception{
  byte[] b=("ID1*0**0***0*6*0\r\nID4*0*1008\r\nCA1*NRI00000000000100002*C2Pv0 1  455*1003*36224\r\nAM1*NRI*ARE Prem *9200458-10.02**0\r\nLA1*0*3*50*0*0\r\nLA1*1*3*60*0*0\r\n").getBytes(java.nio.charset.StandardCharsets.US_ASCII);
  assertEquals("NRI00000000000100002",C2Settings.paymentSerial(b));assertEquals("1003",C2Settings.changerRevision(b));assertEquals("0",C2Settings.machineNumber(b));
  assertEquals(1,PriceRead.parse(b,false).rows().size());
  try{PriceConfiguration.serial(b);fail("Zero ID1 must not authorize a write");}catch(java.io.IOException expected){}
 }
 @Test public void nativeDataNeverOverridesPrimary()throws Exception{
  byte[] a="ID1*0**0***0\r\nID4*0*1008\r\nCA1*TESTA*Changer*1003\r\n".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
  byte[] b="ID4*0*1008\r\nCA1*TESTA*Changer*1004\r\nLC1*0*3*50\r\nLC1*1*3*60\r\n".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
  assertTrue(C2Settings.sameDevice(a,b,"00000000","00000000"));assertFalse(C2Settings.sameDevice(a,"ID1*0".getBytes(),"00000000","00000000"));
  byte[] view=C2Settings.viewData(a,b);assertEquals("ALL",C2Settings.currency(view));assertEquals("1003",C2Settings.changerRevision(view));assertEquals(1,PriceRead.parse(view,false).rows().size());
  assertFalse(C2Settings.sameDevice(a,b,"12345678","87654321"));
  byte[] conflicting="ID4*2*1978\r\nLC1*0*3*50\r\n".getBytes(java.nio.charset.StandardCharsets.US_ASCII);assertEquals(0,PriceRead.parse(C2Settings.viewData(a,conflicting),false).la1);
 }
 @Test public void ca15SixTubeCountsReconcile()throws Exception{
  byte[] b=("ID4*0*1008\r\nCA15*2090*1*19*18*18*3*3*18\r\nMA5*2*MinMax A*50*0*21\r\nMA5*3*MinMax B*20*0*20\r\nMA5*4*MinMax C*20*0*20\r\nMA5*5*MinMax D*10*0*9\r\nMA5*6*MinMax E*10*0*9\r\nMA5*7*MinMax F*20*0*20\r\n").getBytes(java.nio.charset.StandardCharsets.US_ASCII);
  assertArrayEquals(new int[]{19,18,18,3,3,18},C2Settings.currentTubeCounts(b));assertNull(C2Settings.currentTubeCounts(new String(b,java.nio.charset.StandardCharsets.US_ASCII).replace("2090","2091").getBytes(java.nio.charset.StandardCharsets.US_ASCII)));
 }
 @Test public void tubeReadAndAllocation()throws Exception{
  byte[] b="ID4*0*1008\r\nMA5*2*MinMax A*50*33*40\r\n".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
  assertEquals("ALL",C2Settings.currency(b));assertEquals(40,C2Settings.tubes(b)[0].max);
  int[] d={50,20,100,10,10,20}, c={40,65,40,70,70,65};int[] n=C2Settings.allocate(9999,d,c);
  assertEquals(9990,C2Settings.total(d,n));for(int i=0;i<6;i++)assertTrue(n[i]>=0&&n[i]<=c[i]);
 }

 @Test public void firmware482ReversedTubeFields(){
  byte[] a=("ID4*0*1008\r\nCA15*0*1*0*0*0*0*0*0\r\nMA5*2*MinMax A*50*255*0\r\nMA5*3*MinMax B*20*255*0\r\nMA5*4*MinMax C*20*255*0\r\nMA5*5*MinMax D*10*255*0\r\nMA5*6*MinMax E*10*255*0\r\nMA5*7*MinMax F*20*255*0\r\n").getBytes(java.nio.charset.StandardCharsets.US_ASCII);
  assertEquals(6,C2Settings.tubeCount(a));assertArrayEquals(new int[6],C2Settings.currentTubeCounts(a));assertEquals(-1L,C2Settings.tubeHighTotalRaw(a));assertFalse(C2Settings.tubes(a)[0].orderedRange());
 }
 @org.junit.Test public void clockFormatsAndReadback()throws Exception{
   java.time.LocalDateTime dt=java.time.LocalDateTime.of(2026,12,14,11,22,8);
   byte[] p=PriceConfiguration.buildDirect(java.util.Collections.emptyList());
   org.junit.Assert.assertTrue(Eva.text(PriceConfiguration.withClock(p,dt,false)).contains("IC5*261214*1122*08"));
   org.junit.Assert.assertTrue(Eva.text(PriceConfiguration.withClock(p,dt,true)).contains("IC5*261214*1122*08"));
   byte[] a="EA3*0*090123*1619\r\n".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
   org.junit.Assert.assertEquals(java.time.LocalDateTime.of(2009,1,23,16,19),C2Settings.reportedDateTime(a,false));
   org.junit.Assert.assertNull(C2Settings.reportedDateTime(a,true));
   org.junit.Assert.assertTrue(PriceConfiguration.verifyClock(a,dt).contains("date DIFFERS"));
 }
 @org.junit.Test public void missingBankSupplement()throws Exception{
   byte[] a="ID4*0*1008\r\nLA1*0*3*30\r\n".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
   byte[] b="ID4*0*1008\r\nLA1*0*3*99\r\nLA1*1*3*40\r\n".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
   PriceRead r=PriceRead.parse(C2Settings.viewData(a,b),false);
   org.junit.Assert.assertEquals(3,r.bankMask());
   org.junit.Assert.assertEquals(new java.math.BigDecimal("30"),r.rows().get(0).price);
   org.junit.Assert.assertEquals(new java.math.BigDecimal("40"),r.rows().get(0).keyPrice);
 }
}
