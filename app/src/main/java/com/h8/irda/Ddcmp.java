package com.h8.irda;

import java.io.*;
import java.util.*;
import java.util.function.Consumer;

/** EVA-DTS 6.1.2, sections 3.4–3.7. Experimental read-only master. */
public final class Ddcmp {
    public interface Link { void write(byte[] b) throws IOException; int read(byte[] b, int timeout) throws IOException; default void rate(int baud)throws IOException{throw new IOException("Rate switching unavailable");} }
    static final int MAX = 2 * 1024 * 1024;
    static int u(byte b) { return b & 255; }
    public static int crc(byte[] b, int off, int len) {
        int c=0; for(int i=off;i<off+len;i++) { c ^= u(b[i]); for(int j=0;j<8;j++) c=(c&1)!=0?(c>>>1)^0xA001:c>>>1; } return c;
    }
    static byte[] crcAppend(byte[] b) { byte[] out=Arrays.copyOf(b,b.length+2); int c=crc(b,0,b.length);out[b.length]=(byte)c;out[b.length+1]=(byte)(c>>>8);return out; }
    static byte[] bytes(int... v) { byte[] b=new byte[v.length]; for(int i=0;i<v.length;i++) b[i]=(byte)v[i]; return b; }
    static byte[] concat(byte[] a,byte[] b) { byte[] out=Arrays.copyOf(a,a.length+b.length); System.arraycopy(b,0,out,a.length,b.length);return out; }
    static byte[] control(int cmd,int r,int addr) { return crcAppend(bytes(5,cmd,0x40,r,0,addr)); }
    static byte[] frame(byte[] body,int r,int t,int addr,boolean last) { int n=body.length; return concat(crcAppend(bytes(0x81,n&255,0x40|(last?0x80:0)|(n>>>8),r,t,addr)),crcAppend(body)); }
    static boolean valid(byte[] b,int off,int n) { int c=crc(b,off,n);return u(b[off+n])==(c&255)&&u(b[off+n+1])==(c>>>8); }
    static String hex(byte[] b,int max) { StringBuilder s=new StringBuilder();for(int i=0;i<Math.min(b.length,max);i++){int v=u(b[i]);s.append(HEX[v>>>4]).append(HEX[v&15]).append(' ');}if(b.length>max)s.append("…");return s.toString().trim(); }
    static int bcd(int x) { return ((x/10)<<4)|(x%10); }
    static byte[] who() { Calendar d=Calendar.getInstance(); return bytes(0x77,0xE0,0,0,0,0,0,bcd(d.get(Calendar.DAY_OF_MONTH)),bcd(d.get(Calendar.MONTH)+1),bcd(d.get(Calendar.YEAR)%100),bcd(d.get(Calendar.HOUR_OF_DAY)),bcd(d.get(Calendar.MINUTE)),bcd(d.get(Calendar.SECOND)),0,0,0x0B); }
    private String readWhoSerial=""; public String readWhoSerial(){return readWhoSerial;}
    private void rememberWho(Frame identity){if(identity.body.length>=15)readWhoSerial=new String(identity.body,7,8,java.nio.charset.StandardCharsets.US_ASCII).trim();}
    private final Link link; private final Consumer<String> log; private final int addr; private int rx=0,tx=0; private byte[] pending=new byte[0]; private long lastRxLog=0; private int rxLogBytes=0; private static final char[] HEX="0123456789ABCDEF".toCharArray();
    public Ddcmp(Link l,int a,Consumer<String> logger) {link=l;addr=a;log=logger;}
    private static long now(){return System.nanoTime()/1000000;}
    private void send(byte[] b) throws IOException { if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("Cancelled"); link.write(b);log.accept("TX "+hex(b,64)); }
    static class Frame { final byte[] head,body; Frame(byte[] h,byte[] b){head=h;body=b;} boolean control(){return u(head[0])==5;} int seq(){return u(head[4]);} int ack(){return u(head[3]);} boolean last(){return (u(head[2])&128)!=0;} }
    private static final int MAX_CRC_RETRIES=8;
    static final class ReceiveIntegrityException extends IOException {
        ReceiveIntegrityException(String message){super(message);}
    }
    private void requestRetransmission()throws IOException{
        // RX-to-TX turnaround must be identical to the normal ACK path.
        turn();send(crcAppend(bytes(5,2,0x41,rx,0,addr)));
    }
    private Frame receive(int millis) throws IOException {
        long end=now()+millis, hardEnd=end+MAX_CRC_RETRIES*8000L;
        long lastByte=now();int crcRetries=0;byte[] buf=new byte[4096];
        while(now()<end){
            if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("Cancelled");
            while(pending.length>=8){
                int k=u(pending[0]); if((k!=5&&k!=0x81)||!valid(pending,0,6)){pending=Arrays.copyOfRange(pending,1,pending.length);continue;}
                int n=k==5?0:u(pending[1])|((u(pending[2])&63)<<8); int total=k==5?8:10+n;
                if(pending.length<total)break;
                byte[] f=Arrays.copyOf(pending,total); pending=Arrays.copyOfRange(pending,total,pending.length);
                if(u(f[5])!=addr){log.accept("Ignored other station");continue;}
                if(k!=5&&!valid(f,8,n)){
                    if(++crcRetries>MAX_CRC_RETRIES)throw new ReceiveIntegrityException("CRC retransmission limit reached at sequence "+u(f[4]));
                    log.accept("Bad data CRC · retransmission "+crcRetries+"/"+MAX_CRC_RETRIES+" · sequence "+u(f[4]));
                    requestRetransmission();lastByte=now();end=Math.min(hardEnd,Math.max(end,lastByte+8000));
                    continue;
                }
                if(k==5)log.accept("RX CONTROL: "+hex(f,8)+" type="+u(f[1])+" response="+u(f[3]));return new Frame(Arrays.copyOf(f,8),k==5?new byte[0]:Arrays.copyOfRange(f,8,8+n));
            }
            // A valid header followed by a stalled payload cannot be accepted or left
            // in front of the next complete retransmission.
            if(pending.length>=8&&u(pending[0])==0x81&&valid(pending,0,6)&&u(pending[5])==addr
                    &&now()-lastByte>=1200){
                if(++crcRetries>MAX_CRC_RETRIES)throw new ReceiveIntegrityException("Incomplete frame retransmission limit reached");
                log.accept("Incomplete data frame · retransmission "+crcRetries+"/"+MAX_CRC_RETRIES);
                pending=new byte[0];requestRetransmission();lastByte=now();end=Math.min(hardEnd,Math.max(end,lastByte+8000));
            }
            int count=link.read(buf,(int)Math.max(1,Math.min(150,end-now()))); if(count>0){lastByte=now();rxLogBytes+=count;long stamp=now();if(stamp-lastRxLog>=250){log.accept("RX "+rxLogBytes+" bytes (batch): "+hex(Arrays.copyOf(buf,Math.min(count,48)),48));rxLogBytes=0;lastRxLog=stamp;}int oldLength=pending.length;pending=Arrays.copyOf(pending,oldLength+count);System.arraycopy(buf,0,pending,oldLength,count);if(pending.length>32768)throw new IOException("Frame buffer overflow");}
        }
        if(crcRetries>0)throw new ReceiveIntegrityException("No valid frame after "+crcRetries+" retransmissions");
        return null;
    }
    private void turn() throws IOException {try{Thread.sleep(40);}catch(InterruptedException e){Thread.currentThread().interrupt();throw new InterruptedIOException("Cancelled");}}
    private void ack() throws IOException {turn();send(control(1,rx,addr));}
    private Frame data(long end) throws IOException {
        while(now()<end){Frame f=receive((int)Math.min(15000,Math.max(1,end-now())));if(f==null)break;
            if(f.control()){int cmd=u(f.head[1]);if(cmd==3){log.accept("REP received · acknowledging last received sequence "+rx);ack();continue;}if(cmd==2)throw new IOException("Device NACK: "+(u(f.head[2])&63)); if(cmd==6)throw new IOException("Device restarted DDCMP session");continue;}
            if(f.ack()!=tx){log.accept("Unexpected response acknowledgement: "+f.ack());continue;}
            if(f.seq()==rx){ack();continue;}
            if(f.seq()!=((rx+1)&255))throw new ReceiveIntegrityException("DDCMP sequence mismatch: expected "+((rx+1)&255)+", received "+f.seq());rx=f.seq();ack();return f;
        }throw new IOException("Timeout waiting for DDCMP application response; inspect RX CONTROL frames");
    }
    private Frame command(byte[] b,int response) throws IOException {return command(b,response,15000);}
    private Frame command(byte[] b,int response,int timeout) throws IOException {
        tx=(tx+1)&255;turn();send(frame(b,rx,tx,addr,false));Frame f=data(now()+timeout);
        if(f.body.length<3||u(f.body[0])!=0x88||u(f.body[1])!=response)throw new IOException("Unexpected command response");
        if(u(f.body[2])!=1)throw new IOException("Device rejected command 0x"+Integer.toHexString(response)+" status="+u(f.body[2])+" RX="+hex(f.body,64));return f;
    }
    static final int[] RATES={0,1200,2400,4800,9600,19200,38400,57600,115200};
    private int lastNegotiatedRate=2400;
    private Frame stack(int code,int attempts)throws IOException{
        for(int i=0;i<attempts;i++){
            send(crcAppend(bytes(5,6,0x40,0,code,addr)));
            long end=now()+350;
            while(now()<end){Frame f=receive((int)Math.max(1,end-now()));if(f==null)break;if(f.control()&&u(f.head[1])==7)return f;}
        }
        throw new NoStackException();
    }
    private void connectDynamic(int maxCode)throws IOException{
        link.rate(2400);pending=new byte[0];rx=tx=0;
        Frame f=stack(maxCode,3);
        int slave=u(f.head[3]),echo=u(f.head[4]);log.accept("STACK speed offer: slave="+slave+" master="+echo);
        int chosen=slave>=2&&slave<=8&&echo>=2&&echo<=8?Math.min(maxCode,Math.min(slave,echo)):2;
        lastNegotiatedRate=RATES[chosen];
        if(chosen>2){turn();link.rate(RATES[chosen]);pending=new byte[0];turn();stack(0,3);}
        log.accept("Negotiated baud: "+RATES[chosen]);
    }
    // Read-only recovery: no programming or reset commands are issued here.
    public byte[] readAutoAudit()throws IOException{
        lastNegotiatedRate=2400;
        try{return readDynamic(5);}catch(NoStackException ex){
            log.accept("STACK timeout · initial/negotiated rate "+lastNegotiatedRate+" · restarting read-only session");
        }
        int offered=lastNegotiatedRate;
        pauseBeforeReadRetry();
        try{return readDynamic(5);}catch(NoStackException ex){log.accept("Second dynamic STACK timeout");}
        java.util.LinkedHashSet<Integer> candidates=new java.util.LinkedHashSet<>();
        candidates.add(2400);candidates.add(offered);candidates.add(lastNegotiatedRate);candidates.add(19200);candidates.add(9600);candidates.add(4800);
        NoStackException last=null;
        for(int rate:candidates){
            pauseBeforeReadRetry();link.rate(rate);pending=new byte[0];rx=tx=0;readWhoSerial="";
            log.accept("Read-only STACK recovery · fixed "+rate+" baud");
            try{return readAudit(rate==2400?10:3);}catch(NoStackException ex){last=ex;}
        }
        throw last==null?new NoStackException():last;
    }
    private void pauseBeforeReadRetry()throws IOException{
        try{Thread.sleep(2500);}catch(InterruptedException e){Thread.currentThread().interrupt();throw new InterruptedIOException("Cancelled");}
    }
    public byte[] readConfigAudit(boolean dynamic)throws IOException{
        if(dynamic){
            try{return readDynamic(5);}
            catch(NoStackException|ReceiveIntegrityException ex){log.accept("Fast configuration List 2 recovery · "+ex.getMessage());}
            pauseBeforeReadRetry();
            try{return readDynamic(4);}
            catch(NoStackException|ReceiveIntegrityException ex){log.accept("9600 configuration retry failed · "+ex.getMessage());}
            pauseBeforeReadRetry();
            return readAutoAudit();
        }
        try{return readAudit();}
        catch(ReceiveIntegrityException ex){
            log.accept("Configuration read integrity error · restarting read-only List 2 once");
            pauseBeforeReadRetry();pending=new byte[0];rx=tx=0;readWhoSerial="";
            return readAudit();
        }
    }
    public byte[] readDynamic(int maxCode)throws IOException{
        if(maxCode<2||maxCode>8)throw new IOException("Invalid maximum baud");
        connectDynamic(maxCode);return readConnected();
    }
    public void writeConfiguration(byte[] payload)throws IOException{writeConfiguration(payload,false,null);}
    public byte[] writeAndVerify(byte[] payload,boolean dynamic,String expectedSerial)throws IOException{
        writeTransfer(payload,dynamic,expectedSerial);
        log.accept("WRITE data acknowledged · FINISH before separate verification");
        finishWrite();
        // Write and FINISH are never repeated. Retry only independent List 2 verification.
        return verifyCompletedWrite(dynamic);
    }
    byte[] verifyCompletedWrite(boolean dynamic)throws IOException{
        IOException failure=null;
        int[] speeds=dynamic?new int[]{5,4,2}:new int[]{0,0};
        for(int i=0;i<speeds.length;i++){
            pauseBeforeReadRetry();
            Ddcmp reader=new Ddcmp(link,addr,log);
            try{
                byte[] after;
                if(dynamic){
                    link.rate(2400);
                    if(speeds[i]==2)after=reader.readAudit();
                    else after=reader.readDynamic(speeds[i]);
                }else after=reader.readAudit();
                readWhoSerial=reader.readWhoSerial();
                log.accept("Post-write List 2 verification complete");
                return after;
            }catch(InterruptedIOException ex){throw ex;}
            catch(IOException ex){
                failure=ex;
                log.accept("Post-write verification read failed: "+ex.getMessage()+" · no write repeated");
            }
        }
        throw new IOException("WRITE acknowledged; verification read incomplete. READ C2 before any further write. "+(failure==null?"":failure.getMessage()),failure);
    }
    public void writeConfiguration(byte[] payload,boolean dynamic,String expectedSerial)throws IOException{writeTransfer(payload,dynamic,expectedSerial);finishWrite();}
    private void writeTransfer(byte[] payload,boolean dynamic,String expectedSerial)throws IOException{
        if(payload.length==0||payload.length>=65535)throw new IOException("Invalid configuration length");
        if(dynamic){try{connectDynamic(5);}catch(NoStackException ex){pauseBeforeReadRetry();link.rate(2400);pending=new byte[0];rx=tx=0;stack(0,10);}}else stack(0,10);
        Frame ident=command(who(),0xE0);
        if(expectedSerial!=null){
            if(ident.body.length<15)throw new IOException("Cannot verify target serial");
            String serial=new String(ident.body,7,8,java.nio.charset.StandardCharsets.US_ASCII).trim();
            if(!serial.replaceFirst("^0+(?!$)","").equals(expectedSerial.replaceFirst("^0+(?!$)","")))throw new IOException("Different payment system; read configuration again");
        }
        log.accept("E3 length (LS first): "+payload.length);
        Frame accepted=command(bytes(0x77,0xE3,0,64,payload.length&255,payload.length>>>8),0xE3);
        log.accept("E3 response: "+hex(accepted.body,32));
        int block=0;
        for(int offset=0;offset<payload.length;offset+=224){
            int end=Math.min(payload.length,offset+224);tx=(tx+1)&255;turn();
            send(frame(concat(bytes(0x99,block++&255),Arrays.copyOfRange(payload,offset,end)),rx,tx,addr,false));
            requireAck();
        }
    }
    // EVA-DTS 6.1.2 sections 3.6.4.1.2 and 6.2.1.5.
    // Retain the WHO response's exact serial and zero-default access codes.
    static byte[] clockProgramBody(byte[] whoReply,java.time.LocalDateTime time)throws IOException{
        if(whoReply.length<15||u(whoReply[0])!=0x88||u(whoReply[1])!=0xe0||u(whoReply[2])!=1)throw new IOException("Clock: valid WHO response required");
        for(int i=3;i<7;i++)if(whoReply[i]!=0)throw new IOException("Clock: non-default access codes; no credentials changed");
        for(int i=7;i<15;i++)if(u(whoReply[i])<0x30||u(whoReply[i])>0x39)throw new IOException("Clock: device did not return an eight-digit machine serial");
        byte[] b=bytes(0x77,0xe1,0,0,0,0,0,bcd(time.getDayOfMonth()),bcd(time.getMonthValue()),bcd(time.getYear()%100),bcd(time.getHour()),bcd(time.getMinute()),bcd(time.getSecond()),0,0,0x0b);
        return concat(b,Arrays.copyOfRange(whoReply,7,15));
    }
    public byte[] syncClockAndVerify(boolean dynamic,String expectedSerial,java.time.LocalDateTime time)throws IOException{
        if(dynamic){try{connectDynamic(5);}catch(NoStackException ex){link.rate(2400);pending=new byte[0];rx=tx=0;stack(0,10);}}else stack(0,10);
        Frame id=command(who(),0xe0);rememberWho(id);time=java.time.LocalDateTime.now();byte[] program=clockProgramBody(id.body,time);
        String serial=new String(id.body,7,8,java.nio.charset.StandardCharsets.US_ASCII);
        if(expectedSerial!=null&&!serial.replaceFirst("^0+(?!$)","").equals(expectedSerial.replaceFirst("^0+(?!$)","")))throw new IOException("Clock: different device");
        log.accept("Clock E1 · existing machine serial "+serial+" · "+time);
        Frame result;
        try{result=command(program,0xe1,15000);}
        catch(InterruptedIOException ex){throw ex;}
        catch(IOException ex){try{finishWrite();}catch(IOException ignored){}throw ex;}
        if(result.body.length<15||!Arrays.equals(Arrays.copyOfRange(result.body,3,15),Arrays.copyOfRange(id.body,3,15))){
            try{finishWrite();}catch(IOException ignored){}
            throw new IOException("Clock E1 response did not confirm unchanged access codes and serial");
        }
        log.accept("E1 accepted · unchanged access codes and serial");
        finishWrite();
        try{Thread.sleep(2500);}catch(InterruptedException ex){Thread.currentThread().interrupt();throw new InterruptedIOException("Cancelled");}
        Ddcmp reader=new Ddcmp(link,addr,log);byte[] after=reader.readConfigAudit(dynamic);
        if(!serial.equals(reader.readWhoSerial()))throw new IOException("Clock readback identity differs");
        return after;
    }
    private void finishWrite()throws IOException{tx=(tx+1)&255;turn();send(frame(bytes(0x77,0xFF),rx,tx,addr,false));requireAck();}
    private void requireAck()throws IOException{
        long end=now()+15000;while(now()<end){Frame f=receive((int)Math.max(1,end-now()));if(f==null)break;
            if(f.control()&&u(f.head[1])==2)throw new IOException("Device NACK");
            if(f.control()&&u(f.head[1])==1&&f.ack()==tx)return;
        }throw new IOException("Write acknowledgement missing; result unknown. Read before retry.");
    }
    static final class NoStackException extends IOException {NoStackException(){super("No STACK reply. Check optical alignment, adapter and baud rate.");}}
    public byte[] readAudit() throws IOException {return readAudit(10);}
    byte[] readAudit(int attempts) throws IOException {
        log.accept("Starting DDCMP (read-only list 2)"); boolean connected=false;
        for(int i=0;i<attempts&&!connected;i++){send(control(6,0,addr));long end=now()+250;while(now()<end){Frame f=receive((int)Math.max(1,end-now()));if(f==null)break;if(f.control()&&u(f.head[1])==7){connected=true;break;}}}
        if(!connected)throw new NoStackException();
        return readConnected();
    }
    public byte[] readPriceConfiguration(boolean dynamic)throws IOException{
        if(dynamic){try{connectDynamic(5);}catch(NoStackException ex){log.accept("Native dynamic negotiation failed; retry standard 2400");link.rate(2400);pending=new byte[0];rx=tx=0;stack(0,10);}}else stack(0,10);
        log.accept("START/STACK OK · requesting configuration list 64");Frame identity=command(who(),0xE0);rememberWho(identity);log.accept("WHO response: "+hex(identity.body,64));try{return readList(64,3000);}catch(IOException ex){if(ex instanceof InterruptedIOException)throw ex;try{finishWrite();}catch(IOException ignored){}throw new IOException("C2 did not return native configuration List 64: "+ex.getMessage(),ex);}
    }
    private byte[] readConnected()throws IOException{return readConnected(2);}
    private byte[] readConnected(int list)throws IOException{
        log.accept("STACK received"); Frame identity=command(who(),0xE0);rememberWho(identity); if(identity.body.length>=15)log.accept("Device identification: "+new String(identity.body,7,8,java.nio.charset.StandardCharsets.US_ASCII));
        return readList(list,15000);
    }
    interface BeforeCollectionFinish {void save(byte[] data)throws IOException;}
    static final class CollectionResult {
        final byte[] data; final boolean confirmed; final String detail;
        CollectionResult(byte[] data,boolean confirmed,String detail){this.data=data;this.confirmed=confirmed;this.detail=detail;}
    }
    // START retries are allowed only before a resetting E2 request is transmitted.
    public CollectionResult collectAudit(boolean dynamic,BeforeCollectionFinish save)throws IOException{
        if(save==null)throw new IOException("Durable audit storage required");
        if(dynamic){try{connectDynamic(5);}catch(NoStackException ex){pauseBeforeReadRetry();link.rate(2400);pending=new byte[0];rx=tx=0;stack(0,10);}}
        else stack(0,10);
        Frame identity=command(who(),0xe0);rememberWho(identity);
        byte[] data=receiveList(1,15000);
        if(!Eva.looksComplete(data))throw new IOException("Incomplete collection: FINISH not sent");
        save.save(data.clone());
        log.accept("List 1 saved locally · sending FINISH exactly once");
        try{finishWrite();return new CollectionResult(data,true,"FINISH acknowledged; interim reset scheduled by device");}
        catch(IOException ex){log.accept("Collection FINISH outcome unknown: "+ex.getMessage());return new CollectionResult(data,false,"Audit saved; FINISH not confirmed. Do not collect again until checked.");}
    }
    private byte[] readList(int list,int responseTimeout)throws IOException{
        if(list==1)throw new IOException("List 1 requires durable collection storage");
        byte[] result=receiveList(list,responseTimeout);
        tx=(tx+1)&255;turn();send(frame(bytes(0x77,0xFF),rx,tx,addr,false));Frame finish=receive(1500);
        if(finish==null||!finish.control()||u(finish.head[1])!=1||finish.ack()!=tx)log.accept("Warning: FINISH acknowledgement not confirmed; data blocks received.");
        return result;
    }
    private byte[] receiveList(int list,int responseTimeout)throws IOException{
        log.accept("READ E2 · list "+list+" · record 1");Frame reply=command(bytes(0x77,0xE2,0,list,1,0,0,0,0),0xE2,responseTimeout);log.accept("READ reply: "+hex(reply.body,64));
        if(reply.body.length<9||u(reply.body[3])!=list||u(reply.body[4])!=1)throw new IOException("Unexpected list/record in READ reply");
        int length=(u(reply.body[7])<<8)|u(reply.body[8]); int alternate=u(reply.body[7])|(u(reply.body[8])<<8); log.accept("Declared length: "+length+" / alternate byte order: "+alternate+" (65535 = unknown)");
        if(length==0)throw new IOException("Device returned an empty audit"); ByteArrayOutputStream audit=new ByteArrayOutputStream();int block=0;
        while(true){Frame f=data(now()+15000);if(f.body.length<2||u(f.body[0])!=0x99||u(f.body[1])!=(block&255))throw new IOException("Invalid audit data block number");
            audit.write(f.body,2,f.body.length-2);block++;if(block==1||block%16==0)log.accept("Audit received: "+audit.size()+" bytes");if(audit.size()>MAX||block>8192)throw new IOException("Audit limit exceeded");if(length==65535&&f.last())break;if(length!=65535&&(audit.size()==length||audit.size()==alternate)&&((list!=1&&list!=2)||Eva.looksComplete(audit.toByteArray())))break;if(length!=65535&&audit.size()>Math.max(length,alternate))throw new IOException("Audit length mismatch (check device profile)");if(length!=65535&&f.last())throw new IOException("Final block does not match complete audit length");}
        if(audit.size()==0)throw new IOException("Device returned an empty audit");
        if(rxLogBytes>0){log.accept("RX remaining "+rxLogBytes+" bytes");rxLogBytes=0;}byte[] result=audit.toByteArray();log.accept("Audit complete: "+result.length+" bytes in "+block+" blocks"); if((list==1||list==2)&&!Eva.looksComplete(result))throw new IOException("Transfer ended but EVA transaction markers are missing; see diagnostic log");
        return result;
    }
}
