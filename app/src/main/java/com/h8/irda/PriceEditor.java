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
 final Activity a; final LinearLayout page; final File dir; final EditText[] cash=new EditText[100],key=new EditText[100];final LinearLayout[] lines=new LinearLayout[100];final CheckBox sync;final EditText name,search;final TextView status; boolean updating; boolean direct; final CheckBox autoClock; boolean clockAuto=true; LinearLayout editorPanel; Button submit; Runnable resetSession; boolean busy;
 static final int BG=0xff101820,PANEL=0xff1c2a36,GREEN=0xff36d6a3,WHITE=0xffe8f0f5;
 PriceEditor(Activity a,LinearLayout page,Runnable importFile,Runnable files,java.util.function.Consumer<List<PricePlan.Row>> program,Runnable readPrices,Runnable resetSession,Runnable clockOnly,Runnable deviceInfo){this.resetSession=resetSession;this.a=a;this.page=page;dir=new File(a.getFilesDir(),"price-plans");dir.mkdirs();label(page,"Configuration Center",23,WHITE).setTypeface(null,android.graphics.Typeface.BOLD);
 LinearLayout device=card(page,PANEL);label(device,"Payment system",12,0xff93a4b1);LinearLayout deviceRow=row(device);deviceRow.addView(new Glyph(a,"cpu",GREEN),new LinearLayout.LayoutParams(dp(34),dp(34)));TextView model=label(deviceRow,"Currenza C2",19,WHITE);model.setTypeface(null,android.graphics.Typeface.BOLD);label(device,"100 × 2 · Lightning IrDA",13,GREEN);
 LinearLayout toolbar=row(page);
 tile(toolbar,"READ","scan",true,()->{if(busy)return;resetSession.run();home();deviceInfo.run();});
 tile(toolbar,"NEW","plus",false,()->{if(busy)return;resetSession.run();home();wheel();});
 actionCard(page,"IMPORT JSON","Load a saved price configuration","file",()->{if(busy)return;resetSession.run();home();importFile.run();});
 LinearLayout clock=new LinearLayout(a);clock.setOrientation(1);clock.setPadding(dp(16),dp(12),dp(16),dp(12));
 autoClock=new CheckBox(a);autoClock.setText("Sync with phone on every WRITE");autoClock.setTextColor(WHITE);autoClock.setTextSize(14);autoClock.setButtonTintList(android.content.res.ColorStateList.valueOf(GREEN));autoClock.setChecked(true);clock.addView(autoClock);
 Button now=new Button(a);now.setAllCaps(false);now.setText("SYNC NOW");now.setTextColor(GREEN);now.setTextSize(14);now.setBackground(rounded(PANEL,GREEN));LinearLayout.LayoutParams np=new LinearLayout.LayoutParams(-1,dp(44));np.topMargin=dp(7);clock.addView(now,np);now.setOnClickListener(v->{if(!busy)clockOnly.run();});
 actionCard(page,"Date & Time","Open clock configuration","calendar",()->{if(busy)return;clock.removeAllViews();if(autoClock.getParent()!=null)((android.view.ViewGroup)autoClock.getParent()).removeView(autoClock);clock.addView(autoClock);label(clock,"Phone time: "+java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss")),15,WHITE);new AlertDialog.Builder(a,android.R.style.Theme_Material_Dialog_Alert).setTitle("Date & Time").setView(clock).setNegativeButton("Close",null).setPositiveButton("SYNC NOW",(dlg,w)->clockOnly.run()).show();});
 actionCard(page,"Device info / Coin tubes","Identification · Software · Clock · Tube records","cpu",deviceInfo);
 actionCard(page,"Prices","Read existing prices · edit 100 × 2","sliders",()->{if(busy)return;resetSession.run();home();readPrices.run();});
 status=label(page,"Ready · select READ or NEW",14,GREEN);
 editorPanel=card(page,PANEL);editorPanel.setVisibility(View.GONE);
 sync=new CheckBox(a);sync.setText("SYNC MONETA + CHIAVE");sync.setTextColor(WHITE);sync.setButtonTintList(android.content.res.ColorStateList.valueOf(GREEN));sync.setChecked(true);editorPanel.addView(sync);
 search=edit(editorPanel,"Kërko linjën",false);LinearLayout header=row(editorPanel);cell(header,"MONETA",1);cell(header,"ALL",1.4f);cell(header,"CHIAVE",1);cell(header,"ALL",1.4f);
 ScrollView sc=new ScrollView(a);LinearLayout list=new LinearLayout(a);list.setOrientation(1);sc.addView(list);editorPanel.addView(sc,new LinearLayout.LayoutParams(-1,dp(350)));
 for(int i=0;i<100;i++){final int n=i;LinearLayout l=row(list);lines[i]=l;cell(l,String.format(Locale.ROOT,"%02d",i+1),1);cash[i]=price(l);cell(l,Integer.toString(i+101),1);key[i]=price(l);key[i].setEnabled(false);cash[i].addTextChangedListener(watch(()->{if(!updating&&sync.isChecked()){updating=true;key[n].setText(cash[n].getText().toString());updating=false;}}));}
 sync.setOnCheckedChangeListener((v,on)->{if(updating)return;if(on){new AlertDialog.Builder(a).setTitle("SYNC").setMessage("Kopjo çmimet MONETA te CHIAVE?").setNegativeButton("Anulo",(d,w)->{updating=true;sync.setChecked(false);updating=false;}).setOnCancelListener(d->{updating=true;sync.setChecked(false);updating=false;}).setPositiveButton("Po",(d,w)->{updating=true;for(int i=0;i<100;i++){key[i].setText(cash[i].getText().toString());key[i].setEnabled(false);}updating=false;}).show();}else for(EditText e:key)e.setEnabled(true);});
 search.addTextChangedListener(watch(()->{String q=search.getText().toString().trim();for(int i=0;i<100;i++)lines[i].setVisibility(q.isEmpty()||String.format(Locale.ROOT,"%02d",i+1).contains(q)||Integer.toString(i+101).contains(q)?View.VISIBLE:View.GONE);}));
 name=edit(editorPanel,"Emri i file",false);name.setVisibility(View.GONE);
 submit=new Button(a);submit.setText("SAVE & WRITE");submit.setTextColor(BG);submit.setBackground(rounded(GREEN,0));submit.setAllCaps(false);submit.setTextSize(16);editorPanel.addView(submit,new LinearLayout.LayoutParams(-1,dp(54)));
 submit.setOnClickListener(v->{if(busy)return;try{program.accept(PricePlan.parse(json().toString()));}catch(Exception ex){status.setText(ex.getMessage());}});
 }
 void home(){direct=false;updating=true;for(int i=0;i<100;i++){cash[i].setText("");key[i].setText("");}sync.setChecked(false);for(EditText x:key)x.setEnabled(true);updating=false;editorPanel.setVisibility(View.GONE);status.setText("Ready · select READ or NEW");}
 void setBusy(boolean b){busy=b;submit.setEnabled(!b);autoClock.setEnabled(!b);}
 void done(String message){home();status.setText(message);}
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
       direct=true;int n=selection.getValue()-1;updating=true;sync.setChecked(false);for(EditText x:key)x.setEnabled(true);if(moneta.isChecked())cash[n].setText(""+price.getValue());if(chiave.isChecked())key[n].setText(""+price.getValue());updating=false;editorPanel.setVisibility(View.VISIBLE);status.setText("Direct mode · only entered prices"); 
    }).show();
 }
 void showNative(PriceRead report){direct=false;
    try{List<PricePlan.Row> rows=report.rows();load(rows,"");updating=true;sync.setChecked(false);for(EditText field:key)field.setEnabled(true);updating=false;status.setText(rows.size()+" selections loaded · edit and SAVE & WRITE");}catch(Exception ex){status.setText(report.summary()+" · "+ex.getMessage());}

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
 void load(List<PricePlan.Row> rs,String n){editorPanel.setVisibility(View.VISIBLE);updating=true;boolean equal=true;for(int i=0;i<100;i++){cash[i].setText("");key[i].setText("");}for(PricePlan.Row r:rs){cash[r.cash-1].setText(PricePlan.value(r.price));key[r.cash-1].setText(PricePlan.value(r.keyPrice));if(!PricePlan.value(r.price).equals(PricePlan.value(r.keyPrice)))equal=false;}sync.setChecked(equal);for(EditText e:key)e.setEnabled(!equal);name.setText(n);search.setText("");updating=false;status.setText(rs.size()+" çifte të ngarkuara");}
 JSONObject json()throws Exception{JSONArray arr=new JSONArray();for(int i=0;i<100;i++){String c=cash[i].getText().toString().trim(),k=key[i].getText().toString().trim();if(c.isEmpty()&&k.isEmpty())continue;JSONObject o=new JSONObject();o.put("button",i+1);o.put("chiaveButton",i+101);o.put("price",c.isEmpty()?JSONObject.NULL:c);o.put("chiavePrice",k.isEmpty()?JSONObject.NULL:k);o.put("status","READY");arr.put(o);}JSONObject o=new JSONObject().put("format","H8-price-plan-v1").put("lines",arr);PricePlan.parse(o.toString());return o;}
 void saveForWrite()throws Exception{
    String n="Price_"+new java.text.SimpleDateFormat("yyyyMMdd_HHmmss_SSS",Locale.ROOT).format(new Date())+".json";
    android.util.AtomicFile af=new android.util.AtomicFile(new File(dir,n));byte[] bytes=json().toString(2).getBytes(StandardCharsets.UTF_8);
    FileOutputStream out=af.startWrite();try{out.write(bytes);af.finishWrite(out);}catch(IOException ex){af.failWrite(out);throw ex;}
    name.setText(n);status.setText("Saved "+n+" · writing");
 }
 void save(){try{String n=name.getText().toString().trim();if(n.isEmpty()||!n.matches("[\\p{L}\\p{N} _.-]{1,80}")||n.equals(".")||n.equals(".."))throw new IOException("Vendos emrin e file");if(!n.toLowerCase(Locale.ROOT).endsWith(".json"))n+=".json";final String filename=n;final byte[] bytes=json().toString(2).getBytes(StandardCharsets.UTF_8);File f=new File(dir,filename);if(f.exists()){new AlertDialog.Builder(a).setMessage("Zëvendëso "+filename+"?").setNegativeButton("Anulo",null).setPositiveButton("Po",(d,w)->write(f,bytes)).show();}else write(f,bytes);}catch(Exception e){status.setText(e.getMessage());}}
 void write(File f,byte[] bytes){try{android.util.AtomicFile af=new android.util.AtomicFile(f);FileOutputStream out=af.startWrite();try{out.write(bytes);af.finishWrite(out);}catch(IOException e){af.failWrite(out);throw e;}if(Build.VERSION.SDK_INT>=29){ContentValues v=new ContentValues();v.put(MediaStore.MediaColumns.DISPLAY_NAME,f.getName());v.put(MediaStore.MediaColumns.MIME_TYPE,"application/json");v.put(MediaStore.MediaColumns.RELATIVE_PATH,Environment.DIRECTORY_DOWNLOADS+"/H8 IrDA/Prices");v.put(MediaStore.MediaColumns.IS_PENDING,1);android.net.Uri u=a.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,v);if(u==null)throw new IOException("Eksporti dështoi");try{try(OutputStream o=a.getContentResolver().openOutputStream(u)){if(o==null)throw new IOException("Eksporti dështoi");o.write(bytes);}v.clear();v.put(MediaStore.MediaColumns.IS_PENDING,0);a.getContentResolver().update(u,v,null,null);}catch(Exception e){a.getContentResolver().delete(u,null,null);throw e;}}status.setText("Ruajtur: "+f.getName());}catch(Exception e){status.setText("File lokal / eksport: "+e.getMessage());}}
 void addSavedFiles(LinearLayout p,Runnable open){label(p,"Price files · JSON",17,GREEN);File[] fs=dir.listFiles((d,n)->n.endsWith(".json"));if(fs==null)return;Arrays.sort(fs,Comparator.comparing(File::getName,String.CASE_INSENSITIVE_ORDER));for(File f:fs)btn(p,f.getName()+"  ·  OPEN",()->{try{byte[] b=new android.util.AtomicFile(f).readFully();load(PricePlan.parse(new String(b,StandardCharsets.UTF_8)),f.getName());open.run();}catch(Exception e){Toast.makeText(a,e.getMessage(),Toast.LENGTH_LONG).show();}},false);}
}
