package com.h8.irda;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/** Native HENRI service protocol, separate from optical DDCMP.
 * Packet layout verified against the 17 October 2026 USB capture.
 * Blocks 01/02/03 use decoded manufacturer UI fields. No blind writes to unknown blocks.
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
        final byte[] identity,limits,cassette,operating,coinTypes,cassettes; final String firmware;
        Snapshot(byte[] id,String fw,byte[] l,byte[] c,byte[] o,byte[] ct,byte[] cs){identity=id.clone();firmware=fw;limits=l.clone();cassette=c.clone();operating=o.clone();coinTypes=ct.clone();cassettes=cs.clone();}
        int[] maximum(){return readSix(limits,19);}
        int[] floats(){return readSix(limits,25);}
        int[] security(){return readSix(limits,13);}
    }
    Snapshot readSnapshot()throws IOException{
        byte[] id=identity();String fw=firmware(CHANGER);
        byte[] cassette=readBlock(1,0),limits=readBlock(LIMITS,0),operating=readBlock(3,0);
        if(!fw.startsWith("C2P")||limits.length!=46||cassette.length!=30||operating.length!=22||readBlock(LIMITS,1).length!=0)throw new IOException("Unknown C2 native schema: "+fw+" / block 02 length "+limits.length);
        if(!Arrays.equals(id,identity()))throw new IOException("C2 identity changed");
        byte[] types=readParts(0x10,81),cassettes=readParts(0x0b,240);
        if(!Arrays.equals(id,identity()))throw new IOException("C2 identity changed during coin table read");
        return new Snapshot(id,fw,limits,cassette,operating,types,cassettes);
    }
    private byte[] readParts(int id,int expected)throws IOException{
        java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();
        for(int part=0;out.size()<expected;part++){
            byte[] data=readBlock(id,part);
            if(data.length!=Math.min(50,expected-out.size()))throw new IOException("Unexpected native block "+id+" part "+part+" size "+data.length);
            out.write(data,0,data.length);
        }
        if(readBlock(id,(expected+49)/50).length!=0)throw new IOException("Unsupported extended native block "+id);
        return out.toByteArray();
    }
    // Original C2 UI at 10010bd4–10010cb1 and 100117c4–10011873.
    static final int FORCE_VEND=0x20, CLEAR_CREDIT=0x10, PRICE_HOLDING=0x08, SHOW_PRICE=0x02, SECOND_BANK=0x01;
    static final int SELL_MASK=FORCE_VEND|CLEAR_CREDIT|PRICE_HOLDING|SHOW_PRICE|SECOND_BANK;
    static int selling(byte[] operating){return u(operating[1])&SELL_MASK;}
    static byte[] editSelling(byte[] original,int flags)throws IOException{
        if(original.length!=22||(flags&~SELL_MASK)!=0)throw new IOException("Invalid selling-mode flags");
        byte[] result=original.clone();result[1]=(byte)((u(original[1])&~SELL_MASK)|flags);return result;
    }
    // Coin type table 10: header byte + 16 tuples (ISO, precision/revision, mantissa, exponent).
    static int coinAllValue(byte[] b,int offset){
        if(offset<0||offset+5>b.length||u(b[offset])!=0x85||u(b[offset+1])!=0x8c)return -1;
        int e=u(b[offset+4]);if(e>15)return -1;if(e>=8)e-=16;
        long n=u(b[offset+3]);
        if(e>=0){for(int i=0;i<e;i++)n*=10;}else{for(int i=0;i< -e;i++){if(n%10!=0)return -1;n/=10;}}
        return n>Integer.MAX_VALUE?-1:(int)n;
    }
    static int channels100(byte[] types)throws IOException{
        if(types.length!=81)throw new IOException("Invalid live coin table");
        int mask=0;for(int i=0;i<16;i++)if(coinAllValue(types,1+i*5)==100)mask|=1<<i;
        return mask;
    }
    // C2 original coin mask UI 1001356d–100135c4, writer 10021467–1002152d:
    // block03 byte9 for types 0..7, byte8 for 8..15. Set = inhibited.
    static int inhibition(byte[] operating){return (u(operating[8])<<8)|u(operating[9]);}
    static byte[] edit100(byte[] original,byte[] types,int choice)throws IOException{
        if(original.length!=22||choice<0||choice>2)throw new IOException("Invalid acceptance choice");
        byte[] result=original.clone();if(choice==0)return result;
        int channels=channels100(types);if(channels==0)throw new IOException("No live 100 ALL coin type; cannot change acceptance");
        int mask=inhibition(original);
        mask=choice==1?(mask&~channels):(mask|channels);
        result[8]=(byte)(mask>>>8);result[9]=(byte)mask;return result;
    }
    static String cassetteLabel(byte[] c){
        StringBuilder s=new StringBuilder();
        for(int i=0;i<6;i++){if(i>0)s.append(" / ");int n=coinAllValue(c,5*i);s.append(n<0?"?":String.valueOf(n));}
        return s.toString();
    }
    static byte[] cassettePreset(Snapshot s,int preset)throws IOException{
        if(preset==-1)return s.cassette.clone();
        if(preset<0||preset>=8||s.cassettes.length!=240)throw new IOException("Invalid cassette preset");
        byte[] next=Arrays.copyOfRange(s.cassettes,preset*30,preset*30+30);
        for(int i=0;i<6;i++)if(coinAllValue(next,i*5)<=0)throw new IOException("Preset is not a complete ALL cassette");
        return next;
    }
    static final class Plan{
        final byte[] cassette,limits,operating;
        Plan(Snapshot s,int[] maximum,int[] floats,int flags,int acceptance,int preset)throws IOException{
            cassette=cassettePreset(s,preset);limits=editLimits(s.limits,maximum,floats);
            operating=edit100(editSelling(s.operating,flags),s.coinTypes,acceptance);
        }
        boolean matches(Snapshot s){return Arrays.equals(cassette,s.cassette)&&Arrays.equals(limits,s.limits)&&Arrays.equals(operating,s.operating);}
    }
    private static boolean sameBaseline(Snapshot a,Snapshot b){
        return Arrays.equals(a.identity,b.identity)&&a.firmware.equals(b.firmware)&&Arrays.equals(a.cassette,b.cassette)&&Arrays.equals(a.limits,b.limits)&&Arrays.equals(a.operating,b.operating)&&Arrays.equals(a.coinTypes,b.coinTypes)&&Arrays.equals(a.cassettes,b.cassettes);
    }
    private void applyBlock(int block,byte[] old,byte[] next,java.util.function.Consumer<String> progress)throws IOException{
        if(Arrays.equals(old,next))return;
        progress.accept("Preparing native block "+String.format(java.util.Locale.ROOT,"%02X",block));
        command(CHANGER,0xec,writeParameters(block,0,next));
        if(!Arrays.equals(next,readBlock(block,0)))throw new IOException("Native block "+block+" did not verify; earlier changes may have applied");
    }
    Snapshot writeConfiguration(Snapshot before,Plan plan,java.util.function.Consumer<String> progress)throws IOException{
        Snapshot live=readSnapshot();if(!sameBaseline(before,live))throw new IOException("Native baseline changed; read again");
        applyBlock(1,live.cassette,plan.cassette,progress);
        applyBlock(2,live.limits,plan.limits,progress);
        applyBlock(3,live.operating,plan.operating,progress);
        Snapshot after=readSnapshot();
        if(!Arrays.equals(live.identity,after.identity)||!plan.matches(after))throw new IOException("Native configuration did not verify; read again before retry");
        return after;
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
        return writeConfiguration(before,new Plan(before,maximum,floats,selling(before.operating),0,-1),x->{});
    }
    @Override public void close()throws IOException{
        try{if(open){open=false;byte[] r=transport.exchange(control(0xce));if(r.length!=64||r[0]!=1||u(r[1])!=0xce)throw new IOException("HENRI close not acknowledged");}}finally{transport.close();}
    }
}
