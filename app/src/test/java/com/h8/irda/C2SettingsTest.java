package com.h8.irda;
import org.junit.Test;
import static org.junit.Assert.*;
public class C2SettingsTest {
 @Test public void oldAuditModuleIdentification()throws Exception{
  byte[] b=("ID1*0**0***0*6*0\r\nID4*0*1008\r\nCA1*NRI10289650000100002*C2Pv0 1  455*1003*36224\r\nAM1*NRI*ARE Prem *9200458-10.02**0\r\nLA1*0*3*50*0*0\r\nLA1*1*3*60*0*0\r\n").getBytes(java.nio.charset.StandardCharsets.US_ASCII);
  assertEquals("NRI10289650000100002",C2Settings.paymentSerial(b));assertEquals("1003",C2Settings.changerRevision(b));assertEquals("0",C2Settings.machineNumber(b));
  assertEquals(1,PriceRead.parse(b,false).rows().size());
  try{PriceConfiguration.serial(b);fail("Zero ID1 must not authorize a write");}catch(java.io.IOException expected){}
 }
 @Test public void tubeReadAndAllocation()throws Exception{
  byte[] b="ID4*0*1008\r\nMA5*2*MinMax A*50*33*40\r\n".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
  assertEquals("ALL",C2Settings.currency(b));assertEquals(40,C2Settings.tubes(b)[0].max);
  int[] d={50,20,100,10,10,20}, c={40,65,40,70,70,65};int[] n=C2Settings.allocate(9999,d,c);
  assertEquals(9990,C2Settings.total(d,n));for(int i=0;i<6;i++)assertTrue(n[i]>=0&&n[i]<=c[i]);
 }
}
