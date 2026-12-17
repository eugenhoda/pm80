package com.h8.irda;

import android.app.*;
import android.content.*;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.hardware.usb.*;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import com.hoho.android.usbserial.driver.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.*;

public class MainActivity extends Activity {
    private static final String PERMISSION="com.h8.irda.USB_PERMISSION";
    private static final int SAVE=41, OPEN=42, LOG=43, RAW=44, JSON=45, FIRMWARE=46, CONFIG_EXPORT=47;
    private static final int BG=0xff101820, PANEL=0xff1c2a36, GREEN=0xff36d6a3, WHITE=0xffe8f0f5;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final ExecutorService networkWorker=Executors.newSingleThreadExecutor(); private long lookupGeneration=0;
    private UsbManager manager; private UsbDevice awaiting;
    private TextView status, result, diagnostic, info, liveTrace, writeTrace; private ScrollView liveScroll, writeScroll; private Button read, auditReader, stop, save, open, logButton, rawButton; private boolean collectionRequested, readerOnlyAudit;
    private final TextView[] tabLabels=new TextView[4];private final PriceEditor.Glyph[] tabIcons=new PriceEditor.Glyph[4];private LinearLayout readPage,writePage,filesPage,settingsPage,matchPanel; private TextView clientText,pricePreview,settingsStatus; private EditText clientInput; private PriceEditor priceEditor; private List<PricePlan.Row> programming; private boolean readingPrices; private byte[] priceConfiguration; private int priceDeviceId=-1; private boolean directProgramming; private boolean syncClock,clockOnly,deviceInfoRead; private Spinner operators; private Button refreshMatch; private AuditStore store; private ServerTransfer.Config config; private ServerTransfer.Snapshot snapshot; private volatile AuditStore.Entry currentEntry; private long lastLog; private boolean logUiQueued; private ProgressBar progress; private Spinner baud, mode; private LinearLayout root;
    private AlertDialog operationDialog;private TextView operationTrace,operationTitle;private ScrollView operationScroll;private boolean busy=false, waiting=false; private volatile boolean cancelled=false; private volatile byte[] audit,rawBytes; private volatile Future<?> task;
    private final StringBuilder trace=new StringBuilder(); private byte[] pendingSave; private boolean destroyed=false;
    private final BroadcastReceiver receiver=new BroadcastReceiver(){@Override public void onReceive(Context c, Intent i){
        String a=i.getAction(); if(PERMISSION.equals(a)){UsbDevice d=awaiting; if(!waiting||d==null)return; awaiting=null;waiting=false;
            if(manager.hasPermission(d))start(d);else{resetPendingOperation();setBusy(false);setStatus("USB permission denied",false);}}
        else if(UsbManager.ACTION_USB_DEVICE_DETACHED.equals(a)){UsbDevice d=i.getParcelableExtra(UsbManager.EXTRA_DEVICE); if(busy&&d!=null&&activeId==d.getDeviceId()){cancelled=true; if(waiting){waiting=false;awaiting=null;resetPendingOperation();setBusy(false);}setStatus("USB disconnected",false);} refreshDevices();}
        else if(UsbManager.ACTION_USB_DEVICE_ATTACHED.equals(a))refreshDevices();
    }};
    private int activeId=-1; private int configReadAdapter=-1; private java.time.LocalDateTime pendingClock;private String pendingAsset; private String assetSerial,expectedWho; private byte[] operationBefore; private volatile String configWho="";
    @Override public void onCreate(Bundle state){super.onCreate(state);manager=(UsbManager)getSystemService(USB_SERVICE);store=new AuditStore(this);restoreConfig();buildUI();
        IntentFilter p=new IntentFilter(PERMISSION); IntentFilter d=new IntentFilter();d.addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED);d.addAction(UsbManager.ACTION_USB_DEVICE_DETACHED);
        if(Build.VERSION.SDK_INT>=33){registerReceiver(receiver,p,Context.RECEIVER_NOT_EXPORTED);registerReceiver(receiver,d,Context.RECEIVER_NOT_EXPORTED);}else{registerReceiver(receiver,p);registerReceiver(receiver,d);}refreshDevices();if(priceEditor.restoreSession())nav(1);}
    private int dp(int n){return (int)(n*getResources().getDisplayMetrics().density+0.5f);}
    private GradientDrawable shape(int c){GradientDrawable g=new GradientDrawable();g.setColor(c);g.setCornerRadius(dp(13));return g;}
    private TextView text(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setPadding(dp(2),dp(5),dp(2),dp(5));t.setTextIsSelectable(true);return t;}
    private void add(View v){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(9);root.addView(v,p);}
    private Button button(String title,boolean primary){Button b=new Button(this);b.setText(title);b.setAllCaps(false);b.setTextSize(16);b.setMinHeight(dp(52));b.setTextColor(primary?BG:WHITE);b.setBackground(shape(primary?GREEN:PANEL));return b;}
    private Spinner spinner(String[] values){Spinner s=new Spinner(this);ArrayAdapter<String> a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,values);a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);s.setAdapter(a);return s;}
    private LinearLayout page(LinearLayout parent){LinearLayout p=new LinearLayout(this);p.setOrientation(1);parent.addView(p,new LinearLayout.LayoutParams(-1,-2));return p;}
    private void nav(int which){if(busy)return;if(priceEditor!=null&&which!=1)priceEditor.captureDraft();LinearLayout[] ps={readPage,writePage,filesPage,settingsPage};for(int i=0;i<ps.length;i++)ps[i].setVisibility(i==which?View.VISIBLE:View.GONE);for(int i=0;i<4;i++){if(tabLabels[i]!=null){int c=i==which?GREEN:0xff82949e;tabLabels[i].setTextColor(c);tabIcons[i].color=c;tabIcons[i].invalidate();}}if(which==2)renderFiles();if(which==3){String tail;synchronized(trace){tail=trace.substring(Math.max(0,trace.length()-12000));}diagnostic.setText(tail.isEmpty()?"No communication yet.":tail);}}
    private void buildUI(){LinearLayout shell=new LinearLayout(this);shell.setOrientation(1);shell.setBackgroundColor(BG);setContentView(shell);LinearLayout header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);header.setPadding(dp(14),dp(8),dp(14),dp(8));ImageView logo=new ImageView(this);logo.setImageResource(R.drawable.h8_logo);header.addView(logo,new LinearLayout.LayoutParams(dp(48),dp(48)));header.addView(text("Configuration Studio",18,WHITE));shell.addView(header);ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);shell.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));LinearLayout content=new LinearLayout(this);content.setOrientation(1);content.setPadding(dp(14),dp(10),dp(14),dp(16));scroll.addView(content);readPage=page(content);writePage=page(content);filesPage=page(content);settingsPage=page(content);root=readPage;
        info=text("",12,WHITE);info.setBackground(shape(PANEL));add(info);status=text("",15,GREEN);add(status);
        read=button("AUDIT COLLECTION",true);read.setOnClickListener(v->{
            if(busy)return;
            String warning="Collect and reset the C2 interim counters after a successful transfer. Lifetime totals and tube inventory are retained.";
            for(AuditStore.Entry e:store.list())if(e.get("collectionStatus").equals("FINISH_PENDING_OR_UNKNOWN")){warning+="\n\nAn earlier collection has unconfirmed FINISH. Check it with AUDIT READER before another collection on that C2.";break;}
            new AlertDialog.Builder(this).setTitle("AUDIT COLLECTION").setMessage(warning).setNegativeButton("Cancel",null).setPositiveButton("COLLECT",(dlg,w)->choose(true)).show();
        });add(read);
        auditReader=button("AUDIT READER · WITHOUT RESET",false);auditReader.setOnClickListener(v->choose(false));add(auditReader);progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);progress.setIndeterminate(true);progress.setVisibility(View.GONE);add(progress);
        stop=button("Ndalo",false);stop.setVisibility(View.GONE);stop.setOnClickListener(v->{cancelled=true;if(waiting){waiting=false;awaiting=null;setBusy(false);setStatus("Anuluar",false);}else setStatus("Duke ndaluar…",false);});add(stop);
        liveScroll=new ScrollView(this);liveScroll.setBackground(shape(PANEL));liveTrace=text("TX/RX · gati",12,GREEN);liveTrace.setTypeface(Typeface.MONOSPACE);liveScroll.addView(liveTrace);liveScroll.setVisibility(View.GONE);
        matchPanel=page(readPage);matchPanel.setPadding(dp(10),dp(8),dp(10),dp(8));matchPanel.setBackground(shape(PANEL));matchPanel.setVisibility(View.GONE);root=matchPanel;clientText=text("",18,WHITE);add(clientText);clientInput=field(matchPanel,"Emri i klientit (opsional)","",false);add(text("Operatori",14,WHITE));operators=spinner(new String[]{});add(operators);refreshMatch=button("Rifresko GD",false);refreshMatch.setOnClickListener(v->lookup());add(refreshMatch);result=text("",14,GREEN);add(result);save=button("RUAJ AUDITIN",true);save.setEnabled(false);save.setOnClickListener(v->saveCurrent());add(save);
        root=writePage;priceEditor=new PriceEditor(this,writePage,()->pick(JSON),()->{nav(2);},this::programPrices,this::readPrices,this::resetPriceSession,this::syncClockNow,this::readDeviceInfo);writeScroll=new ScrollView(this);writeScroll.setBackground(shape(PANEL));writeTrace=text("TX/RX · gati",12,GREEN);writeTrace.setTypeface(Typeface.MONOSPACE);writeScroll.addView(writeTrace);priceEditor.attachLogs(writeScroll);priceEditor.logAction=this::openLogs;priceEditor.combinedWrite=this::programCombined;priceEditor.blockedWrite=this::logBlockedConfiguration;priceEditor.firmwareImport=()->pick(FIRMWARE);priceEditor.exportConfig=(bytes,ext)->saveFile(bytes,CONFIG_EXPORT,ext,ext.equals(".json")?"application/json":"application/octet-stream");pricePreview=text("",15,WHITE);
        root=settingsPage;add(text("Konfigurimi i serverit",21,GREEN));Button setup=button("Konfiguro lidhjen",true);setup.setOnClickListener(v->settings());add(setup);settingsStatus=text("",14,WHITE);add(settingsStatus);Button credentials=button("Autentikimi SMB (nëse kërkohet)",false);credentials.setOnClickListener(v->credentials(null));add(credentials);Button test=button("Testo lidhjen",false);test.setOnClickListener(v->testConnection());add(test);
        add(text("Advanced / diagnostics",16,GREEN));mode=spinner(new String[]{"DDCMP read-only","Passive serial capture"});add(mode);baud=spinner(new String[]{"AUTO","2400","9600","19200","4800","38400","115200"});baud.setSelection(0);add(baud);diagnostic=text("No communication yet.",12,WHITE);diagnostic.setTypeface(Typeface.MONOSPACE);Button viewLog=button("View communication logs",false);viewLog.setOnClickListener(v->openLogs());add(viewLog);logButton=button("SAVE diagnostic log",false);logButton.setOnClickListener(v->{byte[] bytes;synchronized(trace){bytes=trace.toString().getBytes(StandardCharsets.UTF_8);}saveFile(bytes,LOG,".txt","text/plain");});add(logButton);rawButton=button("SAVE raw capture (.bin)",false);rawButton.setEnabled(false);rawButton.setOnClickListener(v->saveFile(rawBytes,RAW,".bin","application/octet-stream"));add(rawButton);
        LinearLayout bottom=new LinearLayout(this);bottom.setPadding(dp(6),dp(6),dp(6),dp(5));bottom.setBackgroundColor(0xff14202a);String[] tabs={"Read","Config","Files","Settings"},icons={"scan","sliders","folder","settings"};for(int i=0;i<tabs.length;i++){final int n=i;LinearLayout bt=new LinearLayout(this);bt.setOrientation(1);bt.setGravity(Gravity.CENTER);tabIcons[i]=new PriceEditor.Glyph(this,icons[i],0xff82949e);bt.addView(tabIcons[i],new LinearLayout.LayoutParams(dp(26),dp(26)));tabLabels[i]=text(tabs[i],12,0xff82949e);tabLabels[i].setTextIsSelectable(false);tabLabels[i].setPadding(0,dp(2),0,0);bt.addView(tabLabels[i]);bt.setContentDescription(tabs[i]);bt.setFocusable(true);bt.setOnClickListener(v->nav(n));bottom.addView(bt,new LinearLayout.LayoutParams(0,dp(55),1));}shell.addView(bottom);open=button("Hap EVA",false);nav(0);}
    private void pick(int code){Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,code);}
    private EditText field(LinearLayout f,String label,String value,boolean secret){f.addView(text(label,13,WHITE));EditText e=new EditText(this);e.setSingleLine(true);e.setText(value);if(secret)e.setInputType(129);f.addView(e);return e;}
    private void restoreConfig(){SharedPreferences p=getSharedPreferences("server",MODE_PRIVATE);try{config=new ServerTransfer.Config(p.getString("host",""),p.getString("share",""),"","","",p.getInt("mobilePort",0));}catch(Exception ignored){config=null;}}
    private void settings(){if(busy)return;SharedPreferences prefs=getSharedPreferences("server",MODE_PRIVATE);LinearLayout f=new LinearLayout(this);f.setOrientation(1);f.setPadding(dp(16),0,dp(16),0);EditText host=field(f,"IP lokale",prefs.getString("host",""),false),share=field(f,"Path i auditeve",prefs.getString("share",""),false),port=field(f,"Porta GD",prefs.getInt("mobilePort",0)==0?"":Integer.toString(prefs.getInt("mobilePort",0)),false);port.setInputType(2);AlertDialog d=new AlertDialog.Builder(this).setTitle("Konfigurimi i serverit").setView(f).setNegativeButton("Anulo",null).setPositiveButton("Ruaj",null).create();d.setOnShowListener(v->d.getButton(-1).setOnClickListener(w->{try{String h=host.getText().toString(),s=share.getText().toString();ServerTransfer.Config old=config;boolean same=old!=null&&old.host.equals(h.trim());config=new ServerTransfer.Config(h,s,same?old.domain:"",same?old.user:"",same?old.password:"",Integer.parseInt(port.getText().toString().trim()));if(config.mobilePort==0)throw new IllegalArgumentException("Vendosni portën");prefs.edit().putString("host",h).putString("share",s).putInt("mobilePort",config.mobilePort).remove("domain").remove("user").remove("password").remove("port").remove("endpoint").apply();snapshot=null;lookupGeneration++;refreshMatch.setEnabled(true);d.dismiss();settingsStatus.setText("Konfigurimi u ruajt.");}catch(Exception ex){Toast.makeText(this,ex.getMessage(),Toast.LENGTH_LONG).show();}}));d.show();}
    private void credentials(Runnable after){if(busy)return;if(config==null){settings();return;}LinearLayout f=new LinearLayout(this);f.setOrientation(1);f.setPadding(dp(16),0,dp(16),0);EditText u=field(f,"Përdoruesi (DOMAIN\\\\user nëse nevojitet)",config.user,false),p=field(f,"Fjalëkalimi","",true);new AlertDialog.Builder(this).setTitle("Autentikimi Windows / SMB").setView(f).setNegativeButton("Anulo",null).setPositiveButton("Vazhdo",(d,w)->{String user=u.getText().toString().trim(),domain="";int split=user.indexOf(92);if(split>=0){domain=user.substring(0,split);user=user.substring(split+1);}config=new ServerTransfer.Config(config.host,config.share,domain,user,p.getText().toString(),config.mobilePort);if(after!=null)after.run();}).show();}
    private boolean authError(Throwable e){for(Throwable x=e;x!=null;x=x.getCause())if(x instanceof jcifs.smb.SmbAuthException)return true;return false;}
    private void testConnection(){if(busy)return;if(config==null){settings();return;}setBusy(true);settingsStatus.setText("Duke kontrolluar serverin…");final ServerTransfer.Config c=config;worker.submit(()->{try{String http=ConnectionProbe.run(this,c);runOnUiThread(()->{setBusy(false);settingsStatus.setText(http);});}catch(Exception e){runOnUiThread(()->{setBusy(false);settingsStatus.setText("Gabim lidhjeje: "+e.getMessage());});}});}
    private void lookup(){if(busy||audit==null||readerOnlyAudit)return;lookupWorker(audit);}
    private void lookupWorker(byte[] data){final ServerTransfer.Config c=config;final long generation=++lookupGeneration;refreshMatch.setEnabled(false);networkWorker.submit(()->{ServerTransfer.Snapshot found=null;String error="";boolean needsAuth=false;try{if(c!=null)found=ServerTransfer.lookup(c,data);else error="Konfiguroni serverin te Settings";}catch(Exception e){error=e.getMessage();needsAuth=authError(e);}final boolean askAuth=needsAuth;final ServerTransfer.Snapshot snap=found;final String err=error;runOnUiThread(()->{if(destroyed||audit!=data||generation!=lookupGeneration||config!=c)return;refreshMatch.setEnabled(true);snapshot=snap;matchPanel.setVisibility(View.VISIBLE);clientText.setText("Identifikuesi: "+Eva.identityLabel(data)+"\nKlienti: "+(snap==null||snap.client.isEmpty()?"i pakonfirmuar":snap.client));if(snap!=null&&!snap.client.isEmpty())clientInput.setText(snap.client);List<ServerTransfer.Operator> list=snap==null?Collections.emptyList():snap.operators;ArrayAdapter<ServerTransfer.Operator> ad=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,list);ad.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);operators.setAdapter(ad);if(currentEntry==null&&!busy)result.setText(snap==null?"GD: "+err+" · Mund ta ruash lokalisht":"Zgjidh dosjen e operatorit dhe ruaj");});});}
    private void saveCurrent(){if(busy||audit==null)return;if(readerOnlyAudit){saveFile(audit,CONFIG_EXPORT,".EVA","application/octet-stream");return;}if(currentEntry!=null&&currentEntry.sent())return;ServerTransfer.Operator op=(ServerTransfer.Operator)operators.getSelectedItem();String client=clientInput.getText().toString().trim();byte[] data=audit;setBusy(true);worker.submit(()->{try{AuditStore.Entry e=currentEntry!=null?currentEntry:store.save(data,client,op);currentEntry=e;
            if(!client.isEmpty())e.meta.put("client",client);
            if(op!=null){e.meta.put("operator",op.name);e.meta.put("folder",op.folder);}
            store.update(e);store.export(e,data);runOnUiThread(()->result.setText("Ruajtur në telefon"));if(config!=null&&op!=null&&!e.get("collectionStatus").equals("FINISH_PENDING_OR_UNKNOWN")){ServerTransfer.Snapshot live=ServerTransfer.lookup(config,data);boolean valid=false;for(ServerTransfer.Operator o:live.operators)if(o.folder.equals(op.folder)&&o.name.equals(op.name))valid=true;if(!valid)throw new IOException("Klienti ose operatori ka ndryshuar; riprovo");deliver(e,op,data);}else runOnUiThread(()->result.setText("Ruajtur në telefon · në pritje për GD"));}catch(Exception e){runOnUiThread(()->result.setText("Ruajtja/dërgimi: "+e.getMessage()));}finally{runOnUiThread(()->setBusy(false));}});}
    private void deliver(AuditStore.Entry e,ServerTransfer.Operator op,byte[] data)throws Exception{String name=ServerTransfer.send(config,op,data);e.meta.put("sent",true);e.meta.put("serverFile",name);store.update(e);runOnUiThread(()->result.setText("Ruajtur në telefon • Dërguar në GD"));}
    private void renderFiles(){filesPage.removeAllViews();root=filesPage;add(text("Auditët e ruajtur",21,GREEN));Button load=button("Hap EVA nga telefoni",false);load.setOnClickListener(v->pick(OPEN));add(load);priceEditor.addSavedFiles(filesPage,()->nav(1));add(text("Operation logs · ZIP",17,GREEN));File[] captures=OperationCapture.directory(this).listFiles((d,n)->n.endsWith(".zip"));if(captures!=null){Arrays.sort(captures,Comparator.comparingLong(File::lastModified).reversed());for(File capture:captures){Button b=button(capture.getName(),false);b.setOnClickListener(v->{exportOperation(capture);});add(b);}}for(AuditStore.Entry e:store.list()){LinearLayout card=page(filesPage);card.setBackground(shape(PANEL));card.setPadding(dp(10),dp(6),dp(10),dp(6));root=card;add(text(e.get("client").isEmpty()?"Klient i pakonfirmuar":e.get("client"),17,GREEN));add(text(e.get("operator")+" · "+e.get("serial")+"\n"+e.get("filename")+"\n"+(e.sent()?"Dërguar":"Në pritje")+(e.get("collectionStatus").isEmpty()?"":"\n"+e.get("collectionStatus")),13,WHITE));Button view=button("Hap auditin",false);view.setOnClickListener(v->{try{showDetails(store.data(e));}catch(Exception ex){Toast.makeText(this,ex.getMessage(),Toast.LENGTH_LONG).show();}});add(view);Button exportAudit=button("Export EVA",false);exportAudit.setOnClickListener(v->{try{saveFile(store.data(e),CONFIG_EXPORT,".EVA","application/octet-stream");}catch(Exception ex){Toast.makeText(this,ex.getMessage(),Toast.LENGTH_LONG).show();}});add(exportAudit);if(!e.sent()&&!e.get("collectionStatus").equals("FINISH_PENDING_OR_UNKNOWN")){Button resend=button("Ridërgo në GD",true);resend.setOnClickListener(v->retry(e));add(resend);}root=filesPage;add(new View(this));}}
    private void retry(AuditStore.Entry e){if(busy||e.sent())return;if(e.get("collectionStatus").equals("FINISH_PENDING_OR_UNKNOWN")){Toast.makeText(this,"FINISH not confirmed; export the saved audit for reconciliation before GD delivery.",Toast.LENGTH_LONG).show();return;}if(config==null){settings();return;}setBusy(true);worker.submit(()->{try{byte[] data=store.data(e);ServerTransfer.Snapshot snap=ServerTransfer.lookup(config,data);runOnUiThread(()->{setBusy(false);String client=e.get("client");List<ServerTransfer.Operator> choices=new ArrayList<>();for(ServerTransfer.Operator o:snap.operators)if(e.get("folder").isEmpty()||o.folder.equals(e.get("folder")))choices.add(o);if(choices.isEmpty()){Toast.makeText(this,"Dosja e operatorit nuk u gjet",Toast.LENGTH_LONG).show();return;}String[] names=choices.stream().map(Object::toString).toArray(String[]::new);new AlertDialog.Builder(this).setTitle(client+" · Zgjidh operatorin").setItems(names,(d,i)->{ServerTransfer.Operator op=choices.get(i);setBusy(true);worker.submit(()->{try{e.meta.put("client",client);e.meta.put("operator",op.name);e.meta.put("folder",op.folder);store.update(e);store.export(e,data);deliver(e,op,data);runOnUiThread(()->Toast.makeText(this,"Dërguar në GD",Toast.LENGTH_SHORT).show());}catch(Exception ex){runOnUiThread(()->Toast.makeText(this,"Gabim: "+ex.getMessage(),Toast.LENGTH_LONG).show());}finally{runOnUiThread(()->{setBusy(false);if(filesPage.getVisibility()==View.VISIBLE)renderFiles();});}});}).show();});}catch(Exception ex){runOnUiThread(()->{setBusy(false);Toast.makeText(this,ex.getMessage(),Toast.LENGTH_LONG).show();});}});}
    private void showDetails(byte[] data){ScrollView sc=new ScrollView(this);LinearLayout p=new LinearLayout(this);p.setOrientation(1);p.setPadding(dp(12),dp(8),dp(12),dp(8));sc.addView(p);String summary=Eva.summary(data).replace("Payment identifiers","Identifikuesit").replace("Machine serial","Seriali").replace("SALES (raw EVA units)","SHITJE (njësitë EVA)").replace("SELECTIONS","LINJAT").replace("Selection","Linja").replace("Price","Çmimi");p.addView(text(summary,14,WHITE));Button events=button("Historiku i ngjarjeve",false);p.addView(events);TextView ev=text(Eva.events(data),12,WHITE);ev.setVisibility(View.GONE);p.addView(ev);events.setOnClickListener(v->ev.setVisibility(ev.getVisibility()==View.VISIBLE?View.GONE:View.VISIBLE));new AlertDialog.Builder(this).setTitle("Detajet e auditit").setView(sc).setPositiveButton("Mbyll",null).show();}
    private String describe(UsbDevice d){return String.format(Locale.ROOT,"%04X:%04X  %s",d.getVendorId(),d.getProductId(),d.getProductName()==null?"USB device":d.getProductName());}
    private void refreshDevices(){if(destroyed)return;Map<String,UsbDevice> ds=manager.getDeviceList();StringBuilder s=new StringBuilder();for(UsbDevice d:ds.values())s.append(describe(d)).append('\n');info.setText(ds.isEmpty()?"No USB devices detected":s.toString().trim());if(!busy)setStatus(ds.isEmpty()?"Connect USB IrDA via OTG":"USB detected • press Read",!ds.isEmpty());}
    private void setStatus(String s,boolean ok){if(destroyed)return;status.setText(s);status.setTextColor(ok?GREEN:0xffffbc83);}
    private void setBusy(boolean b){if(destroyed)return;busy=b;if(!b)closeOperation();if(priceEditor!=null)priceEditor.setBusy(b);if(!b&&liveTrace!=null){String tail;synchronized(trace){tail=trace.substring(Math.max(0,trace.length()-1800));}if(!tail.isEmpty()){liveTrace.setText(tail);writeTrace.setText(tail);liveScroll.post(()->liveScroll.fullScroll(View.FOCUS_DOWN));writeScroll.post(()->writeScroll.fullScroll(View.FOCUS_DOWN));}}read.setEnabled(!b);if(auditReader!=null)auditReader.setEnabled(!b);open.setEnabled(!b);save.setEnabled(!b&&audit!=null&&(currentEntry==null||!currentEntry.sent()));rawButton.setEnabled(!b&&rawBytes!=null);progress.setVisibility(b?View.VISIBLE:View.GONE);stop.setVisibility(b?View.VISIBLE:View.GONE);baud.setEnabled(!b);mode.setEnabled(!b);}
    private void log(String s){
        if(s.startsWith("Preparing ")||s.startsWith("WRITE ·")||s.startsWith("WRITE data acknowledged")||s.startsWith("Prices:")||s.startsWith("ERROR:"))runOnUiThread(()->{if(operationTitle!=null)operationTitle.setText(s.split("\n",2)[0]);});
        synchronized(trace){
            trace.append(s).append('\n');
            if(trace.length()>300000)trace.delete(0,trace.length()-250000);
            long now=SystemClock.elapsedRealtime();
            if(logUiQueued||(!s.startsWith("ERROR")&&now-lastLog<250))return;
            logUiQueued=true;lastLog=now;
        }
        runOnUiThread(()->{
            String tail;synchronized(trace){tail=trace.substring(Math.max(0,trace.length()-12000));logUiQueued=false;}
            if(!destroyed){if(operationTrace!=null){operationTrace.setText(tail);if(operationScroll!=null)operationScroll.post(()->{if(operationScroll!=null)operationScroll.fullScroll(View.FOCUS_DOWN);});}if(settingsPage.getVisibility()==View.VISIBLE)diagnostic.setText(tail);String shortTail=tail.substring(Math.max(0,tail.length()-1800));if(readPage.getVisibility()==View.VISIBLE){liveTrace.setText(shortTail);liveScroll.post(()->liveScroll.fullScroll(View.FOCUS_DOWN));}if(writePage.getVisibility()==View.VISIBLE){writeTrace.setText(shortTail);writeScroll.post(()->writeScroll.fullScroll(View.FOCUS_DOWN));}}
        });
    }
    private void openLogs(){String value;synchronized(trace){value=trace.toString();}ScrollView sc=new ScrollView(this);TextView tv=text(value.isEmpty()?"No communication yet.":value,12,GREEN);tv.setTypeface(Typeface.MONOSPACE);sc.addView(tv);new AlertDialog.Builder(this,android.R.style.Theme_Material_Dialog_Alert).setTitle("Communication logs").setView(sc).setPositiveButton("Close",null).setNeutralButton("Export",(dlg,w)->saveFile(value.getBytes(StandardCharsets.UTF_8),LOG,".txt","text/plain")).show();}
    private void showOperation(String title){
        closeOperation();LinearLayout p=new LinearLayout(this);p.setOrientation(1);p.setPadding(dp(16),dp(12),dp(16),dp(12));p.setBackgroundColor(BG);
        LinearLayout header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);ProgressBar ring=new ProgressBar(this);ring.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(GREEN));header.addView(ring,new LinearLayout.LayoutParams(dp(32),dp(32)));operationTitle=text(title,16,GREEN);header.addView(operationTitle);p.addView(header);
        operationTrace=text("Connecting USB / IrDA…",12,GREEN);operationTrace.setTypeface(Typeface.MONOSPACE);operationScroll=new ScrollView(this);operationScroll.setBackground(shape(PANEL));operationScroll.addView(operationTrace);p.addView(operationScroll,new LinearLayout.LayoutParams(-1,dp(230)));
        operationDialog=new AlertDialog.Builder(this,android.R.style.Theme_Material_Dialog_Alert).setView(p).setCancelable(false).setNegativeButton("STOP",null).create();operationDialog.show();operationDialog.getButton(-2).setOnClickListener(v->{cancelled=true;operationTitle.setText("Stopping…");operationDialog.getButton(-2).setEnabled(false);if(waiting){waiting=false;awaiting=null;resetPendingOperation();setBusy(false);}});
    }
    private void closeOperation(){if(operationDialog!=null){operationDialog.dismiss();operationDialog=null;}operationTrace=null;operationTitle=null;operationScroll=null;}
    private void resetPendingOperation(){collectionRequested=false;pendingClock=null;pendingAsset=null;assetSerial=null;expectedWho=null;readingPrices=false;programming=null;directProgramming=false;syncClock=false;clockOnly=false;deviceInfoRead=false;}
    private void resetPriceSession(){if(busy)return;pendingClock=null;syncClock=false;clockOnly=false;deviceInfoRead=false;priceConfiguration=null;priceDeviceId=-1;programming=null;directProgramming=false;readingPrices=false;}
    private void syncClockNow(){
        if(busy)return;
        List<UsbDevice> ds=new ArrayList<>(manager.getDeviceList().values());
        if(ds.size()!=1){priceEditor.status.setText("Connect one USB IrDA");return;}
        programCombined(Collections.emptyList(),null,true);
    }
    private void readDeviceInfo(){
        if(busy)return;
        List<UsbDevice> ds=new ArrayList<>(manager.getDeviceList().values());
        if(ds.size()!=1){priceEditor.status.setText("Connect one USB IrDA");return;}
        deviceInfoRead=true;readingPrices=true;programming=null;request(ds.get(0));
    }
    private void readPrices(){
        if(busy)return;
        deviceInfoRead=false;
        
        List<UsbDevice> ds=new ArrayList<>(manager.getDeviceList().values());
        if(ds.size()!=1){Toast.makeText(this,"Lidh vetëm një USB IrDA",Toast.LENGTH_LONG).show();return;}
        readingPrices=true;priceConfiguration=null;priceDeviceId=-1;priceEditor.writeBaselineReady=false;programming=null;request(ds.get(0));
    }
    private void logBlockedConfiguration(String reason){
        try{OperationCapture op=new OperationCapture(this,"WRITE_BLOCKED");op.put("before.eva",priceEditor.sessionData);if(PriceEditor.tubeDraft!=null)op.put("blocked_tubes.json",PriceEditor.tubeDraft.toString().getBytes(StandardCharsets.UTF_8));if(!PriceEditor.changerFile.isEmpty()||!PriceEditor.validatorFile.isEmpty())op.put("blocked_flash.txt",(PriceEditor.changerFile+"\n"+PriceEditor.validatorFile).getBytes(StandardCharsets.UTF_8));File zip=op.finish(C2Settings.paymentSerial(priceEditor.viewData()),"BLOCKED — no hardware write",reason);Toast.makeText(this,"Diagnostic saved: "+zip.getName(),Toast.LENGTH_LONG).show();}catch(Exception ex){Toast.makeText(this,"Diagnostic save failed: "+ex.getMessage(),Toast.LENGTH_LONG).show();}
    }
    private void programCombined(List<PricePlan.Row> rows,String asset,boolean clock){
        if(busy)return;try{
            if(priceEditor.sessionData==null)throw new IOException("READ C2 first");
            boolean direct=priceEditor.direct||!priceEditor.writeBaselineReady||priceConfiguration==null||!PriceConfiguration.baselineCovers(rows,priceConfiguration);
            List<PricePlan.Row> changes=direct?PriceConfiguration.requestedChanges(rows,priceEditor.viewData()):PriceConfiguration.changes(rows,priceConfiguration);
            if(direct&&!changes.isEmpty()&&!"0".equals(C2Settings.get(C2Settings.find(priceEditor.viewData(),"ID4","IC4"),1)))throw new IOException("Direct price writer requires verified decimal scale 0");
            if(changes.isEmpty()&&!clock&&asset==null){Toast.makeText(this,"No changes",Toast.LENGTH_LONG).show();return;}
            List<UsbDevice> ds=new ArrayList<>(manager.getDeviceList().values());if(ds.size()!=1)throw new IOException("Connect one USB IrDA");
            if(configReadAdapter!=ds.get(0).getDeviceId())throw new IOException("Read C2 with this adapter first");
            if(!direct&&ds.get(0).getDeviceId()!=priceDeviceId)throw new IOException("Adapter changed; read again");
            String currentSerial=C2Settings.get(C2Settings.find(priceEditor.viewData(),"ID1","IC1"),1);
            if(asset!=null){if(!asset.matches("[0-9]{1,10}"))throw new IOException("Machine number must be 1–10 digits");if(priceEditor.writeOutcomeUnknown)throw new IOException("Read C2 again before retrying a write");if(priceEditor.sessionData==null)throw new IOException("Read current machine ID first");if(configReadAdapter!=ds.get(0).getDeviceId())throw new IOException("Read the target C2 with this adapter first");}
            if(!changes.isEmpty())priceEditor.saveForWrite();
             if(configWho==null||!configWho.matches("[0-9]{8}"))throw new IOException("Read target C2 again; WHO unavailable");
            pendingClock=null;pendingAsset=asset;assetSerial=currentSerial;expectedWho=configWho!=null&&configWho.matches("[A-Za-z0-9]{1,8}")?configWho:null;
            syncClock=clock;clockOnly=changes.isEmpty()&&asset==null;deviceInfoRead=false;programming=changes;directProgramming=direct;readingPrices=false;request(ds.get(0));
        }catch(Exception ex){Toast.makeText(this,ex.getMessage(),Toast.LENGTH_LONG).show();}
    }
    private void programPrices(List<PricePlan.Row> rows){programCombined(rows,null,priceEditor.autoClock.isChecked());}
    private void choose(boolean collect){if(busy)return;readingPrices=false;programming=null;if(audit!=null&&currentEntry==null&&!readerOnlyAudit){new AlertDialog.Builder(this).setTitle("Audit i paruajtur").setMessage("Ruaj auditin aktual para leximit tjetër.").setPositiveButton("OK",null).show();return;}List<UsbDevice> ds=new ArrayList<>(manager.getDeviceList().values());if(ds.isEmpty()){setStatus("No USB device. Connect the OTG adapter.",false);return;}
        if(collect&&mode.getSelectedItemPosition()==1){Toast.makeText(this,"Select DDCMP active mode before audit collection",Toast.LENGTH_LONG).show();return;}if(ds.size()==1){collectionRequested=collect;request(ds.get(0));}else{String[] names=new String[ds.size()];for(int i=0;i<names.length;i++)names[i]=describe(ds.get(i));new AlertDialog.Builder(this).setTitle("Select USB IrDA adapter").setItems(names,(d,i)->{collectionRequested=collect;request(ds.get(i));}).show();}}
    private void request(UsbDevice d){operationBefore=(readingPrices||programming!=null)&&priceEditor.sessionData!=null?priceEditor.sessionData.clone():null;cancelled=false;activeId=d.getDeviceId();if(!readingPrices&&programming==null){readerOnlyAudit=!collectionRequested;lookupGeneration++;refreshMatch.setEnabled(true);operators.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_item,new String[]{}));audit=null;rawBytes=null;currentEntry=null;snapshot=null;matchPanel.setVisibility(View.GONE);clientInput.setText("");result.setText("");}synchronized(trace){trace.setLength(0);}liveTrace.setText("TX/RX · starting");writeTrace.setText("TX/RX · starting");log("USB "+describe(d));setBusy(true);showOperation(clockOnly?"Synchronizing clock":pendingAsset!=null&&programming!=null&&programming.isEmpty()?"Writing machine number":programming!=null?"Writing configuration":deviceInfoRead?"Reading native configuration":readingPrices?"Reading C2 configuration":collectionRequested?"Collecting audit · List 1":"Reading audit · List 2");
        if(manager.hasPermission(d)){start(d);return;}awaiting=d;waiting=true;setStatus("Allow USB access on Android",true);try{PendingIntent pi=PendingIntent.getBroadcast(this,0,new Intent(PERMISSION).setPackage(getPackageName()),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);manager.requestPermission(d,pi);}catch(Exception e){awaiting=null;waiting=false;resetPendingOperation();setBusy(false);setStatus(e.toString(),false);}}
    private void start(UsbDevice d){final int rate=baud.getSelectedItemPosition()==0?0:Integer.parseInt(baud.getSelectedItem().toString());final boolean passive=mode.getSelectedItemPosition()==1;setStatus("Reading…",true);task=worker.submit(()->readDevice(d,rate,passive));}
    private void readDevice(UsbDevice d,int rate,boolean passive){final long readStarted=SystemClock.elapsedRealtime();final List<PricePlan.Row> writeRows=programming;final boolean priceRead=readingPrices;final boolean direct=directProgramming;final boolean clock=syncClock,onlyClock=clockOnly,infoRead=deviceInfoRead;final boolean auto=rate==0,collect=collectionRequested&&!priceRead&&writeRows==null&&!passive;int initialRate=auto?2400:rate;UsbDeviceConnection connection=null;UsbSerialPort port=null;ArkIrda ark=null;ByteArrayOutputStream captured=new ByteArrayOutputStream();final byte[] beforeSnapshot=operationBefore;Runnable completion=null;OperationCapture op=new OperationCapture(this,priceRead?"READ_CONFIG":writeRows!=null?"WRITE_CONFIG":collect?"AUDIT_COLLECTION_LIST1":"AUDIT_READER_LIST2");byte[] resultData=null;String outcome="FAILED / incomplete";final String requestedAsset=pendingAsset,originalAssetSerial=assetSerial,whoExpected=expectedWho;try{
        connection=manager.openDevice(d);if(connection==null)throw new IOException("Cannot open USB device");if(ArkIrda.matches(d)){ark=new ArkIrda(connection,this::log);ark.open(d,initialRate);}else{UsbSerialDriver driver=UsbSerialProber.getDefaultProber().probeDevice(d);if(driver==null||driver.getPorts().isEmpty())throw new IOException("Unsupported USB adapter");port=driver.getPorts().get(0);port.open(connection);port.setParameters(initialRate,8,UsbSerialPort.STOPBITS_1,UsbSerialPort.PARITY_NONE);}final UsbSerialPort active=port;final ArkIrda optical=ark;
        Ddcmp.Link link=new Ddcmp.Link(){public void rate(int baud)throws IOException{if(optical!=null)optical.setRate(baud);else active.setParameters(baud,8,UsbSerialPort.STOPBITS_1,UsbSerialPort.PARITY_NONE);}public void write(byte[] b)throws IOException{op.wire("TX",b,b.length);if(cancelled)throw new InterruptedIOException("Cancelled");if(optical!=null)optical.write(b,2000);else active.write(b,2000);}public int read(byte[] b,int timeout)throws IOException{if(cancelled)throw new InterruptedIOException("Cancelled");int n=optical!=null?optical.read(b,timeout):active.read(b,timeout);if(n>0){op.wire("RX",b,n);if(captured.size()+n<=Ddcmp.MAX)captured.write(b,0,n);}return n;}};
        if(priceRead){
            if(infoRead){
                log("READ PRICES · independent native List 64");
                Ddcmp reader=new Ddcmp(link,1,this::log);byte[] nativeBytes=reader.readPriceConfiguration(auto);resultData=nativeBytes;op.put("native.eva",nativeBytes);
                final byte[] previous=priceEditor.sessionData;final String previousWho=configWho;
                final byte[] nativeData=nativeBytes;final boolean same=previous!=null&&C2Settings.sameDevice(previous,nativeBytes,previousWho,reader.readWhoSerial());
                if(previous!=null&&!same)throw new IOException("Native read identity not matched; previous capture retained");
                final byte[] primary=previous==null?nativeData:previous;final byte[] extra=previous==null?null:nativeData;
                outcome="READ native received";final PriceRead report=PriceRead.parse(C2Settings.viewData(primary,extra),false);
                configWho=reader.readWhoSerial();configReadAdapter=d.getDeviceId();
                completion=()->{if(destroyed)return;nav(1);if(previous==null)priceEditor.showNative(report);priceEditor.session(primary,previous==null?"Independent native read":"List 2",extra,"List 64 received · identity matched");priceEditor.openReadResults();};
                return;
            }
            log("READ C2 · List 2 (non-resetting)");
            Ddcmp primary=new Ddcmp(link,1,this::log);
            byte[] data;
            data=primary.readConfigAudit(auto);
            resultData=data;op.put("list2.eva",data);configWho=primary.readWhoSerial();configReadAdapter=d.getDeviceId();PriceRead parsed=PriceRead.parse(data,false);boolean hasPrices=false,validPrices=false;
            try{parsed.rows();hasPrices=true;}catch(Exception ex){log("List 2 price table: "+ex.getMessage());}
            if(hasPrices)validPrices=configWho!=null&&configWho.matches("[0-9]{8}")&&C2Settings.meaningful(C2Settings.get(C2Settings.find(data,"CA1"),1));
            byte[] extra=null;String note=C2Settings.tubeCount(data)<6?"Fast read · native tube details available on demand":"List 64 not needed";
            if(!hasPrices){
                note="List 64 not returned";
                try{
                    log("Additional native configuration read · List 64");link.rate(initialRate);Thread.sleep(2500);
                    Ddcmp nativeReader=new Ddcmp(link,1,this::log);
                    byte[] candidate=nativeReader.readPriceConfiguration(auto);
                    if(C2Settings.sameDevice(data,candidate,primary.readWhoSerial(),nativeReader.readWhoSerial())){
                        extra=candidate;op.put("list64.eva",candidate);note="List 64 received · identity matched";
                    }else{note="List 64 identity unconfirmed · not merged";log(note);}
                }catch(Exception ex){if(cancelled)throw ex;note="List 64 unavailable: "+ex.getMessage();log(note);}

            }
            outcome="READ received";final byte[] capturedData=data,additional=extra;final String resultNote=note;
            final PriceRead report=PriceRead.parse(C2Settings.viewData(data,extra),false);final boolean ready=validPrices;
            if(validPrices){priceConfiguration=data;priceDeviceId=d.getDeviceId();}
            completion=()->{if(destroyed)return;nav(1);priceEditor.home();priceEditor.showNative(report);priceEditor.writeBaselineReady=ready;priceEditor.session(capturedData,"List 2",additional,resultNote);if(priceEditor.openPricesAfterRead){priceEditor.openPricesAfterRead=false;priceEditor.openPrices();}};
            return;
        }
        if(writeRows!=null){
            List<PricePlan.Row> rows=writeRows;
            byte[] baseline=priceConfiguration;
            priceConfiguration=null;
            if(beforeSnapshot==null||!C2Settings.meaningful(C2Settings.get(C2Settings.find(beforeSnapshot,"CA1"),1)))throw new IOException("READ C2 before writing");
            if(whoExpected==null)throw new IOException("Read target C2 first");
            String freshAssetSerial=originalAssetSerial;
            if(requestedAsset!=null||whoExpected.matches("0+")){
                Ddcmp targetReader=new Ddcmp(link,1,this::log);byte[] target;
                target=targetReader.readConfigAudit(auto);
                op.put("prewrite.eva",target);
                if(!C2Settings.paymentSerial(beforeSnapshot).equals(C2Settings.paymentSerial(target)))throw new IOException("Different C2 serial; nothing written");
                if(!whoExpected.equals(targetReader.readWhoSerial()))throw new IOException("Machine WHO changed; READ C2 again before writing");
                if(requestedAsset!=null){
                    freshAssetSerial=C2Settings.get(C2Settings.find(target,"ID1","IC1"),1);
                    log("Machine number before: "+C2Settings.machineNumber(target)+" · ID101: "+freshAssetSerial+" · WHO: "+targetReader.readWhoSerial());
                    OperationCapture backup=new OperationCapture(this,"BEFORE_MACHINE_NUMBER");
                    backup.put("audit.eva",target);
                    File saved=backup.finish(C2Settings.paymentSerial(target),"Pre-write audit backup","Saved before machine number programming");
                    log("Pre-write audit backup saved: "+saved.getName());
                }
                link.rate(initialRate);Thread.sleep(2500);
            }
            String currentWho=whoExpected;
            byte[] after=beforeSnapshot;
            final boolean deferPriceVerification=clock&&!rows.isEmpty()&&requestedAsset==null;
            if(!rows.isEmpty()||requestedAsset!=null){
                byte[] payload=rows.isEmpty()?PriceConfiguration.buildDirect(Collections.emptyList()):direct?PriceConfiguration.buildDirectForDevice(rows,beforeSnapshot):PriceConfiguration.buildBanks(rows,baseline);
                if(requestedAsset!=null)payload=PriceConfiguration.withAsset(payload,freshAssetSerial,requestedAsset);
                op.put("requested.eva",payload);log("WRITE LC1 / IC1 · "+rows.size()+" changed rows");log(Eva.text(payload));
                Ddcmp writer=new Ddcmp(link,1,this::log);
                if(deferPriceVerification){writer.writeConfiguration(payload,auto,whoExpected);log("Prices acknowledged · one final readback after clock synchronization");}
                else{after=writer.writeAndVerify(payload,auto,whoExpected);currentWho=writer.readWhoSerial();resultData=after;op.put("readback.eva",after);
                    if(!C2Settings.paymentSerial(beforeSnapshot).equals(C2Settings.paymentSerial(after)))throw new IOException("Readback payment serial differs");}
            }
            java.time.LocalDateTime finalClockSent=java.time.LocalDateTime.now();String clockDetail="";
            boolean e1Accepted=false;
            if(clock){
                try{
                    if(!rows.isEmpty()||requestedAsset!=null){link.rate(initialRate);Thread.sleep(2500);}
                    finalClockSent=java.time.LocalDateTime.now();
                    byte[] clockAfter=new Ddcmp(link,1,this::log).syncClockAndVerify(auto,currentWho,finalClockSent);
                    op.put("clock_readback.eva",clockAfter);
                    if(!C2Settings.paymentSerial(beforeSnapshot).equals(C2Settings.paymentSerial(clockAfter)))throw new IOException("Clock readback serial differs");
                    after=clockAfter;resultData=after;if(deferPriceVerification)op.put("readback.eva",after);e1Accepted=true;clockDetail="E1 accepted · ";
                }catch(InterruptedIOException ex){throw ex;}
                catch(InterruptedException ex){Thread.currentThread().interrupt();throw new InterruptedIOException("Cancelled");}
                catch(Exception ex){clockDetail="E1 not confirmed: "+ex.getMessage()+" · ";log(clockDetail);if(onlyClock)throw ex;if(deferPriceVerification){Ddcmp recovery=new Ddcmp(link,1,this::log);after=recovery.verifyCompletedWrite(auto);currentWho=recovery.readWhoSerial();resultData=after;op.put("readback.eva",after);}}
            }
            if(beforeSnapshot!=null&&C2Settings.meaningful(C2Settings.get(C2Settings.find(beforeSnapshot,"CA1"),1))&&!C2Settings.paymentSerial(beforeSnapshot).equals(C2Settings.paymentSerial(after)))throw new IOException("Readback payment serial differs from selected device");
            PriceConfiguration.Verification prices=PriceConfiguration.inspectPrices(rows,after);
            final boolean assetOk=requestedAsset==null||C2Settings.machineNumberMatches(after,requestedAsset);
            if(requestedAsset!=null)log("Machine number readback: requested "+requestedAsset+" · ID106 "+C2Settings.machineNumber(after)+" · ID101 "+C2Settings.get(C2Settings.find(after,"ID1","IC1"),1)+" · WHO "+currentWho);
            final String clockResult=clock?clockDetail+PriceConfiguration.verifyClock(after,finalClockSent):"Clock: unchanged";
            final String report=prices.report()+(requestedAsset==null?"Machine number: unchanged":"Machine number: "+(assetOk?"verified "+requestedAsset:"NOT verified; reported "+C2Settings.machineNumber(after)))+"\n"+clockResult;
            log(report);op.put("verification.txt",report.getBytes(StandardCharsets.UTF_8));outcome=report+(PriceEditor.tubeDraft!=null?"\nTubes: BLOCKED — not sent":"");
            priceConfiguration=null;priceDeviceId=-1;configWho=currentWho;configReadAdapter=d.getDeviceId();
            final boolean clockOk=!clock||(e1Accepted&&clockResult.contains("Clock verified (ID5)"));final boolean partial=!prices.complete()||!assetOk||!clockOk;
            final byte[] verifiedData=after;
            completion=()->{if(destroyed)return;if(assetOk&&requestedAsset!=null)PriceEditor.machineDraft=null;if(clock&&clockOk){PriceEditor.manualClock="";priceEditor.autoClock.setChecked(false);}if(rows.isEmpty()){priceEditor.writeBaselineReady=false;priceEditor.writeOutcomeUnknown=partial;priceEditor.session(verifiedData,"Post-write readback");priceEditor.summary.setText(report);priceEditor.status.setText(report);priceEditor.machinePage();return;}priceEditor.clearPriceDraft();priceEditor.showNative(PriceRead.parse(verifiedData,false));priceEditor.session(verifiedData,"Post-write readback");priceEditor.done(report);if(partial){priceEditor.writeOutcomeUnknown=true;List<PricePlan.Row> pending=PriceConfiguration.requestedChanges(rows,verifiedData);priceEditor.staged=pending.isEmpty()?null:pending;for(PricePlan.Row row:pending){if(row.keyPrice!=null)priceEditor.setBankMode(2);else if(priceEditor.bankMode==0)priceEditor.setBankMode(1);priceEditor.updating=true;try{if(row.price!=null)priceEditor.cash[row.cash-1].setText(PricePlan.value(row.price));if(row.keyPrice!=null)priceEditor.key[row.cash-1].setText(PricePlan.value(row.keyPrice));}finally{priceEditor.updating=false;}}priceEditor.summary.setText("Some changes not verified · inspect ZIP");priceEditor.openReadResults();}};
            return;
        }
        if(collect){
            Ddcmp.CollectionResult collected=new Ddcmp(link,1,this::log).collectAudit(auto,data->{
                if(cancelled)throw new InterruptedIOException("Cancelled before FINISH");
                try{currentEntry=store.saveCollection(data);op.put("collected.eva",data);}
                catch(Exception ex){throw new IOException("Audit not durably saved; FINISH not sent: "+ex.getMessage(),ex);}
            });
            audit=collected.data;resultData=audit;outcome=collected.detail;
            try{currentEntry.meta.put("collectionStatus",collected.confirmed?"FINISH_ACKNOWLEDGED":"FINISH_PENDING_OR_UNKNOWN");store.update(currentEntry);}
            catch(Exception ex){log("Collection metadata update failed: "+ex.getMessage());currentEntry.meta.put("collectionStatus","FINISH_PENDING_OR_UNKNOWN");outcome="Audit saved; confirmation metadata not persisted. Inspect logs.";}
            final byte[] complete=audit;final String message=outcome;
            completion=()->{if(destroyed)return;setStatus(message,collected.confirmed);matchPanel.setVisibility(View.VISIBLE);refreshMatch.setEnabled(true);clientText.setText("Identifikuesi: "+Eva.identityLabel(complete));save.setText("RUAJ / DËRGO AUDITIN");result.setText(message+" · audit saved before FINISH");lookupWorker(complete);};
            return;
        }
        if(passive){byte[] b=new byte[4096];long until=SystemClock.elapsedRealtime()+30000;while(SystemClock.elapsedRealtime()<until&&captured.size()<Ddcmp.MAX){int n=link.read(b,200);if(n>0){log("RX "+n+" bytes: "+Ddcmp.hex(Arrays.copyOf(b,n),80));runOnUiThread(()->setStatus("Reading • "+captured.size()+" bytes",true));}}byte[] data=captured.toByteArray();if(Eva.looksComplete(data))audit=data;else if(data.length==0)throw new IOException("No bytes received in passive mode");}
        else if(auto){audit=new Ddcmp(link,1,this::log).readAutoAudit();}else audit=readAtRate(link,optical,active,initialRate,false);
        resultData=audit;outcome=audit==null?"Raw capture finished":"Audit received";final byte[] complete=audit;final long elapsed=SystemClock.elapsedRealtime()-readStarted;completion=()->{if(destroyed)return;if(complete!=null){setStatus(String.format(Locale.ROOT,"Audit i lexuar · %.2f s",elapsed/1000.0),true);matchPanel.setVisibility(View.VISIBLE);clientText.setText("Identifikuesi: "+Eva.identityLabel(complete)+"\nKlienti: i pakonfirmuar");save.setText("EXPORT EVA · WITHOUT RESET");refreshMatch.setEnabled(false);result.setText("Non-resetting snapshot · local export only");showDetails(complete);}else setStatus("Raw capture finished",true);};
        }catch(Exception e){outcome="ERROR: "+e.getMessage();log("ERROR: "+e.getMessage());completion=()->{if(!destroyed){setStatus(cancelled?"Stopped":(priceRead?"READ PRICES: ":writeRows!=null?"WRITE: ":"Read failed: ")+e.getMessage(),false);Toast.makeText(this,e.getMessage(),Toast.LENGTH_LONG).show();if(priceRead||writeRows!=null){priceEditor.openPricesAfterRead=false;if(infoRead){priceEditor.nativeNote="Native price read failed: "+e.getMessage();priceEditor.updatePriceInfo();}priceEditor.status.setVisibility(View.VISIBLE);priceEditor.status.setText((infoRead?"Native configuration unavailable: ":priceRead?"READ PRICES: ":"WRITE: ")+e.getMessage());priceEditor.summary.setText((infoRead?"Native configuration unavailable":priceRead?"READ failed":"WRITE failed")+" · see Logs");if(writeRows!=null){priceEditor.writeOutcomeUnknown=true;priceEditor.writeBaselineReady=false;priceEditor.summary.setText("WRITE outcome unknown · READ before retry");priceEditor.updatePriceInfo();}}if(!priceRead&&writeRows==null)result.setText("No complete audit. Open Advanced / diagnostics to save the log and raw capture.");}};}
        finally{collectionRequested=false;File diagnosticZip=null;try{String logs;synchronized(trace){logs=trace.toString();}op.put("before.eva",beforeSnapshot);op.put("result.eva",resultData);String serial=C2Settings.paymentSerial(resultData!=null?resultData:writeRows!=null?beforeSnapshot:null);diagnosticZip=op.finish(serial,outcome,logs);}catch(Exception ex){log("Diagnostic save failed: "+ex.getMessage());}pendingAsset=null;assetSerial=null;expectedWho=null;readingPrices=false;programming=null;directProgramming=false;syncClock=false;clockOnly=false;deviceInfoRead=false;if(!priceRead&&writeRows==null)rawBytes=captured.size()>0?captured.toByteArray():null;try{if(port!=null)port.close();}catch(Exception ignored){}if(ark!=null)ark.close();if(connection!=null)connection.close();final File zip=diagnosticZip;final String message=outcome;final Runnable done=completion;runOnUiThread(()->{if(destroyed)return;setBusy(false);if(done!=null)done.run();if(zip!=null)showOperationResult(message,zip);});}}
    private byte[] readAtRate(Ddcmp.Link link,ArkIrda optical,UsbSerialPort port,int preferred,boolean auto)throws IOException{
        LinkedHashSet<Integer> rates=new LinkedHashSet<>();rates.add(preferred);if(auto)for(int r:new int[]{115200,2400,9600,19200,4800,38400})rates.add(r);
        IOException last=null;for(int r:rates){if(cancelled)throw new InterruptedIOException("Cancelled");if(r!=preferred){if(optical!=null)optical.setRate(r);else port.setParameters(r,8,UsbSerialPort.STOPBITS_1,UsbSerialPort.PARITY_NONE);}
            log("Trying "+r+" baud");try{byte[] data=new Ddcmp(link,1,this::log).readAudit(auto?3:10);getPreferences(MODE_PRIVATE).edit().putInt("lastBaud",r).apply();log("Confirmed baud "+r);return data;}catch(Ddcmp.NoStackException ex){last=ex;if(!auto)throw ex;}}
        throw last==null?new IOException("No device response"):last;
    }
    private void exportOperation(File file){try{pendingSave=new android.util.AtomicFile(file).readFully();Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/zip").addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,file.getName());startActivityForResult(i,CONFIG_EXPORT);}catch(Exception ex){Toast.makeText(this,ex.getMessage(),Toast.LENGTH_LONG).show();}}
    private void showOperationResult(String outcome,File zip){new AlertDialog.Builder(this).setTitle("Operation result").setMessage(outcome+"\n\nDiagnostic saved:\n"+zip.getName()).setNegativeButton("Close",null).setNeutralButton("Logs",(d,w)->openLogs()).setPositiveButton("Export ZIP",(d,w)->exportOperation(zip)).show();}
    private void saveFile(byte[] bytes,int request,String ext,String mime){if(bytes==null||bytes.length==0){Toast.makeText(this,"Nothing to save",Toast.LENGTH_SHORT).show();return;}pendingSave=bytes.clone();String stamp=new SimpleDateFormat("yyyyMMdd_HHmmss",Locale.ROOT).format(new Date());Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).setType(mime).addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,"H8_"+stamp+ext);startActivityForResult(i,request);}
    @Override protected void onActivityResult(int request,int code,Intent data){super.onActivityResult(request,code,data);if(code!=RESULT_OK||data==null||data.getData()==null){pendingSave=null;return;}Uri uri=data.getData();if(request==OPEN||request==JSON||request==FIRMWARE){if(request!=OPEN&&!priceEditor.requireRead())return;setBusy(true);worker.submit(()->{try(InputStream in=getContentResolver().openInputStream(uri)){if(in==null)throw new IOException("Cannot open file");ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1){if(out.size()+n>Ddcmp.MAX)throw new IOException("File too large");out.write(buf,0,n);}byte[] dataBytes=out.toByteArray();if(request==FIRMWARE){final String result=FirmwareInspection.inspect(dataBytes);runOnUiThread(()->priceEditor.firmwareResult(result,dataBytes));}else if(request==OPEN){runOnUiThread(()->showDetails(dataBytes));}else{List<PricePlan.Row> rows=PricePlan.parse(new String(dataBytes,StandardCharsets.UTF_8));runOnUiThread(()->{resetPendingOperation();priceConfiguration=null;priceEditor.clearPriceDraft();priceEditor.load(rows,"Imported");priceEditor.direct=true;setBusy(false);nav(1);priceEditor.openPrices();});}}catch(Exception e){runOnUiThread(()->Toast.makeText(this,e.getMessage(),Toast.LENGTH_LONG).show());}finally{runOnUiThread(()->setBusy(false));}});return;}
        if(request!=SAVE&&request!=LOG&&request!=RAW&&request!=CONFIG_EXPORT)return;byte[] bytes=pendingSave;pendingSave=null;if(bytes==null){Toast.makeText(this,"No data to save",Toast.LENGTH_SHORT).show();return;}try(OutputStream out=getContentResolver().openOutputStream(uri)){if(out==null)throw new IOException("Cannot open destination");out.write(bytes);Toast.makeText(this,"Saved "+bytes.length+" bytes",Toast.LENGTH_SHORT).show();}catch(Exception e){Toast.makeText(this,"Save failed: "+e.getMessage(),Toast.LENGTH_LONG).show();}}
    @Override protected void onDestroy(){if(priceEditor!=null&&!busy)priceEditor.captureDraft();closeOperation();destroyed=true;cancelled=true;worker.shutdownNow();networkWorker.shutdownNow();try{unregisterReceiver(receiver);}catch(Exception ignored){}super.onDestroy();}
}
