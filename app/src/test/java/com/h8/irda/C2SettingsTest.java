package com.h8.irda;
import org.junit.Test;
import static org.junit.Assert.*;
public class C2SettingsTest {
 @Test public void tubeReadAndAllocation()throws Exception{
  byte[] b="ID4*0*1008\r\nMA5*2*MinMax A*50*33*40\r\n".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
  assertEquals("ALL",C2Settings.currency(b));assertEquals(40,C2Settings.tubes(b)[0].max);
  int[] d={50,20,100,10,10,20}, c={40,65,40,70,70,65};int[] n=C2Settings.allocate(9999,d,c);
  assertEquals(9990,C2Settings.total(d,n));for(int i=0;i<6;i++)assertTrue(n[i]>=0&&n[i]<=c[i]);
 }
}
