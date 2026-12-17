package com.h8.irda;
import org.junit.Test;
import static org.junit.Assert.*;
import java.io.*;
import java.util.*;
import java.nio.charset.StandardCharsets;
public class ProtocolTest {
    static final byte[] SAMPLE=("DXS*TEST\r\nST*001*0001\r\nID1*NRI123456789*Currenza\r\nVA1*1000*20*200*4\r\nCA2*600*12*100*2\r\nDA2*400*8*100*2\r\nPA1*01*50\r\nPA2*20*1000*4*200\r\nSE*8*0001\r\nDXE*1*1\r\n").getBytes(StandardCharsets.US_ASCII);
    @Test public void pricePreviewBoundaries(){java.math.BigDecimal p=new java.math.BigDecimal("50"),q=new java.math.BigDecimal("60");assertEquals("PA1*01*50\r\nPA1*101*60\r\nPA1*199*0\r\n",PricePlan.preview(Arrays.asList(new PricePlan.Row(1,101,p,q),new PricePlan.Row(99,199,null,java.math.BigDecimal.ZERO))));}
    @Test public void sellingPricePayloadOnly()throws Exception{
        byte[] a=("DXS*TEST\r\nST*001*0001\r\nID1*TEST*****ASSET\r\nID4*2\r\nPA1*01*5000\r\nPA1*101*6000\r\nSE*5*0001\r\nDXE*1*1\r\n").getBytes(StandardCharsets.US_ASCII);
        List<PricePlan.Row> rows=Arrays.asList(new PricePlan.Row(1,101,new java.math.BigDecimal("50"),new java.math.BigDecimal("60")));
        String s=new String(PriceConfiguration.build(rows,a),StandardCharsets.US_ASCII);
        assertTrue(s.contains("PC1*01*5000\r\nPC1*101*6000\r\n"));assertFalse(s.contains("IC1*"));assertFalse(s.contains("ID1*"));assertTrue(s.contains("SE*5*0001"));PriceConfiguration.verify(rows,a);
    }
    @Test public void readTwoPriceBanks()throws Exception{
        byte[] data=("ID4*0*1008\r\nPA1*3*50\r\nLA1*0*3*50*0*0\r\nLA1*1*3*60*0*0\r\nLA1*0*100*0*0*0\r\n").getBytes(StandardCharsets.US_ASCII);
        List<PricePlan.Row> rows=PriceRead.parse(data,false).rows();
        assertEquals(2,rows.size());assertEquals(3,rows.get(0).cash);assertEquals(103,rows.get(0).key);
        assertEquals("50",PricePlan.value(rows.get(0).price));assertEquals("60",PricePlan.value(rows.get(0).keyPrice));
        assertEquals(200,rows.get(1).key);assertEquals("0",PricePlan.value(rows.get(1).price));assertNull(rows.get(1).keyPrice);
    }
    @Test public void flatSingleBankPrices()throws Exception{
      byte[] a="ID1*1000979899\r\nID4*0*1008\r\nLA1*0*3*50\r\nLA1*0*103*60\r\n".getBytes(StandardCharsets.US_ASCII);
      PriceRead r=PriceRead.parse(a,false);assertTrue(r.flat200());assertEquals("60",PricePlan.value(r.rows().get(0).keyPrice));
      List<PricePlan.Row> rows=Collections.singletonList(new PricePlan.Row(3,103,new java.math.BigDecimal("35"),new java.math.BigDecimal("40")));
      assertTrue(Eva.text(PriceConfiguration.buildBanks(rows,a)).contains("LC1*0*3*35\r\nLC1*0*103*40"));
      assertTrue(Eva.text(PriceConfiguration.buildDirectForDevice(rows,a)).contains("LC1*0*103*40"));
    }
    @Test public void independentMachineNumberPayload()throws Exception{
        byte[] p=PriceConfiguration.withAsset(PriceConfiguration.buildDirect(Collections.emptyList()),"1000979899","1234567890");
        String s=Eva.text(p);assertTrue(s.contains("IC1*1000979899*****1234567890\r\n"));assertFalse(s.contains("LC1*"));assertFalse(s.contains("IC5*"));
        int st=s.indexOf("ST*"),end=s.indexOf("G85*");assertEquals(String.format(java.util.Locale.ROOT,"%04X",Ddcmp.crc(p,st,end-st)),s.substring(end+4,end+8));assertTrue(s.contains("SE*4*0001"));
        assertTrue(C2Settings.machineNumberMatches("ID1*OLD*****0000000123\r\n".getBytes(StandardCharsets.US_ASCII),"123"));
        assertFalse(C2Settings.machineNumberMatches("ID1*123*****456\r\n".getBytes(StandardCharsets.US_ASCII),"123"));
        try{PriceConfiguration.withAsset(p,"0","12345678901");fail("Oversize machine number");}catch(IOException expected){}
    }
    @Test public void crcKnownVector(){byte[] v="123456789".getBytes(StandardCharsets.US_ASCII);assertEquals(0xBB3D,Ddcmp.crc(v,0,v.length));byte[] f=Ddcmp.control(6,0,1);assertTrue(Ddcmp.valid(f,0,6));f[1]^=1;assertFalse(Ddcmp.valid(f,0,6));}
    @Test public void parseAndPreserve(){assertTrue(Eva.looksComplete(SAMPLE));assertTrue(Eva.summary(SAMPLE).contains("NRI123456789"));assertTrue(Eva.summary(SAMPLE).contains("Sales since reset (VA103): 200"));assertFalse(Eva.looksComplete(Arrays.copyOf(SAMPLE,50)));}
    static class Sim implements Ddcmp.Link {
        final Deque<Byte> queue=new ArrayDeque<>(); final List<Integer> commands=new ArrayList<>(); final boolean reject,unknown,little;
        Sim(boolean r,boolean u,boolean l){reject=r;unknown=u;little=l;}
        void add(byte[] b){for(byte v:b)queue.add(v);}
        public void write(byte[] b)throws IOException {if(Ddcmp.u(b[0])==5){if(Ddcmp.u(b[1])==6)add(Ddcmp.control(7,0,1));return;}
            int cmd=Ddcmp.u(b[9]);commands.add(cmd);int tx=Ddcmp.u(b[4]);if(cmd==0xe0){add(Ddcmp.control(1,tx,1));add(Ddcmp.frame(Ddcmp.bytes(0x88,0xe0,reject?0:1),tx,1,1,false));}
            else if(cmd==0xe2){assertEquals(2,Ddcmp.u(b[11]));int n=unknown?65535:SAMPLE.length;int high=n>>>8,low=n&255;add(Ddcmp.frame(Ddcmp.bytes(0x88,0xe2,1,2,1,0,0,little?low:high,little?high:low),tx,2,1,false));byte[] first=Ddcmp.frame(Ddcmp.concat(Ddcmp.bytes(0x99,0),Arrays.copyOfRange(SAMPLE,0,30)),tx,3,1,false);add(first);add(first);add(Ddcmp.frame(Ddcmp.concat(Ddcmp.bytes(0x99,1),Arrays.copyOfRange(SAMPLE,30,SAMPLE.length)),tx,4,1,unknown));}
            else if(cmd==0xff)add(Ddcmp.control(1,tx,1));else throw new IOException("Unexpected command");}
        public int read(byte[] b,int timeout){int n=Math.min(7,Math.min(queue.size(),b.length));for(int i=0;i<n;i++)b[i]=queue.remove();return n;}
    }
    @Test public void dynamicReadNegotiates()throws Exception{
        final List<Integer> speeds=new ArrayList<>();
        Sim s=new Sim(false,false,false){
            @Override public void rate(int baud){speeds.add(baud);}
            @Override public void write(byte[] b)throws IOException{
                if(Ddcmp.u(b[0])==5&&Ddcmp.u(b[1])==6&&Ddcmp.u(b[4])==5){add(Ddcmp.crcAppend(Ddcmp.bytes(5,7,0x40,5,5,1)));return;}
                super.write(b);
            }
        };
        assertArrayEquals(SAMPLE,new Ddcmp(s,1,x->{}).readDynamic(5));
        assertEquals(Arrays.asList(2400,19200),speeds);
        assertEquals(Arrays.asList(0xe0,0xe2,0xff),s.commands);
    }
    @Test public void automaticReaderRecoversAfterInitialNoStack()throws Exception{
        Sim s=new Sim(false,false,false){
            int starts=0;
            @Override public void rate(int baud){}
            @Override public void write(byte[] b)throws IOException{
                if(Ddcmp.u(b[0])==5&&Ddcmp.u(b[1])==6&&++starts<=3)return;
                super.write(b);
            }
        };
        assertArrayEquals(SAMPLE,new Ddcmp(s,1,x->{}).readAutoAudit());
        assertEquals(Arrays.asList(0xe0,0xe2,0xff),s.commands);
    }
    @Test public void verificationRetriesOnlyReadAfterSequenceGap()throws Exception{
        Sim s=new Sim(false,false,false){
            int attempt=0;
            @Override public void rate(int baud){}
            @Override public void write(byte[] b)throws IOException{
                if(Ddcmp.u(b[0])==5&&Ddcmp.u(b[1])==6){queue.clear();attempt++;}
                if(Ddcmp.u(b[0])==0x81&&Ddcmp.u(b[9])==0xe2&&attempt==1){
                    int tx=Ddcmp.u(b[4]);commands.add(0xe2);
                    add(Ddcmp.frame(Ddcmp.bytes(0x88,0xe2,1,2,1,0,0,SAMPLE.length>>>8,SAMPLE.length&255),tx,2,1,false));
                    add(Ddcmp.frame(Ddcmp.concat(Ddcmp.bytes(0x99,0),SAMPLE),tx,4,1,false));
                    return;
                }
                super.write(b);
            }
        };
        assertArrayEquals(SAMPLE,new Ddcmp(s,1,x->{}).verifyCompletedWrite(true));
        assertEquals(Arrays.asList(0xe0,0xe2,0xe0,0xe2,0xff),s.commands);
    }
    static class CollectSim extends Sim {
        boolean saved,finishSeen;int requestedList;
        CollectSim(){super(false,false,false);}
        @Override public void rate(int baud){}
        @Override public void write(byte[] b)throws IOException{
            if(Ddcmp.u(b[0])==0x81&&Ddcmp.u(b[9])==0xe2){
                requestedList=Ddcmp.u(b[11]);assertEquals(1,requestedList);commands.add(0xe2);
                int tx=Ddcmp.u(b[4]);add(Ddcmp.frame(Ddcmp.bytes(0x88,0xe2,1,1,1,0,0,SAMPLE.length>>>8,SAMPLE.length&255),tx,2,1,false));
                add(Ddcmp.frame(Ddcmp.concat(Ddcmp.bytes(0x99,0),SAMPLE),tx,3,1,true));return;
            }
            if(Ddcmp.u(b[0])==0x81&&Ddcmp.u(b[9])==0xff){assertTrue("Save before FINISH",saved);finishSeen=true;}
            super.write(b);
        }
    }
    @Test public void collectionSavesBeforeFinish()throws Exception{
        CollectSim s=new CollectSim();
        Ddcmp.CollectionResult r=new Ddcmp(s,1,x->{}).collectAudit(false,data->{assertArrayEquals(SAMPLE,data);s.saved=true;});
        assertTrue(r.confirmed);assertTrue(s.finishSeen);assertEquals(Arrays.asList(0xe0,0xe2,0xff),s.commands);
    }
    @Test public void collectionStorageFailureNeverFinishes()throws Exception{
        CollectSim s=new CollectSim();
        try{new Ddcmp(s,1,x->{}).collectAudit(false,data->{throw new IOException("Disk full");});fail("Expected storage failure");}catch(IOException ex){assertEquals("Disk full",ex.getMessage());}
        assertFalse(s.finishSeen);assertEquals(Arrays.asList(0xe0,0xe2),s.commands);
    }
    @Test public void fastConfigurationFixedReadOnly()throws Exception{Sim s=new Sim(false,false,false);assertArrayEquals(SAMPLE,new Ddcmp(s,1,x->{}).readConfigAudit(false));assertEquals(Arrays.asList(0xe0,0xe2,0xff),s.commands);}
    @Test public void readKnownLength()throws Exception{Sim s=new Sim(false,false,false);assertArrayEquals(SAMPLE,new Ddcmp(s,1,x->{}).readAudit());assertEquals(Arrays.asList(0xe0,0xe2,0xff),s.commands);}
    @Test public void readUnknownLength()throws Exception{assertArrayEquals(SAMPLE,new Ddcmp(new Sim(false,true,false),1,x->{}).readAudit());}
    @Test public void readAlternateLengthOrder()throws Exception{assertArrayEquals(SAMPLE,new Ddcmp(new Sim(false,false,true),1,x->{}).readAudit());}
    @Test public void accessRejected()throws Exception{Sim s=new Sim(true,false,false);try{new Ddcmp(s,1,x->{}).readAudit();fail("Expected rejection");}catch(IOException e){assertTrue(e.getMessage().contains("rejected"));}assertEquals(Arrays.asList(0xe0),s.commands);}

