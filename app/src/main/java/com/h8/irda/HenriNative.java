package com.h8.irda;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/** Native HENRI service protocol, separate from optical DDCMP.
 * Packet layout verified against the 17 October 2026 USB capture.
 * Only block 02 limits have a decoded schema. No blind writes to unknown blocks.
 */
final class HenriNative implements AutoCloseable {
    interface Transport extends AutoCloseable {
        byte[] exchange(byte[] report) throws IOException;
        void close() throws IOException;
    }
    static final int CHANGER=0x0c, VALIDATOR=0x08, LIMITS=0x02;
    private final Transport transport;
    private boolean open;
    HenriNative(Transport t) { transport=t; }
    static int u(byte b){return b&255;}
    static int sum(byte[] b,int from,int to){int s=0;for(int i=from;i<to;i++)s+=u(b[i]);return s&255;}
    static byte[] frame(int address,int command,byte[] parameters) throws IOException {
        if(address<0||address>255||command<0||command>255||parameters.length>56)throw new IOException("Invalid HENRI command");
        byte[] f=new byte[64];Arrays.fill(f,(byte)0xda);
        f[0]=0x3f;f[1]=(byte)0xcc;f[2]=(byte)address;f[3]=(byte)parameters.length;f[4]=1;f[5]=(byte)command;
        System.arraycopy(parameters,0,f,6,parameters.length);
        int k=6+parameters.length;f[k]=(byte)-sum(f,2,k);f[63]=(byte)sum(f,1,63);return f;
    }
    static byte[] response(byte[] f,int address) throws IOException{
        if(f.length!=64||u(f[1])!=0xca||u(f[2])!=1||u(f[4])!=address)throw new IOException("Wrong HENRI reply or address");
        int n=u(f[3]),k=6+n;
        if(k+1>=f.length||u(f[0])!=k+1||sum(f,3,k+1)!=255||((sum(f,1,k+1)+u(f[0]))&255)!=u(f[k+1]))throw new IOException("Invalid HENRI reply length/checksum");
        if(f[5]!=0)throw new IOException("C2 service status 0x"+Integer.toHexString(u(f[5])));
        return Arrays.copyOfRange(f,6,k);
    }
    static byte[] bytes(int... v){byte[] b=new byte[v.length];for(int i=0;i<v.length;i++)b[i]=(byte)v[i];return b;}
    static byte[] control(int command){byte[] b=new byte[64];b[0]=0x3f;b[1]=(byte)command;return b;}
    void begin()throws IOException{
        if(open)throw new IOException("HENRI session already open");
        byte[] r=transport.exchange(control(0xc1));
        if(r.length!=64||r[0]!=1||u(r[1])!=0xc1)throw new IOException("HENRI session acknowledgement missing");
        open=true;
        command(CHANGER,1,new byte[0]);command(CHANGER,3,new byte[0]);
    }
    private byte[] command(int a,int c,byte[] p)throws IOException{
        if(!open)throw new IOException("Open HENRI service first");
        return response(transport.exchange(frame(a,c,p)),a);
    }
    byte[] readBlock(int id,int part)throws IOException{
        if(id<0||id>255||part<0||part>255)throw new IOException("Invalid native block");
        byte[] r=command(CHANGER,0xeb,bytes(id,part));
        if(r.length<2||u(r[0])!=id||u(r[1])!=part)throw new IOException("Unexpected native block/part");
        return Arrays.copyOfRange(r,2,r.length);
    }
    private byte[] identity()throws IOException{
        byte[] id=command(CHANGER,2,bytes(3));
        if(id.length!=9)throw new IOException("Native identity unavailable");
        boolean meaningful=false;for(byte b:id)if(b!=0&&u(b)!=255)meaningful=true;
        if(!meaningful)throw new IOException("Invalid native identity");return id;
    }
    String firmware(int address)throws IOException{
        if(address==VALIDATOR){command(VALIDATOR,1,new byte[0]);command(VALIDATOR,3,new byte[0]);}
        if(address!=CHANGER&&address!=VALIDATOR)throw new IOException("Unknown firmware target");
        byte[] r=command(address,2,bytes(2));
        if(r.length==0)throw new IOException("Version not returned");
        return new String(r,StandardCharsets.US_ASCII).trim();
    }
    byte[] firmwareCode(int address)throws IOException{
        if(address!=CHANGER&&address!=VALIDATOR)throw new IOException("Unknown firmware target");
        return command(address,2,bytes(5));
    }
    static final class Snapshot {
        final byte[] identity,limits,cassette,operating; final String firmware;
        Snapshot(byte[] id,String fw,byte[] l,byte[] c,byte[] o){identity=id.clone();firmware=fw;limits=l.clone();cassette=c.clone();operating=o.clone();}
        int[] maximum(){return readSix(limits,19);}
        int[] floats(){return readSix(limits,25);}
        int[] security(){return readSix(limits,13);}
    }
    Snapshot readSnapshot()throws IOException{
        byte[] id=identity();String fw=firmware(CHANGER);
        byte[] cassette=readBlock(1,0),limits=readBlock(LIMITS,0),operating=readBlock(3,0);
        if(!fw.startsWith("C2P")||limits.length!=46||cassette.length!=30||operating.length!=22||readBlock(LIMITS,1).length!=0)throw new IOException("Unknown C2 native schema: "+fw+" / block 02 length "+limits.length);
        if(!Arrays.equals(id,identity()))throw new IOException("C2 identity changed");
        return new Snapshot(id,fw,limits,cassette,operating);
    }
    private static int[] readSix(byte[] b,int from){int[] n=new int[6];for(int i=0;i<6;i++)n[i]=u(b[from+i]);return n;}
    static byte[] editLimits(byte[] original,int[] maximum,int[] floats)throws IOException{
        if(original.length!=46||maximum.length!=6||floats.length!=6)throw new IOException("Invalid limits schema");
        byte[] result=original.clone();
        for(int i=0;i<6;i++){
            if(maximum[i]<0||maximum[i]>255||floats[i]<0||floats[i]>255)throw new IOException("Tube counts must be 0–255; zero maximum uses full sensor");
            if(maximum[i]!=0&&floats[i]>maximum[i])throw new IOException("Float exceeds maximum in tube "+(char)('A'+i));
            if(maximum[i]!=0&&maximum[i]<u(original[13+i]))throw new IOException("Maximum below security stock in tube "+(char)('A'+i));
            result[19+i]=(byte)maximum[i];result[25+i]=(byte)floats[i];
        }
        return result;
    }
    static byte[] writeParameters(int id,int part,byte[] data){
        byte[] p=new byte[2+data.length];p[0]=(byte)id;p[1]=(byte)part;System.arraycopy(data,0,p,2,data.length);return p;
    }
    /** Acknowledgement is not success. Reread the complete block and compare. */
    Snapshot writeTubeLimits(Snapshot before,int[] maximum,int[] floats)throws IOException{
        Snapshot live=readSnapshot();
        if(!Arrays.equals(before.identity,live.identity)||!before.firmware.equals(live.firmware)||!Arrays.equals(before.cassette,live.cassette)||!Arrays.equals(before.limits,live.limits))throw new IOException("Native baseline changed; read again");
        byte[] changed=editLimits(live.limits,maximum,floats);
        if(Arrays.equals(changed,live.limits))return live;
        command(CHANGER,0xec,writeParameters(LIMITS,0,changed));
        Snapshot after=readSnapshot();
        if(!Arrays.equals(live.identity,after.identity)||!Arrays.equals(changed,after.limits))throw new IOException("Tube write NOT verified; read device again before retry");
        return after;
    }
    @Override public void close()throws IOException{
        try{if(open){open=false;byte[] r=transport.exchange(control(0xce));if(r.length!=64||r[0]!=1||u(r[1])!=0xce)throw new IOException("HENRI close not acknowledged");}}finally{transport.close();}
    }
}
