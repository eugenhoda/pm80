package com.h8.irda;

import android.app.*;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.*;
import android.view.*;
import android.widget.*;
import android.content.*;
import android.os.*;
import android.provider.MediaStore;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.math.BigDecimal;
import org.json.*;

final class PriceEditor {
 final Activity a; final LinearLayout page; final File dir; final EditText[] cash=new EditText[100],key=new EditText[100];final LinearLayout[] lines=new LinearLayout[100];final CheckBox sync;final EditText name,search;final TextView status; boolean updating; boolean direct; final CheckBox autoClock; boolean clockAuto=true; LinearLayout editorPanel; Button submit; Runnable resetSession; boolean busy; LinearLayout systems,c2,sections,detail,priceHost; TextView summary; byte[] sessionData; String source=""; List<PricePlan.Row> staged=null; ScrollView logs; boolean selected; Runnable readPricesAction;
 static final int BG=0xff101820,PANEL=0xff1c2a36,GREEN=0xff36d6a3,WHITE=0xffe8f0f5;
 PriceEditor(Activity a,LinearLayout page,Runnable importFile,Runnable files,java.util.function.Consumer<List<PricePlan.Row>> program,Runnable readPrices,Runnable resetSession,Runnable clockOnly,Runnable deviceInfo){this.resetSession=resetSession;this.a=a;this.page=page;dir=new File(a.getFilesDir(),"price-plans");dir.mkdirs();this.readPricesAction=readPrices;
 systems=new LinearLayout(a);systems.setOrientation(1);page.addView(systems);
 label(systems,"Configuration",27,WHITE).setTypeface(null,android.graphics.Typeface.BOLD);label(systems,"Select payment system",14,0xff93a4b1);
 actionCard(systems,"Currenza C2","IrDA · EVA-DTS","cpu",()->{selected=true;show(c2);});
 actionCard(systems,"WorldKey Lite","Separate module · not enabled","file",()->{selected=false;detailPage("WorldKey Lite","Protocol support pending. No C2 commands will be sent.");});
 c2=new LinearLayout(a);c2.setOrientation(1);page.addView(c2);
 LinearLayout bar=row(c2);btn(bar,"‹ Systems",()->leaveSystems(),true);
 btn(bar,"READ",()->{if(busy)return;if(staged!=null){new AlertDialog.Builder(a).setMessage("Discard staged changes and read again?").setNegativeButton("Cancel",null).setPositiveButton("Read",(x,y)->{resetSession.run();home();deviceInfo.run();}).show();}else{resetSession.run();home();deviceInfo.run();}},true);
 label(c2,"Currenza C2",25,WHITE).setTypeface(null,android.graphics.Typeface.BOLD);
 summary=label(card(c2,PANEL),"Align IrDA and press READ",15,WHITE);
 sections=new LinearLayout(a);sections.setOrientation(1);c2.addView(sections);sections.setVisibility(View.GONE);
 actionCard(sections,"Configure prices","Full 100 × 2 table · save locally","sliders",()->openPrices());
 actionCard(sections,"Configure coins","Currency · acceptance · limits","cpu",()->detailPage("Configure coins",fields("^(ID4|IC4|CA1[0-4]|CC[0-9]+)\\*.*","Coin acceptance and credit limits not verified for IrDA writing.")));
 actionCard(sections,"Configure tubes","A–F · reported tube records","cpu",()->detailPage("Configure tubes",fields("^(CA15|CA17|CC[0-9]+)\\*.*","Tube assignment, maximum capacity and reserve are not yet verified for IrDA writing.")));
 autoClock=new CheckBox(a);autoClock.setText("Synchronize with phone on WRITE");autoClock.setTextColor(WHITE);autoClock.setChecked(true);autoClock.setButtonTintList(android.content.res.ColorStateList.valueOf(GREEN));
 actionCard(sections,"Date & Time","Phone system clock","calendar",()->{detailPage("Date & Time",fields("^(ID5|IC5)\\*.*","Clock not reported"));label(detail,"Phone: "+java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss")),16,GREEN);if(autoClock.getParent()!=null)((ViewGroup)autoClock.getParent()).removeView(autoClock);detail.addView(autoClock);btn(detail,"SAVE CLOCK SETTINGS",()->show(c2),false);});
 actionCard(sections,"Software & Firmware","Reported module versions","cpu",()->detailPage("Software & Firmware",fields("^(ID1|ID2|ID7|IC1|IC2|IC7)\\*.*","Module versions not reported. Firmware flashing disabled until verified.")));
 btn(sections,"WRITE CONFIGURATION",()->{if(busy)return;new AlertDialog.Builder(a).setTitle("Write configuration").setMessage((staged==null?"No staged prices":staged.size()+" staged price rows")+(autoClock.isChecked()?"\nPhone clock synchronization enabled":"\nClock unchanged")).setNegativeButton("Cancel",null).setPositiveButton("Write",(x,y)->{if(staged!=null)program.accept(staged);else if(autoClock.isChecked())clockOnly.run();else status.setText("No changes");}).show();},false);
 actionCard(c2,"Read prices / basic device data","Compatibility read · List 2, no sales displayed","scan",()->{if(busy)return;resetSession.run();home();readPrices.run();});
 actionCard(c2,"Direct price entry","NEW · no initial read","plus",()->{if(busy)return;resetSession.run();home();sections.setVisibility(View.VISIBLE);direct=true;openPrices();wheel();});
 actionCard(c2,"IMPORT JSON","Load price configuration","file",()->{if(busy)return;resetSession.run();home();importFile.run();});
 status=label(c2,"Ready",14,GREEN);
 detail=new LinearLayout(a);detail.setOrientation(1);page.addView(detail);
 priceHost=new LinearLayout(a);priceHost.setOrientation(1);page.addView(priceHost);
 LinearLayout ph=row(priceHost);btn(ph,"‹ C2",()->show(c2),true);btn(ph,"NEW",()->wheel(),true);
 label(priceHost,"Configure prices",25,WHITE).setTypeface(null,android.graphics.Typeface.BOLD);
 editorPanel=card(priceHost,PANEL);
 sync=new CheckBox(a);sync.setText("SYNC MONETA + CHIAVE");sync.setTextColor(WHITE);sync.setButtonTintList(android.content.res.ColorStateList.valueOf(GREEN));sync.setChecked(true);editorPanel.addView(sync);
 search=edit(editorPanel,"Kërko linjën",false);LinearLayout header=row(editorPanel);cell(header,"MONETA",1);cell(header,"ALL",1.4f);cell(header,"CHIAVE",1);cell(header,"ALL",1.4f);
 ScrollView sc=new ScrollView(a);LinearLayout list=new LinearLayout(a);list.setOrientation(1);sc.addView(list);editorPanel.addView(sc,new LinearLayout.LayoutParams(-1,-2));
 for(int i=0;i<100;i++){final int n=i;LinearLayout l=row(list);lines[i]=l;cell(l,String.format(Locale.ROOT,"%02d",i+1),1);cash[i]=price(l);cell(l,Integer.toString(i+101),1);key[i]=price(l);key[i].setEnabled(false);cash[i].addTextChangedListener(watch(()->{if(!updating&&sync.isChecked()){updating=true;key[n].setText(cash[n].getText().toString());updating=false;}}));}
 sync.setOnCheckedChangeListener((v,on)->{if(updating)return;if(on){new AlertDialog.Builder(a).setTitle("SYNC").setMessage("Kopjo çmimet MONETA te CHIAVE?").setNegativeButton("Anulo",(d,w)->{updating=true;sync.setChecked(false);updating=false;}).setOnCancelListener(d->{updating=true;sync.setChecked(false);updating=false;}).setPositiveButton("Po",(d,w)->{updating=true;for(int i=0;i<100;i++){key[i].setText(cash[i].getText().toString());key[i].setEnabled(false);}updating=false;}).show();}else for(EditText e:key)e.setEnabled(true);});
 search.addTextChangedListener(watch(()->{String q=search.getText().toString().trim();for(int i=0;i<100;i++)lines[i].setVisibility(q.isEmpty()||String.format(Locale.ROOT,"%02d",i+1).contains(q)||Integer.toString(i+101).contains(q)?View.VISIBLE:View.GONE);}));
 name=edit(editorPanel,"Emri i file",false);name.setVisibility(View.GONE);
 submit=new Button(a);submit.setText("SAVE CHANGES LOCALLY");submit.setTextColor(BG);submit.setBackground(rounded(GREEN,0));submit.setAllCaps(false);submit.setTextSize(16);editorPanel.addView(submit,new LinearLayout.LayoutParams(-1,dp(54)));
 submit.setOnClickListener(v->{if(busy)return;try{staged=PricePlan.parse(json().toString());status.setText("Price changes staged · use WRITE CONFIGURATION");summary.setText("Configuration ready · "+staged.size()+" price rows staged");show(c2);}catch(Exception ex){Toast.makeText(a,ex.getMessage(),Toast.LENGTH_LONG).show();}});
 show(systems);
 }
 void show(LinearLayout target){for(LinearLayout p:new LinearLayout[]{systems,c2,detail,priceHost})if(p!=null)p.setVisibility(p==target?View.VISIBLE:View.GONE);if(logs!=null)logs.setVisibility(target==c2?View.VISIBLE:View.GONE);}
 void attachLogs(ScrollView sc){logs=sc;sc.setVisibility(View.GONE);}
 void leaveSystems(){if(busy)return;Runnable go=()->{resetSession.run();home();selected=false;show(systems);};if(staged!=null)new AlertDialog.Builder(a).setMessage("Discard staged changes?").setNegativeButton("Cancel",null).setPositiveButton("Discard",(x,y)->go.run()).show();else go.run();}
 void openPrices(){if(busy)return;show(priceHost);editorPanel.setVisibility(View.VISIBLE);}
 String fields(String regex,String warning){StringBuilder out=new StringBuilder();if(sessionData!=null)for(String l:Eva.text(sessionData).split("\\r\\n|\\r|\\n"))if(l.matches(regex))out.append(l).append('\n');return (out.length()==0?"Not reported":out.toString())+"\n\n"+warning;}
 void detailPage(String title,String value){detail.removeAllViews();btn(detail,"‹ Back",()->show(selected?c2:systems),false);label(detail,title,25,WHITE).setTypeface(null,android.graphics.Typeface.BOLD);label(card(detail,PANEL),value,15,WHITE).setTextIsSelectable(true);show(detail);}
 void session(byte[] data,String origin){selected=true;sessionData=data.clone();source=origin;sections.setVisibility(View.VISIBLE);summary.setText(origin+"\n"+fields("^(ID1|ID2|ID4|ID5|ID7)\\*.*","Only reported fields shown"));show(c2);}
 void home(){staged=null;sessionData=null;source="";sections.setVisibility(View.GONE);summary.setText("Align IrDA and press READ");direct=false;updating=true;for(int i=0;i<100;i++){cash[i].setText("");key[i].setText("");}sync.setChecked(false);for(EditText x:key)x.setEnabled(true);updating=false;editorPanel.setVisibility(View.GONE);status.setText("Ready · select READ or NEW");}
 void setBusy(boolean b){busy=b;submit.setEnabled(!b);autoClock.setEnabled(!b);}
 void done(String message){home();status.setText(message);summary.setText(message);show(c2);}
 void wheel(){
    if(busy)return;
    LinearLayout p=new LinearLayout(a);p.setOrientation(1);p.setBackgroundColor(BG);p.setPadding(dp(16),dp(12),dp(16),dp(12));
    LinearLayout labels=row(p);cell(labels,"SELECTION",1);cell(labels,"PRICE · ALL",1);
    LinearLayout wheels=row(p);
    NumberPicker selection=new NumberPicker(a);selection.setMinValue(1);selection.setMaxValue(100);selection.setFormatter(v->String.format(Locale.ROOT,"%02d",v));selection.setWrapSelectorWheel(true);
    NumberPicker price=new NumberPicker(a);price.setMinValue(0);price.setMaxValue(9999);price.setValue(50);price.setWrapSelectorWheel(false);
    if(android.os.Build.VERSION.SDK_INT>=29){selection.setTextColor(GREEN);price.setTextColor(GREEN);selection.setTextSize(dp(24));price.setTextSize(dp(24));}
    wheels.addView(selection,new LinearLayout.LayoutParams(0,dp(160),1));wheels.addView(price,new LinearLayout.LayoutParams(0,dp(160),1));
    CheckBox moneta=new CheckBox(a);moneta.setText("MONETA");moneta.setTextColor(WHITE);moneta.setButtonTintList(android.content.res.ColorStateList.valueOf(GREEN));moneta.setChecked(true);p.addView(moneta);
    CheckBox chiave=new CheckBox(a);chiave.setText("CHIAVE");chiave.setTextColor(WHITE);chiave.setButtonTintList(android.content.res.ColorStateList.valueOf(GREEN));p.addView(chiave);
    CheckBox both=new CheckBox(a);both.setText("SYNC MONETA + CHIAVE");both.setTextColor(WHITE);both.setButtonTintList(android.content.res.ColorStateList.valueOf(GREEN));p.addView(both);both.setOnCheckedChangeListener((v,on)->{if(on){moneta.setChecked(true);chiave.setChecked(true);}moneta.setEnabled(!on);chiave.setEnabled(!on);});
    new AlertDialog.Builder(a,android.R.style.Theme_Material_Dialog_Alert).setTitle("NEW · Direct price").setView(p).setNegativeButton("Cancel",null).setPositiveButton("ADD",(dlg,w)->{
       selection.clearFocus();price.clearFocus();if(!moneta.isChecked()&&!chiave.isChecked()){status.setText("Select MONETA or CHIAVE");return;}
       int n=selection.getValue()-1;updating=true;sync.setChecked(false);for(EditText x:key)x.setEnabled(true);if(moneta.isChecked())cash[n].setText(""+price.getValue());if(chiave.isChecked())key[n].setText(""+price.getValue());updating=false;editorPanel.setVisibility(View.VISIBLE);status.setText("Direct mode · only entered prices"); 
    }).show();
 }
 void showNative(PriceRead report){direct=false;
    try{List<PricePlan.Row> rows=report.rows();load(rows,"");updating=true;sync.setChecked(false);for(EditText field:key)field.setEnabled(true);updating=false;status.setText(rows.size()+" selections loaded · save locally then WRITE");}catch(Exception ex){status.setText(report.summary()+" · "+ex.getMessage());}

 }
 GradientDrawable rounded(int color,int stroke){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(14));if(stroke!=0)d.setStroke(dp(1),stroke);return d;}
 LinearLayout card(LinearLayout parent,int color){LinearLayout p=new LinearLayout(a);p.setOrientation(1);p.setPadding(dp(14),dp(12),dp(14),dp(12));p.setBackground(rounded(color,0));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(7);lp.bottomMargin=dp(5);parent.addView(p,lp);return p;}
 void heading(LinearLayout p,String icon,String title){LinearLayout r=row(p);r.addView(new Glyph(a,icon,GREEN),new LinearLayout.LayoutParams(dp(29),dp(29)));TextView tv=label(r,title,16,WHITE);tv.setTypeface(null,android.graphics.Typeface.BOLD);}
 void actionCard(LinearLayout parent,String title,String subtitle,String icon,Runnable action){LinearLayout p=card(parent,PANEL);LinearLayout r=row(p);r.addView(new Glyph(a,icon,GREEN),new LinearLayout.LayoutParams(dp(26),dp(26)));LinearLayout body=new LinearLayout(a);body.setOrientation(1);LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(0,-2,1);bp.leftMargin=dp(8);r.addView(body,bp);TextView t=label(body,title,15,WHITE);t.setTypeface(null,android.graphics.Typeface.BOLD);label(body,subtitle,12,0xff93a4b1);r.addView(new Glyph(a,"chevron",0xff93a4b1),new LinearLayout.LayoutParams(dp(20),dp(24)));p.setOnClickListener(v->{if(!busy)action.run();});p.setFocusable(true);}
 void tile(LinearLayout parent,String title,String icon,boolean primary,Runnable action){LinearLayout p=new LinearLayout(a);p.setOrientation(1);p.setGravity(Gravity.CENTER);p.setBackground(rounded(primary?GREEN:0xff243741,0));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(108),1);lp.setMargins(dp(3),dp(7),dp(3),dp(5));parent.addView(p,lp);p.addView(new Glyph(a,icon,primary?BG:GREEN),new LinearLayout.LayoutParams(dp(36),dp(36)));TextView tv=label(p,title,17,primary?BG:WHITE);tv.setTypeface(null,android.graphics.Typeface.BOLD);p.setOnClickListener(v->{if(!busy)action.run();});p.setFocusable(true);p.setContentDescription(title);}
 static final class Glyph extends View{
    String kind;int color;final android.graphics.Paint pen=new android.graphics.Paint(3);
    Glyph(Context c,String kind,int color){super(c);this.kind=kind;this.color=color;}
    protected void onDraw(android.graphics.Canvas c){super.onDraw(c);c.save();float side=Math.min(getWidth(),getHeight());c.translate((getWidth()-side)/2,(getHeight()-side)/2);c.scale(side/24f,side/24f);pen.setColor(color);pen.setStyle(android.graphics.Paint.Style.STROKE);pen.setStrokeWidth(1.65f);pen.setStrokeCap(android.graphics.Paint.Cap.ROUND);pen.setStrokeJoin(android.graphics.Paint.Join.ROUND);
      switch(kind){
       case "scan": c.drawLine(3,8,3,3,pen);c.drawLine(3,3,8,3,pen);c.drawLine(16,3,21,3,pen);c.drawLine(21,3,21,8,pen);c.drawLine(3,16,3,21,pen);c.drawLine(3,21,8,21,pen);c.drawLine(16,21,21,21,pen);c.drawLine(21,21,21,16,pen);c.drawLine(3,12,21,12,pen);break;
       case "plus":c.drawCircle(12,12,9,pen);c.drawLine(8,12,16,12,pen);c.drawLine(12,8,12,16,pen);break;
       case "file":c.drawRoundRect(5,3,19,21,2,2,pen);c.drawLine(8,9,11,9,pen);c.drawLine(8,13,16,13,pen);c.drawLine(8,17,16,17,pen);break;
       case "calendar":c.drawRoundRect(3,5,21,21,2,2,pen);c.drawLine(7,3,7,7,pen);c.drawLine(17,3,17,7,pen);c.drawLine(3,10,21,10,pen);c.drawCircle(13,15,3,pen);c.drawLine(13,13,13,15,pen);c.drawLine(13,15,15,16,pen);break;
       case "cpu":c.drawRoundRect(5,5,19,19,2,2,pen);c.drawRect(9,9,15,15,pen);for(int n=8;n<=16;n+=4){c.drawLine(n,2,n,5,pen);c.drawLine(n,19,n,22,pen);c.drawLine(2,n,5,n,pen);c.drawLine(19,n,22,n,pen);}break;
       case "chevron":c.drawLine(9,6,15,12,pen);c.drawLine(15,12,9,18,pen);break;
       case "terminal":c.drawRoundRect(3,4,21,20,2,2,pen);c.drawLine(7,8,11,12,pen);c.drawLine(11,12,7,16,pen);c.drawLine(13,16,17,16,pen);break;
       case "folder":c.drawRoundRect(3,7,21,20,2,2,pen);c.drawLine(3,7,3,4,pen);c.drawLine(3,4,10,4,pen);c.drawLine(10,4,13,7,pen);break;
       case "sliders":for(int n=6;n<=18;n+=6)c.drawLine(n,3,n,21,pen);c.drawCircle(6,9,2,pen);c.drawCircle(12,15,2,pen);c.drawCircle(18,7,2,pen);break;
       case "settings":c.drawCircle(12,12,7,pen);c.drawCircle(12,12,2.5f,pen);for(int i=0;i<8;i++){c.save();c.rotate(i*45,12,12);c.drawLine(12,2,12,5,pen);c.restore();}break;
      }c.restore();}
 }
 int dp(int n){return (int)(n*a.getResources().getDisplayMetrics().density+.5f);}
 TextView label(LinearLayout p,String t,int z,int color){TextView v=new TextView(a);v.setText(t);v.setTextSize(z);v.setTextColor(color);v.setPadding(dp(3),dp(5),dp(3),dp(5));p.addView(v);return v;}
 LinearLayout row(LinearLayout p){LinearLayout l=new LinearLayout(a);l.setOrientation(0);l.setGravity(Gravity.CENTER_VERTICAL);p.addView(l,new LinearLayout.LayoutParams(-1,-2));return l;}
 void cell(LinearLayout l,String t,float w){TextView v=new TextView(a);v.setText(t);v.setTextColor(GREEN);v.setTextSize(13);l.addView(v,new LinearLayout.LayoutParams(0,-2,w));}
 EditText edit(LinearLayout l,String h,boolean num){EditText e=new EditText(a);e.setHint(h);e.setSingleLine(true);e.setTextColor(WHITE);if(num)e.setInputType(8194);l.addView(e,new LinearLayout.LayoutParams(-1,-2));return e;}
 EditText price(LinearLayout l){EditText e=new EditText(a);e.setSingleLine(true);e.setInputType(8194);e.setTextColor(WHITE);e.setTextSize(15);e.setSelectAllOnFocus(true);l.addView(e,new LinearLayout.LayoutParams(0,dp(44),1.4f));return e;}
 void btn(LinearLayout p,String text,Runnable run,boolean half){Button b=new Button(a);b.setText(text);b.setAllCaps(false);b.setTextColor(WHITE);GradientDrawable d=new GradientDrawable();d.setColor(PANEL);d.setCornerRadius(dp(10));b.setBackground(d);b.setOnClickListener(v->run.run());LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(half?0:-1,dp(50),half?1:0);lp.setMargins(dp(2),dp(4),dp(2),dp(4));p.addView(b,lp);}
 TextWatcher watch(Runnable r){return new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int f){}public void onTextChanged(CharSequence s,int st,int b,int c){r.run();}public void afterTextChanged(Editable e){}};}
 void load(List<PricePlan.Row> rs,String n){selected=true;sections.setVisibility(View.VISIBLE);editorPanel.setVisibility(View.VISIBLE);updating=true;boolean equal=true;for(int i=0;i<100;i++){cash[i].setText("");key[i].setText("");}for(PricePlan.Row r:rs){cash[r.cash-1].setText(PricePlan.value(r.price));key[r.cash-1].setText(PricePlan.value(r.keyPrice));if(!PricePlan.value(r.price).equals(PricePlan.value(r.keyPrice)))equal=false;}sync.setChecked(equal);for(EditText e:key)e.setEnabled(!equal);name.setText(n);search.setText("");updating=false;status.setText(rs.size()+" çifte të ngarkuara");}
 JSONObject json()throws Exception{JSONArray arr=new JSONArray();for(int i=0;i<100;i++){String c=cash[i].getText().toString().trim(),k=key[i].getText().toString().trim();if(c.isEmpty()&&k.isEmpty())continue;JSONObject o=new JSONObject();o.put("button",i+1);o.put("chiaveButton",i+101);o.put("price",c.isEmpty()?JSONObject.NULL:c);o.put("chiavePrice",k.isEmpty()?JSONObject.NULL:k);o.put("status","READY");arr.put(o);}JSONObject o=new JSONObject().put("format","H8-price-plan-v1").put("lines",arr);PricePlan.parse(o.toString());return o;}
 void saveForWrite()throws Exception{
    String n="Price_"+new java.text.SimpleDateFormat("yyyyMMdd_HHmmss_SSS",Locale.ROOT).format(new Date())+".json";
    android.util.AtomicFile af=new android.util.AtomicFile(new File(dir,n));byte[] bytes=json().toString(2).getBytes(StandardCharsets.UTF_8);
    FileOutputStream out=af.startWrite();try{out.write(bytes);af.finishWrite(out);}catch(IOException ex){af.failWrite(out);throw ex;}
    name.setText(n);status.setText("Saved "+n+" · writing");
 }
 void save(){try{String n=name.getText().toString().trim();if(n.isEmpty()||!n.matches("[\\p{L}\\p{N} _.-]{1,80}")||n.equals(".")||n.equals(".."))throw new IOException("Vendos emrin e file");if(!n.toLowerCase(Locale.ROOT).endsWith(".json"))n+=".json";final String filename=n;final byte[] bytes=json().toString(2).getBytes(StandardCharsets.UTF_8);File f=new File(dir,filename);if(f.exists()){new AlertDialog.Builder(a).setMessage("Zëvendëso "+filename+"?").setNegativeButton("Anulo",null).setPositiveButton("Po",(d,w)->write(f,bytes)).show();}else write(f,bytes);}catch(Exception e){status.setText(e.getMessage());}}
 void write(File f,byte[] bytes){try{android.util.AtomicFile af=new android.util.AtomicFile(f);FileOutputStream out=af.startWrite();try{out.write(bytes);af.finishWrite(out);}catch(IOException e){af.failWrite(out);throw e;}if(Build.VERSION.SDK_INT>=29){ContentValues v=new ContentValues();v.put(MediaStore.MediaColumns.DISPLAY_NAME,f.getName());v.put(MediaStore.MediaColumns.MIME_TYPE,"application/json");v.put(MediaStore.MediaColumns.RELATIVE_PATH,Environment.DIRECTORY_DOWNLOADS+"/H8 IrDA/Prices");v.put(MediaStore.MediaColumns.IS_PENDING,1);android.net.Uri u=a.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,v);if(u==null)throw new IOException("Eksporti dështoi");try{try(OutputStream o=a.getContentResolver().openOutputStream(u)){if(o==null)throw new IOException("Eksporti dështoi");o.write(bytes);}v.clear();v.put(MediaStore.MediaColumns.IS_PENDING,0);a.getContentResolver().update(u,v,null,null);}catch(Exception e){a.getContentResolver().delete(u,null,null);throw e;}}status.setText("Ruajtur: "+f.getName());}catch(Exception e){status.setText("File lokal / eksport: "+e.getMessage());}}
 void addSavedFiles(LinearLayout p,Runnable open){label(p,"Price files · JSON",17,GREEN);File[] fs=dir.listFiles((d,n)->n.endsWith(".json"));if(fs==null)return;Arrays.sort(fs,Comparator.comparing(File::getName,String.CASE_INSENSITIVE_ORDER));for(File f:fs)btn(p,f.getName()+"  ·  OPEN",()->{try{byte[] b=new android.util.AtomicFile(f).readFully();resetSession.run();home();load(PricePlan.parse(new String(b,StandardCharsets.UTF_8)),f.getName());direct=true;openPrices();open.run();}catch(Exception e){Toast.makeText(a,e.getMessage(),Toast.LENGTH_LONG).show();}},false);}
}
