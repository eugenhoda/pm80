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
    private boolean nativePending; private HenriNative.Snapshot nativeBefore; private HenriNative.Plan nativePlan; private int nativeAdapter=-1;
    private TextView status, result, diagnostic, info, liveTrace, writeTrace; private ScrollView liveScroll, writeScroll; private Button read, stop, save, open, logButton, rawButton;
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
        read=button("LEXO AUDITIN",true);read.setOnClickListener(v->choose());add(read);progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);progress.setIndeterminate(true);progress.setVisibility(View.GONE);add(progress);
        stop=button("Ndalo",false);stop.setVisibility(View.GONE);stop.setOnClickListener(v->{cancelled=true;if(waiting){waiting=false;awaiting=null;setBusy(false);setStatus("Anuluar",false);}else setStatus("Duke ndaluar…",false);});add(stop);
        liveScroll=new ScrollView(this);liveScroll.setBackground(shape(PANEL));liveTrace=text("TX/RX · gati",12,GREEN);liveTrace.setTypeface(Typeface.MONOSPACE);liveScroll.addView(liveTrace);liveScroll.setVisibility(View.GONE);
        matchPanel=page(readPage);matchPanel.setPadding(dp(10),dp(8),dp(10),dp(8));matchPanel.setBackground(shape(PANEL));matchPanel.setVisibility(View.GONE);root=matchPanel;clientText=text("",18,WHITE);add(clientText);clientInput=field(matchPanel,"Emri i klientit (opsional)","",false);add(text("Operatori",14,WHITE));operators=spinner(new String[]{});add(operators);refreshMatch=button("Rifresko GD",false);refreshMatch.setOnClickListener(v->lookup());add(refreshMatch);result=text("",14,GREEN);add(result);save=button("RUAJ AUDITIN",true);save.setEnabled(false);save.setOnClickListener(v->saveCurrent());add(save);
        root=writePage;priceEditor=new PriceEditor(this,writePage,()->pick(JSON),()->{nav(2);},this::programPrices,this::readPrices,this::resetPriceSession,this::syncClockNow,this::readDeviceInfo);writeScroll=new ScrollView(this);writeScroll.setBackground(shape(PANEL));writeTrace=text("TX/RX · gati",12,GREEN);writeTrace.setTypeface(Typeface.MONOSPACE);writeScroll.addView(writeTrace);priceEditor.attachLogs(writeScroll);priceEditor.nativeServiceRead=this::readHenri;priceEditor.nativeServiceWrite=this::writeHenri;priceEditor.logAction=this::openLogs;priceEditor.combinedWrite=this::programCombined;priceEditor.blockedWrite=this::logBlockedConfiguration;priceEditor.firmwareImport=()->pick(FIRMWARE);priceEditor.exportConfig=(bytes,ext)->saveFile(bytes,CONFIG_EXPORT,ext,ext.equals(".json")?"application/json":"application/octet-stream");pricePreview=text("",15,WHITE);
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
    private void lookup(){if(busy||audit==null)return;lookupWorker(audit);}
    private void lookupWorker(byte[] data){final ServerTransfer.Config c=config;final long generation=++lookupGeneration;refreshMatch.setEnabled(false);networkWorker.submit(()->{ServerTransfer.Snapshot found=null;String error="";boolean needsAuth=false;try{if(c!=null)found=ServerTransfer.lookup(c,data);else error="Konfiguroni serverin te Settings";}catch(Exception e){error=e.getMessage();needsAuth=authError(e);}final boolean askAuth=needsAuth;final ServerTransfer.Snapshot snap=found;final String err=error;runOnUiThread(()->{if(destroyed||audit!=data||generation!=lookupGeneration||config!=c)return;refreshMatch.setEnabled(true);snapshot=snap;matchPanel.setVisibility(View.VISIBLE);clientText.setText("Identifikuesi: "+Eva.identityLabel(data)+"\nKlienti: "+(snap==null||snap.client.isEmpty()?"i pakonfirmuar":snap.client));if(snap!=null&&!snap.client.isEmpty())clientInput.setText(snap.client);List<ServerTransfer.Operator> list=snap==null?Collections.emptyList():snap.operators;ArrayAdapter<ServerTransfer.Operator> ad=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,list);ad.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);operators.setAdapter(ad);if(currentEntry==null&&!busy)result.setText(snap==null?"GD: "+err+" · Mund ta ruash lokalisht":"Zgjidh dosjen e operatorit dhe ruaj");});});}
    private void saveCurrent(){if(busy||audit==null)return;if(currentEntry!=null){retry(currentEntry);return;}ServerTransfer.Operator op=(ServerTransfer.Operator)operators.getSelectedItem();String client=clientInput.getText().toString().trim();byte[] data=audit;setBusy(true);worker.submit(()->{try{AuditStore.Entry e=store.save(data,client,op);currentEntry=e;store.export(e,data);runOnUiThread(()->result.setText("Ruajtur në telefon"));if(config!=null&&op!=null){ServerTransfer.Snapshot live=ServerTransfer.lookup(config,data);boolean valid=false;for(ServerTransfer.Operator o:live.operators)if(o.folder.equals(op.folder)&&o.name.equals(op.name))valid=true;if(!valid)throw new IOException("Klienti ose operatori ka ndryshuar; riprovo");deliver(e,op,data);}else runOnUiThread(()->result.setText("Ruajtur në telefon · në pritje për GD"));}catch(Exception e){runOnUiThread(()->result.setText("Ruajtja/dërgimi: "+e.getMessage()));}finally{runOnUiThread(()->setBusy(false));}});}
    private void deliver(AuditStore.Entry e,ServerTransfer.Operator op,byte[] data)throws Exception{String name=ServerTransfer.send(config,op,data);e.meta.put("sent",true);e.meta.put("serverFile",name);store.update(e);runOnUiThread(()->result.setText("Ruajtur në telefon • Dërguar në GD"));}
    private void renderFiles(){filesPage.removeAllViews();root=filesPage;add(text("Auditët e ruajtur",21,GREEN));Button load=button("Hap EVA nga telefoni",false);load.setOnClickListener(v->pick(OPEN));add(load);priceEditor.addSavedFiles(filesPage,()->nav(1));add(text("Operation logs · ZIP",17,GREEN));File[] captures=OperationCapture.directory(this).listFiles((d,n)->n.endsWith(".zip"));if(captures!=null){Arrays.sort(captures,Comparator.comparingLong(File::lastModified).reversed());for(File capture:captures){Button b=button(capture.getName(),false);b.setOnClickListener(v->{exportOperation(capture);});add(b);}}for(AuditStore.Entry e:store.list()){LinearLayout card=page(filesPage);card.setBackground(shape(PANEL));card.setPadding(dp(10),dp(6),dp(10),dp(6));root=card;add(text(e.get("client").isEmpty()?"Klient i pakonfirmuar":e.get("client"),17,GREEN));add(text(e.get("operator")+" · "+e.get("serial")+"\n"+e.get("filename")+"\n"+(e.sent()?"Dërguar":"Në pritje"),13,WHITE));Button view=button("Hap auditin",false);view.setOnClickListener(v->{try{showDetails(store.data(e));}catch(Exception ex){Toast.makeText(this,ex.getMessage(),Toast.LENGTH_LONG).show();}});add(view);if(!e.sent()){Button resend=button("Ridërgo në GD",true);resend.setOnClickListener(v->retry(e));add(resend);}root=filesPage;add(new View(this));}}
    private void retry(AuditStore.Entry e){if(busy||e.sent())return;if(config==null){settings();return;}setBusy(true);worker.submit(()->{try{byte[] data=store.data(e);ServerTransfer.Snapshot snap=ServerTransfer.lookup(config,data);runOnUiThread(()->{setBusy(false);String client=e.get("client");List<ServerTransfer.Operator> choices=new ArrayList<>();for(ServerTransfer.Operator o:snap.operators)if(e.get("folder").isEmpty()||o.folder.equals(e.get("folder")))choices.add(o);if(choices.isEmpty()){Toast.makeText(this,"Dosja e operatorit nuk u gjet",Toast.LENGTH_LONG).show();return;}String[] names=choices.stream().map(Object::toString).toArray(String[]::new);new AlertDialog.Builder(this).setTitle(client+" · Zgjidh operatorin").setItems(names,(d,i)->{ServerTransfer.Operator op=choices.get(i);setBusy(true);worker.submit(()->{try{e.meta.put("client",client);e.meta.put("operator",op.name);e.meta.put("folder",op.folder);store.update(e);store.export(e,data);deliver(e,op,data);runOnUiThread(()->Toast.makeText(this,"Dërguar në GD",Toast.LENGTH_SHORT).show());}catch(Exception ex){runOnUiThread(()->Toast.makeText(this,"Gabim: "+ex.getMessage(),Toast.LENGTH_LONG).show());}finally{runOnUiThread(()->{setBusy(false);if(filesPage.getVisibility()==View.VISIBLE)renderFiles();});}});}).show();});}catch(Exception ex){runOnUiThread(()->{setBusy(false);Toast.makeText(this,ex.getMessage(),Toast.LENGTH_LONG).show();});}});}
    private void showDetails(byte[] data){ScrollView sc=new ScrollView(this);LinearLayout p=new LinearLayout(this);p.setOrientation(1);p.setPadding(dp(12),dp(8),dp(12),dp(8));sc.addView(p);String summary=Eva.summary(data).replace("Payment identifiers","Identifikuesit").replace("Machine serial","Seriali").replace("SALES (raw EVA units)","SHITJE (njësitë EVA)").replace("SELECTIONS","LINJAT").replace("Selection","Linja").replace("Price","Çmimi");p.addView(text(summary,14,WHITE));Button events=button("Historiku i ngjarjeve",false);p.addView(events);TextView ev=text(Eva.events(data),12,WHITE);ev.setVisibility(View.GONE);p.addView(ev);events.setOnClickListener(v->ev.setVisibility(ev.getVisibility()==View.VISIBLE?View.GONE:View.VISIBLE));new AlertDialog.Builder(this).setTitle("Detajet e auditit").setView(sc).setPositiveButton("Mbyll",null).show();}
    private String describe(UsbDevice d){return String.format(Locale.ROOT,"%04X:%04X  %s",d.getVendorId(),d.getProductId(),d.getProductName()==null?"USB device":d.getProductName());}
    private void refreshDevices(){if(destroyed)return;Map<String,UsbDevice> ds=manager.getDeviceList();StringBuilder s=new StringBuilder();for(UsbDevice d:ds.values())s.append(describe(d)).append('\n');info.setText(ds.isEmpty()?"No USB devices detected":s.toString().trim());if(!busy)setStatus(ds.isEmpty()?"Connect USB IrDA via OTG":"USB detected • press Read",!ds.isEmpty());}
    private void setStatus(String s,boolean ok){if(destroyed)return;status.setText(s);status.setTextColor(ok?GREEN:0xffffbc83);}
    private void setBusy(boolean b){if(destroyed)return;busy=b;if(!b)closeOperation();if(priceEditor!=null)priceEditor.setBusy(b);if(!b&&liveTrace!=null){String tail;synchronized(trace){tail=trace.substring(Math.max(0,trace.length()-1800));}if(!tail.isEmpty()){liveTrace.setText(tail);writeTrace.setText(tail);liveScroll.post(()->liveScroll.fullScroll(View.FOCUS_DOWN));writeScroll.post(()->writeScroll.fullScroll(View.FOCUS_DOWN));}}read.setEnabled(!b);open.setEnabled(!b);save.setEnabled(!b&&audit!=null&&(currentEntry==null||!currentEntry.sent()));rawButton.setEnabled(!b&&rawBytes!=null);progress.setVisibility(b?View.VISIBLE:View.GONE);stop.setVisibility(b?View.VISIBLE:View.GONE);baud.setEnabled(!b);mode.setEnabled(!b);}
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
    private void resetPendingOperation(){nativePending=false;nativePlan=null;pendingClock=null;pendingAsset=null;assetSerial=null;expectedWho=null;readingPrices=false;programming=null;directProgramming=false;syncClock=false;clockOnly=false;deviceInfoRead=false;}
    private void resetPriceSession(){if(busy)return;pendingClock=null;syncClock=false;clockOnly=false;deviceInfoRead=false;priceConfiguration=null;priceDeviceId=-1;programming=null;directProgramming=false;readingPrices=false;}
    private void syncClockNow(){
        if(busy)return;
        List<UsbDevice> ds=new ArrayList<>(manager.getDeviceList().values());
        if(ds.size()!=1){priceEditor.status.setText("Connect one USB IrDA");return;}
        boolean hasBaseline=priceConfiguration!=null;clockOnly=true;syncClock=true;directProgramming=!hasBaseline;readingPrices=false;deviceInfoRead=false;programming=Collections.emptyList();request(ds.get(0));
    }
    private void readDeviceInfo(){
        if(busy)return;
        List<UsbDevice> ds=new ArrayList<>(manager.getDeviceList().values());
        if(ds.size()!=1){priceEditor.status.setText("Connect one USB IrDA");return;}
        resetPriceSession();priceEditor.writeBaselineReady=false;deviceInfoRead=true;readingPrices=true;request(ds.get(0));
    }
    private UsbDevice henriDevice()throws IOException{
        List<UsbDevice> ds=new ArrayList<>(manager.getDeviceList().values());
        if(ds.size()!=1||!HenriUsbTransport.matches(ds.get(0)))throw new IOException("Connect wired NRI HENRI USB 155D:0005. Optical ARK3116 does not expose native configuration blocks.");
        return ds.get(0);
    }
    private void readHenri(){if(busy)return;try{UsbDevice d=henriDevice();nativePlan=null;requestHenri(d);}catch(Exception ex){Toast.makeText(this,ex.getMessage(),Toast.LENGTH_LONG).show();}}
    private void writeHenri(int[] maximum,int[] floats,int flags,int acceptance,int preset){
        if(busy)return;try{UsbDevice d=henriDevice();
            if(nativeBefore==null||nativeAdapter!=d.getDeviceId())throw new IOException("Read this HENRI/C2 again first");
            nativePlan=new HenriNative.Plan(nativeBefore,maximum,floats,flags,acceptance,preset);requestHenri(d);
        }catch(Exception ex){Toast.makeText(this,ex.getMessage(),Toast.LENGTH_LONG).show();}
    }
    private void requestHenri(UsbDevice d){
        nativePending=true;cancelled=false;activeId=d.getDeviceId();synchronized(trace){trace.setLength(0);}setBusy(true);showOperation(nativePlan==null?"Reading native C2 configuration":"Writing native C2 configuration");
        if(manager.hasPermission(d)){start(d);return;}awaiting=d;waiting=true;
        try{PendingIntent pi=PendingIntent.getBroadcast(this,0,new Intent(PERMISSION).setPackage(getPackageName()),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);manager.requestPermission(d,pi);}
        catch(Exception ex){awaiting=null;waiting=false;resetPendingOperation();setBusy(false);Toast.makeText(this,ex.getMessage(),Toast.LENGTH_LONG).show();}
    }
    private void runHenri(UsbDevice d){
        final HenriNative.Plan plan=nativePlan;final HenriNative.Snapshot baseline=nativeBefore;
        final boolean writing=plan!=null;String validator="Not returned";HenriNative.Snapshot got=null;
        OperationCapture op=new OperationCapture(this,writing?"NATIVE_WRITE_CONFIG":"NATIVE_READ");
        String outcome="Native operation incomplete";
        try{
            log("Preparing native HENRI service · "+describe(d));
            try(HenriNative h=new HenriNative(new HenriUsbTransport(manager,d,()->cancelled))){
                h.begin();
                if(writing){
                    op.put("block01_before.bin",baseline.cassette);op.put("block02_before.bin",baseline.limits);op.put("block03_before.bin",baseline.operating);op.put("block01_requested.bin",plan.cassette);op.put("block02_requested.bin",plan.limits);op.put("block03_requested.bin",plan.operating);
                    log("Preparing native settings · checking identity and baseline");got=h.writeConfiguration(baseline,plan,this::log);
                }else got=h.readSnapshot();
            }
            if(writing){
                log("Preparing independent reconnect readback");
                HenriNative.Snapshot expected=got;
                try(HenriNative h=new HenriNative(new HenriUsbTransport(manager,d,()->cancelled))){
                    h.begin();got=h.readSnapshot();
                    if(!Arrays.equals(expected.identity,got.identity)||!plan.matches(got))throw new IOException("Native settings not verified after reconnect");
                }
            }
            op.put("block01_cassette.bin",got.cassette);op.put("block02_limits.bin",got.limits);op.put("block03_operating.bin",got.operating);op.put("identity.bin",got.identity);op.put("block10_coin_types.bin",got.coinTypes);op.put("block0b_cassettes.bin",got.cassettes);
            try(HenriNative h=new HenriNative(new HenriUsbTransport(manager,d,()->cancelled))){h.begin();validator=h.firmware(HenriNative.VALIDATOR);}catch(Exception ex){log("Validator version not returned: "+ex.getMessage());}
            if(cancelled)throw new InterruptedIOException("Cancelled");
            nativeBefore=got;nativeAdapter=d.getDeviceId();outcome=writing?"Native configuration verified after reconnect":"Native configuration read";
        }catch(Exception ex){nativeBefore=null;nativeAdapter=-1;got=null;outcome="ERROR: "+ex.getMessage()+(writing?" · outcome unknown; read before retry":"");log(outcome);}
        finally{
            final HenriNative.Snapshot done=got;final String version=validator,message=outcome;File zip=null;
            try{String logs;synchronized(trace){logs=trace.toString();}zip=op.finish("HENRI",message,logs);}catch(Exception ex){log("Diagnostic save failed: "+ex.getMessage());}
            final File resultZip=zip;nativePending=false;nativePlan=null;
            runOnUiThread(()->{if(destroyed)return;setBusy(false);if(done!=null){nav(1);priceEditor.showHenri(done,version,message);}else{priceEditor.nativeSnapshot=null;priceEditor.nativeError(message);}if(resultZip!=null)showOperationResult(message,resultZip);});
        }
    }
    private void readPrices(){
        if(busy)return;
        List<UsbDevice> connected=new ArrayList<>(manager.getDeviceList().values());if(connected.size()==1&&HenriUsbTransport.matches(connected.get(0))){readHenri();return;}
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
            if(!direct&&ds.get(0).getDeviceId()!=priceDeviceId)throw new IOException("Adapter changed; read again");
            String currentSerial=C2Settings.get(C2Settings.find(priceEditor.viewData(),"ID1","IC1"),1);
            if(asset!=null){if(priceEditor.sessionData==null||currentSerial.isEmpty())throw new IOException("Read current machine ID first");if(configReadAdapter!=ds.get(0).getDeviceId())throw new IOException("Read the target C2 with this adapter first");}
            if(!changes.isEmpty())priceEditor.saveForWrite();
            pendingClock=priceEditor.manualClock.isEmpty()?null:java.time.LocalDateTime.parse(priceEditor.manualClock,java.time.format.DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss"));pendingAsset=asset;assetSerial=currentSerial;expectedWho=priceEditor.sessionData!=null&&configReadAdapter==ds.get(0).getDeviceId()&&C2Settings.meaningful(configWho)?configWho:null;
            syncClock=clock;clockOnly=changes.isEmpty()&&asset==null;deviceInfoRead=false;programming=changes;directProgramming=direct;readingPrices=false;request(ds.get(0));
        }catch(Exception ex){Toast.makeText(this,ex.getMessage(),Toast.LENGTH_LONG).show();}
    }
    private void programPrices(List<PricePlan.Row> rows){
        if(busy)return;
        if(priceConfiguration==null&&!priceEditor.direct){Toast.makeText(this,"READ first, or NEW for direct programming",Toast.LENGTH_LONG).show();return;}
        try{
            boolean direct=priceEditor.direct;
            List<PricePlan.Row> changes=direct?rows:PriceConfiguration.changes(rows,priceConfiguration);
            if(changes.isEmpty()&&!priceEditor.autoClock.isChecked()){priceEditor.status.setText("No changed prices");return;}
            List<UsbDevice> ds=new ArrayList<>(manager.getDeviceList().values());
            if(ds.size()!=1)throw new IOException("Connect one USB IrDA");
            if(!direct&&ds.get(0).getDeviceId()!=priceDeviceId)throw new IOException("Adapter changed; read configuration again");
            priceEditor.saveForWrite();
            syncClock=priceEditor.autoClock.isChecked();clockOnly=changes.isEmpty();deviceInfoRead=false;programming=changes;directProgramming=direct;readingPrices=false;request(ds.get(0));
        }catch(Exception ex){priceEditor.status.setText(ex.getMessage());}
    }
    private void choose(){if(busy)return;readingPrices=false;programming=null;if(audit!=null&&currentEntry==null){new AlertDialog.Builder(this).setTitle("Audit i paruajtur").setMessage("Ruaj auditin aktual para leximit tjetër.").setPositiveButton("OK",null).show();return;}List<UsbDevice> ds=new ArrayList<>(manager.getDeviceList().values());if(ds.isEmpty()){setStatus("No USB device. Connect the OTG adapter.",false);return;}
        if(ds.size()==1)request(ds.get(0));else{String[] names=new String[ds.size()];for(int i=0;i<names.length;i++)names[i]=describe(ds.get(i));new AlertDialog.Builder(this).setTitle("Select USB IrDA adapter").setItems(names,(d,i)->request(ds.get(i))).show();}}
    private void request(UsbDevice d){operationBefore=(readingPrices||programming!=null)&&priceEditor.sessionData!=null?priceEditor.sessionData.clone():null;cancelled=false;activeId=d.getDeviceId();if(!readingPrices&&programming==null){lookupGeneration++;refreshMatch.setEnabled(true);operators.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_item,new String[]{}));audit=null;rawBytes=null;currentEntry=null;snapshot=null;matchPanel.setVisibility(View.GONE);clientInput.setText("");result.setText("");}synchronized(trace){trace.setLength(0);}liveTrace.setText("TX/RX · starting");writeTrace.setText("TX/RX · starting");log("USB "+describe(d));setBusy(true);showOperation(clockOnly?"Synchronizing clock":programming!=null?"Writing configuration":deviceInfoRead?"Reading native configuration":readingPrices?"Reading C2 configuration":"Reading audit");
        if(manager.hasPermission(d)){start(d);return;}awaiting=d;waiting=true;setStatus("Allow USB access on Android",true);try{PendingIntent pi=PendingIntent.getBroadcast(this,0,new Intent(PERMISSION).setPackage(getPackageName()),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);manager.requestPermission(d,pi);}catch(Exception e){awaiting=null;waiting=false;resetPendingOperation();setBusy(false);setStatus(e.toString(),false);}}
    private void start(UsbDevice d){if(nativePending){task=worker.submit(()->runHenri(d));return;}final int rate=baud.getSelectedItemPosition()==0?0:Integer.parseInt(baud.getSelectedItem().toString());final boolean passive=mode.getSelectedItemPosition()==1;setStatus("Reading…",true);task=worker.submit(()->readDevice(d,rate,passive));}
    private void readDevice(UsbDevice d,int rate,boolean passive){final long readStarted=SystemClock.elapsedRealtime();final List<PricePlan.Row> writeRows=programming;final boolean priceRead=readingPrices;final boolean direct=directProgramming;final boolean clock=syncClock,onlyClock=clockOnly,infoRead=deviceInfoRead;final boolean auto=rate==0;int initialRate=auto?2400:rate;UsbDeviceConnection connection=null;UsbSerialPort port=null;ArkIrda ark=null;ByteArrayOutputStream captured=new ByteArrayOutputStream();final byte[] beforeSnapshot=operationBefore;Runnable completion=null;OperationCapture op=new OperationCapture(this,priceRead?"READ_CONFIG":writeRows!=null?"WRITE_CONFIG":"READ_AUDIT");byte[] resultData=null;String outcome="FAILED / incomplete";final String requestedAsset=pendingAsset,originalAssetSerial=assetSerial,whoExpected=expectedWho;try{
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
                completion=()->{if(destroyed)return;nav(1);priceEditor.clearPriceDraft();priceEditor.showNative(report);priceEditor.session(primary,"Independent native read",extra,"List 64 received");priceEditor.openPrices();};
                return;
            }
            log("READ C2 · List 2 (non-resetting)");
            Ddcmp primary=new Ddcmp(link,1,this::log);
            byte[] data;
            if(auto){try{data=primary.readDynamic(5);}catch(Ddcmp.NoStackException ex){link.rate(2400);primary=new Ddcmp(link,1,this::log);data=primary.readAudit();}}
            else data=primary.readAudit();
            resultData=data;op.put("list2.eva",data);configWho=primary.readWhoSerial();configReadAdapter=d.getDeviceId();PriceRead parsed=PriceRead.parse(data,false);boolean hasPrices=false,validPrices=false;
            try{parsed.rows();hasPrices=true;}catch(Exception ex){log("List 2 price table: "+ex.getMessage());}
            if(hasPrices)try{PriceConfiguration.serial(data);validPrices=true;}catch(Exception ex){log("Write identity unavailable: "+ex.getMessage());}
            byte[] extra=null;String note="List 64 not needed";
            if(!hasPrices||parsed.bankMask()!=3||C2Settings.tubeCount(data)<6||C2Settings.reportedDateTime(data,true)==null){
                note="List 64 not returned";
                try{
                    log("Additional native configuration read · List 64");link.rate(initialRate);Thread.sleep(2500);
                    Ddcmp nativeReader=new Ddcmp(link,1,this::log);
                    byte[] candidate=nativeReader.readPriceConfiguration(auto);
                    if(C2Settings.sameDevice(data,candidate,primary.readWhoSerial(),nativeReader.readWhoSerial())){
                        extra=candidate;op.put("list64.eva",candidate);note="List 64 received · identity matched";
                    }else{note="List 64 identity unconfirmed · not merged";log(note);}
                }catch(Exception ex){if(cancelled)throw ex;note="List 64 unavailable: "+ex.getMessage();log(note);}
                if(extra==null||PriceRead.parse(C2Settings.viewData(data,extra),false).bankMask()!=3||C2Settings.reportedDateTime(C2Settings.viewData(data,extra),true)==null){
                    try{log("Additional read-only configuration dump · List 50");link.rate(initialRate);Thread.sleep(4000);
                        Ddcmp dumpReader=new Ddcmp(link,1,this::log);byte[] dump=dumpReader.readConfigList(auto,50);op.put("list50.eva",dump);
                        if(C2Settings.sameDevice(data,dump,primary.readWhoSerial(),dumpReader.readWhoSerial())){extra=extra==null?dump:C2Settings.viewData(extra,dump);note+="\nList 50 received · identity matched";}else note+="\nList 50 identity unconfirmed · not merged";
                    }catch(Exception ex){if(cancelled)throw ex;note+="\nList 50 unavailable: "+ex.getMessage();log(note);}
                }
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
            byte[] payload=direct?PriceConfiguration.buildDirect(rows):PriceConfiguration.buildBanks(rows,baseline);if(requestedAsset!=null)payload=PriceConfiguration.withAsset(payload,originalAssetSerial,requestedAsset);
            final java.time.LocalDateTime clockSent=pendingClock!=null?pendingClock:java.time.LocalDateTime.now();
            if(clock){payload=PriceConfiguration.withClock(payload,clockSent,PriceEditor.fullYearClock);log("IC5 · phone local time "+clockSent);}
            if(!rows.isEmpty())log("Preparing prices · "+rows.size()+" changed rows");if(requestedAsset!=null)log("Preparing audit machine number · "+requestedAsset);if(clock)log("Preparing audit clock · "+clockSent);if(PriceEditor.tubeDraft!=null){op.put("blocked_tubes.json",PriceEditor.tubeDraft.toString().getBytes(StandardCharsets.UTF_8));log("Tubes: BLOCKED — writable fields not identified");}op.put("requested.eva",payload);log("WRITE · "+rows.size()+" changed selections · "+payload.length+" bytes"+(requestedAsset==null?"":" · IC106 "+requestedAsset));log(Eva.text(payload));
            log("Preparing target identity check");if(beforeSnapshot==null||!C2Settings.meaningful(C2Settings.get(C2Settings.find(beforeSnapshot,"CA1"),1)))throw new IOException("C2 serial not available; READ C2 before writing");Ddcmp targetReader=new Ddcmp(link,1,this::log);byte[] target;if(auto){try{target=targetReader.readDynamic(5);}catch(Ddcmp.NoStackException ex){link.rate(2400);target=new Ddcmp(link,1,this::log).readAudit();}}else target=targetReader.readAudit();op.put("prewrite.eva",target);if(!C2Settings.paymentSerial(beforeSnapshot).equals(C2Settings.paymentSerial(target)))throw new IOException("Different C2 serial; nothing written");link.rate(initialRate);Thread.sleep(2500);log("WRITE · Sending configuration once (prices / audit settings)");final byte[] after=new Ddcmp(link,1,this::log).writeAndVerify(payload,auto,whoExpected!=null?whoExpected:direct?null:PriceConfiguration.serial(baseline));resultData=after;op.put("readback.eva",after);
            if(beforeSnapshot!=null&&C2Settings.meaningful(C2Settings.get(C2Settings.find(beforeSnapshot,"CA1"),1))&&!C2Settings.paymentSerial(beforeSnapshot).equals(C2Settings.paymentSerial(after)))throw new IOException("Readback payment serial differs from selected device");
            PriceConfiguration.Verification prices=PriceConfiguration.inspectPrices(rows,after);
            final boolean assetOk=requestedAsset==null||requestedAsset.equals(C2Settings.machineNumber(after));
            final String clockResult=clock?PriceConfiguration.verifyClock(after,clockSent):"Clock: unchanged";
            final String report=prices.report()+(requestedAsset==null?"Machine number: unchanged":"Machine number: "+(assetOk?"verified "+requestedAsset:"NOT verified; reported "+C2Settings.machineNumber(after)))+"\n"+clockResult;
            log(report);op.put("verification.txt",report.getBytes(StandardCharsets.UTF_8));outcome=report+(PriceEditor.tubeDraft!=null?"\nTubes: BLOCKED — not sent":"");
            priceConfiguration=null;priceDeviceId=-1;
            final boolean clockOk=!clock||clockResult.startsWith("Clock verified");final boolean partial=!prices.complete()||!assetOk||!clockOk;
            final byte[] verifiedData=after;
            completion=()->{if(destroyed)return;if(assetOk&&requestedAsset!=null)PriceEditor.machineDraft=null;if(clock&&clockOk){PriceEditor.manualClock="";priceEditor.autoClock.setChecked(false);}priceEditor.clearPriceDraft();priceEditor.showNative(PriceRead.parse(verifiedData,false));priceEditor.session(verifiedData,"Post-write readback");priceEditor.done(report);if(partial){priceEditor.writeOutcomeUnknown=true;List<PricePlan.Row> pending=PriceConfiguration.requestedChanges(rows,verifiedData);priceEditor.staged=pending.isEmpty()?null:pending;for(PricePlan.Row row:pending){if(row.keyPrice!=null)priceEditor.setBankMode(2);else if(priceEditor.bankMode==0)priceEditor.setBankMode(1);priceEditor.updating=true;try{if(row.price!=null)priceEditor.cash[row.cash-1].setText(PricePlan.value(row.price));if(row.keyPrice!=null)priceEditor.key[row.cash-1].setText(PricePlan.value(row.keyPrice));}finally{priceEditor.updating=false;}}priceEditor.summary.setText("Some changes not verified · inspect ZIP");priceEditor.openReadResults();}};
            return;
        }
        if(passive){byte[] b=new byte[4096];long until=SystemClock.elapsedRealtime()+30000;while(SystemClock.elapsedRealtime()<until&&captured.size()<Ddcmp.MAX){int n=link.read(b,200);if(n>0){log("RX "+n+" bytes: "+Ddcmp.hex(Arrays.copyOf(b,n),80));runOnUiThread(()->setStatus("Reading • "+captured.size()+" bytes",true));}}byte[] data=captured.toByteArray();if(Eva.looksComplete(data))audit=data;else if(data.length==0)throw new IOException("No bytes received in passive mode");}
        else if(auto){try{audit=new Ddcmp(link,1,this::log).readDynamic(5);}catch(Ddcmp.NoStackException ex){log("Dynamic negotiation did not complete; fallback to standard 2400");link.rate(2400);audit=new Ddcmp(link,1,this::log).readAudit();}}else audit=readAtRate(link,optical,active,initialRate,false);
        resultData=audit;outcome=audit==null?"Raw capture finished":"Audit received";final byte[] complete=audit;final long elapsed=SystemClock.elapsedRealtime()-readStarted;completion=()->{if(destroyed)return;if(complete!=null){setStatus(String.format(Locale.ROOT,"Audit i lexuar · %.2f s",elapsed/1000.0),true);matchPanel.setVisibility(View.VISIBLE);clientText.setText("Identifikuesi: "+Eva.identityLabel(complete)+"\nKlienti: i pakonfirmuar");result.setText("Audit gati · GD duke u kontrolluar");lookupWorker(complete);}else setStatus("Raw capture finished",true);};
        }catch(Exception e){outcome="ERROR: "+e.getMessage();log("ERROR: "+e.getMessage());completion=()->{if(!destroyed){setStatus(cancelled?"Stopped":(priceRead?"READ PRICES: ":writeRows!=null?"WRITE: ":"Read failed: ")+e.getMessage(),false);Toast.makeText(this,e.getMessage(),Toast.LENGTH_LONG).show();if(priceRead||writeRows!=null){priceEditor.openPricesAfterRead=false;if(infoRead){priceEditor.nativeNote="Native price read failed: "+e.getMessage();priceEditor.updatePriceInfo();}priceEditor.status.setVisibility(View.VISIBLE);priceEditor.status.setText((infoRead?"Native configuration unavailable: ":priceRead?"READ PRICES: ":"WRITE: ")+e.getMessage());priceEditor.summary.setText((infoRead?"Native configuration unavailable":priceRead?"READ failed":"WRITE failed")+" · see Logs");if(writeRows!=null){priceEditor.writeOutcomeUnknown=true;priceEditor.writeBaselineReady=false;priceEditor.summary.setText("WRITE outcome unknown · READ before retry");priceEditor.updatePriceInfo();}}if(!priceRead&&writeRows==null)result.setText("No complete audit. Open Advanced / diagnostics to save the log and raw capture.");}};}
        finally{File diagnosticZip=null;try{String logs;synchronized(trace){logs=trace.toString();}op.put("before.eva",beforeSnapshot);op.put("result.eva",resultData);String serial=C2Settings.paymentSerial(resultData!=null?resultData:writeRows!=null?beforeSnapshot:null);diagnosticZip=op.finish(serial,outcome,logs);}catch(Exception ex){log("Diagnostic save failed: "+ex.getMessage());}pendingAsset=null;assetSerial=null;expectedWho=null;readingPrices=false;programming=null;directProgramming=false;syncClock=false;clockOnly=false;deviceInfoRead=false;if(!priceRead&&writeRows==null)rawBytes=captured.size()>0?captured.toByteArray():null;try{if(port!=null)port.close();}catch(Exception ignored){}if(ark!=null)ark.close();if(connection!=null)connection.close();final File zip=diagnosticZip;final String message=outcome;final Runnable done=completion;runOnUiThread(()->{if(destroyed)return;setBusy(false);if(done!=null)done.run();if(zip!=null)showOperationResult(message,zip);});}}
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
