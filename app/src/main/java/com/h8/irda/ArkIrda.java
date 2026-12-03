package com.h8.irda;
import android.hardware.usb.*;
import java.io.*;
import java.util.function.Consumer;
/** ARK3116 vendor register transport, based on Linux ark3116 driver register layout. */
final class ArkIrda {
 private final UsbDeviceConnection c; private final Consumer<String> log; private UsbInterface iface; private UsbEndpoint in,out;
 ArkIrda(UsbDeviceConnection c,Consumer<String> l){this.c=c;log=l;}
 static boolean matches(UsbDevice d){return d.getVendorId()==0x18ec&&d.getProductId()==0x3118;}
 private void reg(int i,int v)throws IOException{if(c.controlTransfer(0x40,0xfe,v,i,null,0,1000)<0)throw new IOException("ARK register write failed: "+i);}
 private int get(int i)throws IOException{byte[] b=new byte[1];if(c.controlTransfer(0xc0,0xfe,0,i,b,1,1000)!=1)throw new IOException("ARK register read failed: "+i);return b[0]&255;}
 void open(UsbDevice d,int rate)throws IOException{for(int j=0;j<d.getInterfaceCount();j++){UsbInterface f=d.getInterface(j);UsbEndpoint a=null,b=null;for(int k=0;k<f.getEndpointCount();k++){UsbEndpoint e=f.getEndpoint(k);if(e.getType()!=UsbConstants.USB_ENDPOINT_XFER_BULK)continue;if(e.getDirection()==UsbConstants.USB_DIR_IN)a=e;else b=e;}if(a!=null&&b!=null){iface=f;in=a;out=b;break;}}if(iface==null||!c.claimInterface(iface,true))throw new IOException("ARK bulk interface unavailable");reg(3,3);reg(1,0);reg(2,0);reg(8,0);reg(4,0);reg(11,1);reg(12,0);reg(13,0x41);reg(10,1);setRate(rate);reg(14,0);reg(9,0);get(0);get(6);get(5);reg(1,0);reg(2,8);log.accept("ARK3116 IrDA / "+rate+" baud");}
 void setRate(int rate)throws IOException{int div=(3000000+rate/2)/rate;reg(2,0);reg(3,0x83);reg(0,div&255);reg(1,(div>>>8)&255);reg(3,3);reg(2,8);}
 void write(byte[] b,int timeout)throws IOException{int off=0;while(off<b.length){int n=c.bulkTransfer(out,b,off,b.length-off,timeout);if(n<=0)throw new IOException("ARK USB write failed");off+=n;}}
 int read(byte[] b,int timeout){return Math.max(0,c.bulkTransfer(in,b,b.length,timeout));}
 void close(){if(iface!=null)c.releaseInterface(iface);}
}
