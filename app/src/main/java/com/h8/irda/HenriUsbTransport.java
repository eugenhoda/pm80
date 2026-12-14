package com.h8.irda;

import android.hardware.usb.*;
import android.os.SystemClock;
import java.io.IOException;
import java.io.InterruptedIOException;

/** Original wired HENRI HID, VID:PID 155D:0005. NOT the ARK3116 optical adapter. */
final class HenriUsbTransport implements HenriNative.Transport {
    private final UsbDeviceConnection connection;
    private final UsbInterface iface;
    private final java.util.function.BooleanSupplier cancelled;
    static boolean matches(UsbDevice d){return d.getVendorId()==0x155d&&d.getProductId()==5;}
    HenriUsbTransport(UsbManager manager,UsbDevice device)throws IOException{this(manager,device,()->false);}
    HenriUsbTransport(UsbManager manager,UsbDevice device,java.util.function.BooleanSupplier cancelled)throws IOException{
        this.cancelled=cancelled;
        if(!matches(device))throw new IOException("Native C2 service needs wired NRI HENRI (155D:0005)");
        UsbInterface found=null;
        for(int i=0;i<device.getInterfaceCount();i++){UsbInterface candidate=device.getInterface(i);if(candidate.getInterfaceClass()==UsbConstants.USB_CLASS_HID){found=candidate;break;}}
        if(found==null)throw new IOException("HENRI HID interface missing");
        iface=found;connection=manager.openDevice(device);
        if(connection==null)throw new IOException("Cannot open HENRI USB");
        if(!connection.claimInterface(iface,true)){connection.close();throw new IOException("Cannot claim HENRI HID");}
    }
    public synchronized byte[] exchange(byte[] report)throws IOException{
        if(report.length!=64)throw new IOException("HENRI report length");
        if(cancelled.getAsBoolean()||Thread.currentThread().isInterrupted())throw new InterruptedIOException("Cancelled");
        int n=connection.controlTransfer(0x21,0x09,0x0300,iface.getId(),report,64,2000);
        if(n!=64)throw new IOException("HENRI SET_REPORT incomplete; outcome unknown");
        long until=SystemClock.elapsedRealtime()+5000;
        while(SystemClock.elapsedRealtime()<until){
            if(cancelled.getAsBoolean()||Thread.currentThread().isInterrupted())throw new InterruptedIOException("Cancelled");
            byte[] r=new byte[64];n=connection.controlTransfer(0xa1,0x01,0x0300,iface.getId(),r,64,1000);
            if(n!=64)throw new IOException("HENRI GET_REPORT incomplete");
            if(r[0]!=0)return r;
            SystemClock.sleep(20);
        }
        throw new IOException("HENRI response timeout; do not retry a write without readback");
    }
    public void close(){try{connection.releaseInterface(iface);}finally{connection.close();}}
}