    @Test public void lc1DeltaPayload() throws Exception {
        byte[] original=("ID1*12345678\r\nID4*0*1008\r\nLA1*0*3*50*0*0\r\nLA1*1*3*50*0*0\r\n").getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        java.util.List<PricePlan.Row> desired=java.util.Collections.singletonList(new PricePlan.Row(3,103,new java.math.BigDecimal("10"),new java.math.BigDecimal("50")));
        java.util.List<PricePlan.Row> delta=PriceConfiguration.changes(desired,original);
        String payload=new String(PriceConfiguration.buildBanks(delta,original),java.nio.charset.StandardCharsets.US_ASCII);
        assertTrue(payload.contains("LC1*0*3*10\r\n"));
        assertFalse(payload.contains("LC1*1*3*"));
        assertFalse(payload.contains("PC7*"));
        assertTrue(payload.contains("SE*4*0001"));
    }


 @Test public void singleDualBankAndAssetEncoding()throws Exception{
  byte[] a="ID4*0*1008\r\nLA1*0*3*50\r\n".getBytes(StandardCharsets.US_ASCII);
  byte[] b="ID4*0*1008\r\nLA1*0*3*50\r\nLA1*1*3*60\r\n".getBytes(StandardCharsets.US_ASCII);
  assertEquals(1,PriceRead.parse(a,false).bankMask());assertEquals(3,PriceRead.parse(b,false).bankMask());
  java.util.List<PricePlan.Row> rows=java.util.Collections.singletonList(new PricePlan.Row(3,103,new java.math.BigDecimal("70"),null));
  String payload=new String(PriceConfiguration.withAsset(PriceConfiguration.buildDirect(rows),"0","123456"),StandardCharsets.US_ASCII);
  assertTrue(payload.contains("LC1*0*3*70"));assertFalse(payload.contains("LC1*1*"));assertTrue(payload.contains("IC1*0*****123456\r\n"));
 }

