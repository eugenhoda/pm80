package com.h8.irda;

import org.junit.Test;
import java.io.IOException;
import java.util.Arrays;
import static org.junit.Assert.*;

public class HenriNativeTest {
    static byte[] hex(String s){String[] a=s.split(" ");byte[] b=new byte[a.length];for(int i=0;i<a.length;i++)b[i]=(byte)Integer.parseInt(a[i],16);return b;}
    static byte[] report(String s){byte[] b=new byte[64];Arrays.fill(b,(byte)255);byte[] v=hex(s);System.arraycopy(v,0,b,0,v.length);return b;}
    static final byte[] LIMITS=hex("00 00 10 08 00 05 00 00 00 00 00 00 00 03 03 01 03 03 00 28 28 46 41 41 46 00 00 00 00 00 00 00 50 00 00 05 00 00 50 00 00 00 00 00 00 00");
    @Test public void originalReadFrame3125()throws Exception{
        byte[] f=HenriNative.frame(12,235,new byte[]{2,0});
        assertArrayEquals(hex("3f cc 0c 02 01 eb 02 00 04"),Arrays.copyOf(f,9));
        for(int i=9;i<63;i++)assertEquals(0xda,f[i]&255);
        assertEquals(0xc8,f[63]&255);
    }
    @Test public void originalReadReply3128()throws Exception{
        byte[] r=report("37 ca 01 30 0c 00 02 00 00 00 10 08 00 05 00 00 00 00 00 00 00 03 03 01 03 03 00 28 28 46 41 41 46 00 00 00 00 00 00 00 50 00 00 05 00 00 50 00 00 00 00 00 00 00 94 01");
        byte[] d=HenriNative.response(r,12);
        assertArrayEquals(LIMITS,Arrays.copyOfRange(d,2,d.length));
        r[22]^=1;try{HenriNative.response(r,12);fail("Accepted corrupt response");}catch(IOException expected){}
    }
    @Test public void originalWriteAck2456()throws Exception{
        assertEquals(0,HenriNative.response(report("07 ca 01 00 0c 00 f3 d1"),12).length);
    }
    @Test public void modifyOnlyLimitsAndFloat()throws Exception{
        byte[] b=HenriNative.editLimits(LIMITS,new int[]{35,40,70,65,65,70},new int[]{20,0,0,0,0,0});
        for(int i=0;i<b.length;i++)if(i!=19&&i!=25)assertEquals(LIMITS[i],b[i]);
        assertEquals(35,b[19]);assertEquals(20,b[25]);assertEquals(40,LIMITS[19]);
        byte[] f=HenriNative.frame(12,236,HenriNative.writeParameters(2,0,b));
        assertArrayEquals(hex("3f cc 0c 30 01 ec 02 00"),Arrays.copyOf(f,8));
    }
    @Test public void invalidLimitsRejected()throws Exception{
        try{HenriNative.editLimits(LIMITS,new int[]{1,40,70,65,65,70},new int[6]);fail("Below stock");}catch(IOException expected){}
        try{HenriNative.editLimits(LIMITS,new int[]{35,40,70,65,65,70},new int[]{36,0,0,0,0,0});fail("Above maximum");}catch(IOException expected){}
    }

    @Test public void nativeSellingBitsPreserveUnrelatedBytes()throws Exception{
        byte[] o=hex("a0 27 00 50 02 00 00 00 00 00 00 00 00 00 00 00 10 00 00 00 00 00");
        byte[] b=HenriNative.editSelling(o,HenriNative.PRICE_HOLDING|HenriNative.SECOND_BANK);
        assertEquals(0x0d,b[1]&255);
        for(int i=0;i<o.length;i++)if(i!=1)assertEquals(o[i],b[i]);
    }
    @Test public void native100AllTypeMask()throws Exception{
        byte[] ct=new byte[81];byte[] tuple=hex("85 8c 08 01 02");
        System.arraycopy(tuple,0,ct,1+4*5,5);System.arraycopy(tuple,0,ct,1+12*5,5);
        assertEquals(0x1010,HenriNative.channels100(ct));
        byte[] o=new byte[22];o[8]=1;o[9]=2;o[10]=0x55;
        byte[] b=HenriNative.edit100(o,ct,2);
        assertEquals(0x11,b[8]&255);assertEquals(0x12,b[9]&255);assertEquals(0x55,b[10]&255);
        assertArrayEquals(o,HenriNative.edit100(b,ct,1));
        assertEquals(100,HenriNative.coinAllValue(tuple,0));
    }
    @Test public void cassetteOnlyFromLivePreset()throws Exception{
        byte[] c=hex("85 8c 08 32 00 85 8c 08 01 02 85 8c 08 0a 00 85 8c 08 14 00 85 8c 08 14 00 85 8c 08 0a 00");
        byte[] p=new byte[240];System.arraycopy(c,0,p,30,30);
        HenriNative.Snapshot s=new HenriNative.Snapshot(new byte[9],"C2P",LIMITS,c,new byte[22],new byte[81],p);
        assertArrayEquals(c,HenriNative.cassettePreset(s,1));
        assertEquals("50 / 100 / 10 / 20 / 20 / 10",HenriNative.cassetteLabel(c));
        try{HenriNative.cassettePreset(s,0);fail("Empty preset");}catch(IOException expected){}
    }
}
