package com.h8.irda;
import org.junit.Test;
import static org.junit.Assert.*;
import java.io.IOException;
public class C2DiscoveryTest {
    @Test public void readAllowlist()throws Exception{
        C2Discovery.checkRequest(Ddcmp.frame(Ddcmp.who(),0,1,1,false));
        for(int list:new int[]{2,50,64})C2Discovery.checkRequest(Ddcmp.frame(Ddcmp.bytes(0x77,0xe2,0,list,1,0,0,0,0),0,1,1,false));
        C2Discovery.checkRequest(Ddcmp.frame(Ddcmp.bytes(0x77,0xff),0,1,1,false));
        for(int cmd:new int[]{0xe1,0xe3,0xe4,0xe5,0xe6})try{C2Discovery.checkRequest(Ddcmp.frame(Ddcmp.bytes(0x77,cmd),0,1,1,false));fail("Unsafe command accepted");}catch(IOException expected){}
        try{C2Discovery.checkRequest(Ddcmp.frame(Ddcmp.bytes(0x77,0xe2,0,1,1,0,0,0,0),0,1,1,false));fail("Resettable list accepted");}catch(IOException expected){}
    }
    @Test public void currenciesAndZeros(){assertEquals("ALL (Albanian lek)",C2Discovery.currency("1008"));assertEquals("EUR (euro)",C2Discovery.currency("1978"));assertEquals("0.00",C2Discovery.money("0",2));}
}