 @Test public void partialSingleBankReadback(){
   java.util.List<PricePlan.Row> rows=java.util.Collections.singletonList(new PricePlan.Row(3,103,new java.math.BigDecimal("30"),new java.math.BigDecimal("30")));
   byte[] after="ID4*0*1008\r\nLA1*0*3*30*0*0\r\n".getBytes(StandardCharsets.US_ASCII);
   PriceConfiguration.Verification v=PriceConfiguration.inspectPrices(rows,after);assertEquals(1,v.verified);assertEquals(1,v.missing);assertEquals(0,v.mismatch);assertFalse(v.complete());
 }

 @Test public void newSelectionIsNotDiscarded()throws Exception{
   byte[] before="ID4*0*1008\r\nLA1*0*3*30\r\n".getBytes(StandardCharsets.US_ASCII);
   java.util.List<PricePlan.Row> entries=java.util.Arrays.asList(new PricePlan.Row(3,103,new java.math.BigDecimal("30"),null),new PricePlan.Row(4,104,new java.math.BigDecimal("40"),null));
   java.util.List<PricePlan.Row> delta=PriceConfiguration.requestedChanges(entries,before);assertEquals(1,delta.size());assertEquals(4,delta.get(0).cash);assertFalse(PriceConfiguration.baselineCovers(delta,before));assertTrue(new String(PriceConfiguration.buildDirect(delta),StandardCharsets.US_ASCII).contains("LC1*0*4*40"));
 }

