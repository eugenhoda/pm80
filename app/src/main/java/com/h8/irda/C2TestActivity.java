package com.h8.irda;

import android.app.*;
import android.content.*;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.hardware.usb.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import com.hoho.android.usbserial.driver.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.nio.charset.StandardCharsets;
import java.util.zip.*;

public final class C2TestActivity extends Activity {
    static final int BG=0xff101820,PANEL=0xff1c2a36,GREEN=0xff36d6a3,WHITE=0xffe8f0f5;
    static final String PERM="com.h8.c2test.USB_PERMISSION";
    static final int EXPORT=77;
    final ExecutorService worker=Executors.newSingleThreadExecutor();
    final Map<Integer,byte[]> lists=new LinkedHashMap<>(),who=new LinkedHashMap<>();
    final Map<Integer,String> outcomes=new LinkedHashMap<>();
    final ByteArrayOutputStream wire=new ByteArrayOutputStream();
    final StringBuilder trace=new StringBuilder();
    UsbManager manager; UsbDevice waiting;
    LinearLayout root; TextView status,usb,live; ScrollView liveScroll;
    AlertDialog progress; CheckBox dump; Button read,export;
    volatile boolean cancelled; boolean busy,dead,queued; long lastUi;
    byte[] exportBytes;
    final BroadcastReceiver receiver=new BroadcastReceiver(){
        public void onReceive(Context c,Intent i){
            if(!PERM.equals(i.getAction())||waiting==null)return;
            UsbDevice d=waiting;waiting=null;
            if(manager.hasPermission(d)&&!cancelled)start(d);else finish("USB permission denied / cancelled");
        }
    };
    @Override public void onCreate(Bundle b){super.onCreate(b);manager=(UsbManager)getSystemService(USB_SERVICE);
        IntentFilter f=new IntentFilter(PERM);if(Build.VERSION.SDK_INT>=33)registerReceiver(receiver,f,Context.RECEIVER_NOT_EXPORTED);else registerReceiver(receiver,f);
        home();
    }
    int dp(int n){return (int)(n*getResources().getDisplayMetrics().density+.5f);}
    GradientDrawable shape(int color){GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(16));return g;}
    TextView text(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextColor(color);t.setTextSize(size);t.setPadding(dp(10),dp(8),dp(10),dp(8));return t;}
    void base(){ScrollView sc=new ScrollView(this);sc.setFillViewport(true);root=new LinearLayout(this);root.setOrientation(1);root.setPadding(dp(16),dp(14),dp(16),dp(20));root.setBackgroundColor(BG);sc.addView(root);setContentView(sc);}
    Button button(String s,boolean primary,Runnable action){Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setTextSize(16);b.setTextColor(primary?BG:WHITE);b.setBackground(shape(primary?GREEN:PANEL));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(52));p.bottomMargin=dp(9);root.addView(b,p);b.setOnClickListener(v->action.run());return b;}
    void home(){base();TextView title=text("C2 TEST",29,GREEN);title.setTypeface(null,Typeface.BOLD);root.addView(title);root.addView(text("v1 · Currenza C2 engineering reader",14,WHITE));
        usb=text("USB adapters: "+manager.getDeviceList().size(),14,WHITE);root.addView(usb);status=text(outcomes.isEmpty()?"Ready to read":resultText(),15,GREEN);root.addView(status);
        read=button("READ ALL INFORMATION",true,()->request());
        dump=new CheckBox(this);dump.setText("Include experimental List 50 dump");dump.setTextColor(WHITE);root.addView(dump);root.addView(text("List 50: counter-reset behavior not guaranteed. Use only on a test C2.",12,0xffa6b7c0));
        for(String name:new String[]{"Device","Currency","Audit module","Tubes / coins","Prices","Firmware","Native blocks","All records"})button(name,false,()->{if(!busy)detail(name);});
        export=button("EXPORT FULL CAPTURE",false,()->export());export.setEnabled(!outcomes.isEmpty());
        button("Communication logs",false,()->{if(!busy)logs();});
    }
    void detail(String name){base();button("‹ Back",false,()->home());root.addView(text(name,25,GREEN));TextView value=text(C2Discovery.section(name,lists,who),15,WHITE);value.setTextIsSelectable(true);root.addView(value);}
    void logs(){String value; synchronized(trace){value=trace.toString();}ScrollView sc=new ScrollView(this);TextView t=text(value,12,GREEN);t.setTypeface(Typeface.MONOSPACE);t.setTextIsSelectable(true);sc.addView(t);new AlertDialog.Builder(this).setTitle("TX/RX logs").setView(sc).setPositiveButton("Close",null).show();}
    String resultText(){StringBuilder s=new StringBuilder();for(Map.Entry<Integer,String> x:outcomes.entrySet())s.append("List ").append(x.getKey()).append(": ").append(x.getValue()).append('\n');return s.toString().trim();}
    void request(){if(busy)return;List<UsbDevice> ds=new ArrayList<>(manager.getDeviceList().values());if(ds.size()!=1){status.setText("Connect exactly one USB IrDA adapter");return;}boolean experimental=dump.isChecked();if(experimental)new AlertDialog.Builder(this).setTitle("Experimental dump").setMessage("List 50 may affect audit counters on some firmware. Continue only on a test device.").setNegativeButton("Cancel",null).setPositiveButton("Read",(x,y)->begin(ds.get(0),true)).show();else begin(ds.get(0),false);}
    boolean include50;
    void begin(UsbDevice d,boolean experimental){if(busy)return;include50=experimental;busy=true;cancelled=false;read.setEnabled(false);export.setEnabled(false);lists.clear();who.clear();outcomes.clear();synchronized(trace){trace.setLength(0);queued=false;lastUi=0;}wire.reset();
        LinearLayout p=new LinearLayout(this);p.setOrientation(1);p.setPadding(dp(12),dp(10),dp(12),dp(10));ProgressBar ring=new ProgressBar(this);p.addView(ring,new LinearLayout.LayoutParams(-1,dp(36)));live=text("Connecting...",12,GREEN);live.setTypeface(Typeface.MONOSPACE);liveScroll=new ScrollView(this);liveScroll.addView(live);p.addView(liveScroll,new LinearLayout.LayoutParams(-1,dp(250)));
        progress=new AlertDialog.Builder(this).setTitle("Reading C2").setView(p).setCancelable(false).setNegativeButton("STOP",null).create();progress.show();progress.getButton(-2).setOnClickListener(v->{cancelled=true;progress.getButton(-2).setEnabled(false);if(waiting!=null){waiting=null;finish("Cancelled");}});
        if(manager.hasPermission(d))start(d);else{waiting=d;try{manager.requestPermission(d,PendingIntent.getBroadcast(this,0,new Intent(PERM).setPackage(getPackageName()),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE));}catch(Exception ex){waiting=null;finish(ex.toString());}}
    }
    void log(String msg){synchronized(trace){trace.append(msg).append('\n');if(trace.length()>1000000)trace.delete(0,trace.length()-800000);long now=SystemClock.elapsedRealtime();if(queued||now-lastUi<180)return;queued=true;lastUi=now;}runOnUiThread(()->{String s;synchronized(trace){queued=false;s=trace.substring(Math.max(0,trace.length()-10000));}if(live!=null){live.setText(s);liveScroll.post(()->{if(liveScroll!=null)liveScroll.fullScroll(View.FOCUS_DOWN);});}});}
    void capture(String direction,byte[] b,int n)throws IOException{if(wire.size()>8*1024*1024)throw new IOException("Capture size limit reached");wire.write((direction+" "+Ddcmp.hex(Arrays.copyOf(b,n),n)+"\n").getBytes(StandardCharsets.US_ASCII));}
    void start(UsbDevice d){worker.submit(()->{UsbDeviceConnection conn=null;ArkIrda ark=null;UsbSerialPort serial=null;String result="Read finished";try{
        conn=manager.openDevice(d);if(conn==null)throw new IOException("USB open failed");
        if(ArkIrda.matches(d)){ark=new ArkIrda(conn,this::log);ark.open(d,2400);}else{UsbSerialDriver driver=UsbSerialProber.getDefaultProber().probeDevice(d);if(driver==null||driver.getPorts().isEmpty())throw new IOException("Unsupported USB adapter");serial=driver.getPorts().get(0);serial.open(conn);serial.setParameters(2400,8,UsbSerialPort.STOPBITS_1,UsbSerialPort.PARITY_NONE);}
        final ArkIrda opt=ark;final UsbSerialPort port=serial;
        Ddcmp.Link link=new Ddcmp.Link(){
            public void rate(int rate)throws IOException{if(cancelled)throw new InterruptedIOException("Cancelled");if(opt!=null)opt.setRate(rate);else port.setParameters(rate,8,UsbSerialPort.STOPBITS_1,UsbSerialPort.PARITY_NONE);}
            public void write(byte[] b)throws IOException{if(cancelled)throw new InterruptedIOException("Cancelled");C2Discovery.checkRequest(b);capture("TX",b,b.length);if(opt!=null)opt.write(b,2000);else port.write(b,2000);}
            public int read(byte[] b,int timeout)throws IOException{if(cancelled)throw new InterruptedIOException("Cancelled");int n=opt!=null?opt.read(b,timeout):port.read(b,timeout);if(n>0)capture("RX",b,n);return n;}
        };
        int[] requested=include50?new int[]{2,64,50}:new int[]{2,64};
        for(int list:requested){if(cancelled)throw new InterruptedIOException("Cancelled");log("=== LIST "+list+" ===");try{
            link.rate(2400);byte[] data;
            try{data=new Ddcmp(link,1,this::log).discover(list,true,b->who.put(list,b));}
            catch(Ddcmp.NoStackException ex){log("Fallback to 2400");link.rate(2400);Thread.sleep(2500);data=new Ddcmp(link,1,this::log).discover(list,false,b->who.put(list,b));}
            lists.put(list,data);outcomes.put(list,"Received "+data.length+" bytes");
        }catch(InterruptedIOException ex){throw ex;}catch(IOException ex){outcomes.put(list,"Unavailable: "+ex.getMessage());log("List "+list+" unavailable: "+ex.getMessage());}
        if(list!=requested[requested.length-1]){link.rate(2400);Thread.sleep(2500);}
        }
    }catch(Exception ex){result="Stopped / error: "+ex.getMessage();log(result);}finally{try{if(serial!=null)serial.close();}catch(Exception ignored){}if(ark!=null)ark.close();if(conn!=null)conn.close();final String message=result;runOnUiThread(()->finish(message));}});}
    void finish(String message){if(dead)return;busy=false;waiting=null;if(progress!=null){progress.dismiss();progress=null;}live=null;liveScroll=null;if(outcomes.isEmpty())outcomes.put(0,message);home();status.setText(message+"\n"+resultText());}
    void export(){if(busy||outcomes.isEmpty())return;try{ByteArrayOutputStream out=new ByteArrayOutputStream();try(ZipOutputStream z=new ZipOutputStream(out)){entry(z,"results.txt",resultText().getBytes(StandardCharsets.UTF_8));for(Map.Entry<Integer,byte[]> x:lists.entrySet())entry(z,"list-"+x.getKey()+".eva",x.getValue());for(Map.Entry<Integer,byte[]> x:who.entrySet())entry(z,"who-"+x.getKey()+".bin",x.getValue());entry(z,"wire.txt",wire.toByteArray());synchronized(trace){entry(z,"logs.txt",trace.toString().getBytes(StandardCharsets.UTF_8));}for(String s:new String[]{"Device","Currency","Audit module","Tubes / coins","Prices","Firmware","Native blocks"})entry(z,s.replaceAll("[^A-Za-z]+","-")+".txt",C2Discovery.section(s,lists,who).getBytes(StandardCharsets.UTF_8));}exportBytes=out.toByteArray();startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/zip").addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,"C2_TEST_"+System.currentTimeMillis()+".zip"),EXPORT);}catch(Exception ex){status.setText(ex.toString());}}
    static void entry(ZipOutputStream z,String name,byte[] data)throws IOException{z.putNextEntry(new ZipEntry(name));z.write(data);z.closeEntry();}
    @Override protected void onActivityResult(int req,int result,Intent data){super.onActivityResult(req,result,data);if(req==EXPORT&&result==RESULT_OK&&data!=null&&exportBytes!=null)try(OutputStream out=getContentResolver().openOutputStream(data.getData())){if(out==null)throw new IOException("Cannot open export");out.write(exportBytes);Toast.makeText(this,"Capture saved",Toast.LENGTH_SHORT).show();}catch(Exception ex){Toast.makeText(this,ex.toString(),Toast.LENGTH_LONG).show();}finally{exportBytes=null;}}
    @Override public void onBackPressed(){if(busy)return;home();}
    @Override protected void onDestroy(){dead=true;cancelled=true;worker.shutdownNow();if(progress!=null)progress.dismiss();try{unregisterReceiver(receiver);}catch(Exception ignored){}super.onDestroy();}
}