    @Test public void clockE1PreservesMachineIdentity()throws Exception{
        byte[] id=Ddcmp.concat(Ddcmp.bytes(0x88,0xe0,1,0,0,0,0),"00000000".getBytes(StandardCharsets.US_ASCII));
        byte[] body=Ddcmp.clockProgramBody(id,java.time.LocalDateTime.of(2026,12,15,9,48,28));
        assertArrayEquals(Ddcmp.concat(Ddcmp.bytes(0x77,0xe1,0,0,0,0,0,0x15,0x12,0x26,0x09,0x48,0x28,0,0,0x0b),"00000000".getBytes(StandardCharsets.US_ASCII)),body);
        id[3]=1;try{Ddcmp.clockProgramBody(id,java.time.LocalDateTime.now());fail("Must not change access codes");}catch(IOException expected){}
    }
    @Test public void clockAndBothBankPayloadUsesOriginalIndexes()throws Exception{
        java.time.LocalDateTime time=java.time.LocalDateTime.of(2026,12,15,9,48,28);
        List<PricePlan.Row> rows=Arrays.asList(new PricePlan.Row(3,103,new java.math.BigDecimal("35"),new java.math.BigDecimal("40")));
        byte[] p=PriceConfiguration.withClock(PriceConfiguration.buildDirect(rows),time);
        String s=new String(p,StandardCharsets.US_ASCII);
        assertTrue(s.contains("LC1*0*3*35\r\nLC1*1*3*40\r\nIC5*261215*0948*28\r\n"));
        int st=s.indexOf("ST*"),end=s.indexOf("G85*");
        assertEquals(String.format(java.util.Locale.ROOT,"%04X",Ddcmp.crc(p,st,end-st)),s.substring(end+4,end+8));
        assertTrue(s.contains("SE*6*0001"));
        assertFalse(PriceConfiguration.clockNear("EA3*0*090123*1717\r\n".getBytes(StandardCharsets.US_ASCII),time));
    }

    @Test public void crcRetriesPreserveOriginalSequenceAndRecover()throws Exception{
        class RetryLink implements Ddcmp.Link{
            final Deque<Byte> queue=new ArrayDeque<>();byte[] good;int nacks;long lastRead;
            void add(byte[] b){for(byte v:b)queue.add(v);}
            void corrupt(){byte[] b=good.clone();b[12]^=0x20;add(b);}
            public void write(byte[] b)throws IOException{
                if(Ddcmp.u(b[0])==5){
                    int cmd=Ddcmp.u(b[1]);
                    if(cmd==6)add(Ddcmp.control(7,0,1));
                    if(cmd==2){
                        assertEquals(2,Ddcmp.u(b[3]));
                        assertTrue("NACK must allow optical turnaround",(System.nanoTime()-lastRead)/1000000>=30);
                        nacks++;if(nacks<6)corrupt();else add(good);
                    }
                    return;
                }
                int cmd=Ddcmp.u(b[9]),tx=Ddcmp.u(b[4]);
                if(cmd==0xe0)add(Ddcmp.frame(Ddcmp.bytes(0x88,0xe0,1),tx,1,1,false));
                else if(cmd==0xe2){
                    add(Ddcmp.frame(Ddcmp.bytes(0x88,0xe2,1,2,1,0,0,SAMPLE.length>>>8,SAMPLE.length&255),tx,2,1,false));
                    good=Ddcmp.frame(Ddcmp.concat(Ddcmp.bytes(0x99,0),SAMPLE),tx,3,1,false);corrupt();
                }else if(cmd==0xff)add(Ddcmp.control(1,tx,1));
                else throw new IOException("Unexpected command");
            }
            public int read(byte[] b,int timeout){int n=Math.min(7,queue.size());for(int i=0;i<n;i++)b[i]=queue.remove();if(n>0)lastRead=System.nanoTime();return n;}
        }
        RetryLink link=new RetryLink();
        assertArrayEquals(SAMPLE,new Ddcmp(link,1,x->{}).readAudit());
        assertEquals(6,link.nacks);
    }
}
