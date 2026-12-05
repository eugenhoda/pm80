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
 final Activity a; final LinearLayout page; final File dir; final EditText[] cash=new EditText[100],key=new EditText[100];final LinearLayout[] lines=new LinearLayout[100];final CheckBox sync;final EditText name,search;final TextView status; boolean updating; boolean direct; final CheckBox autoClock; LinearLayout editorPanel; Button submit; Runnable resetSession; boolean busy;
 static final int BG=0xff101820,PANEL=0xff1c2a36,GREEN=0xff36d6a3,WHITE=0xffe8f0f5;
 PriceEditor(Activity a,LinearLayout page,Runnable importFile,Runnable files,java.util.function.Consumer<List<PricePlan.Row>> program,Runnable readPrices,Runnable resetSession,Runnable clockOnly,Runnable deviceInfo){this.resetSession=resetSession;this.a=a;this.page=page;dir=new File(a.getFilesDir(),"price-plans");dir.mkdirs();label(page,"CONFIG · Currenza C2",21,GREEN);label(page,"100 × 2 · MONETA / CHIAVE",13,WHITE);
 LinearLayout toolbar=row(page);btn(toolbar,"READ",()->{if(busy)return;resetSession.run();home();readPrices.run();},true);btn(toolbar,"NEW",()->{if(busy)return;resetSession.run();home();wheel();},true);
 btn(page,"IMPORT JSON",()->{if(busy)return;resetSession.run();home();importFile.run();},false);
 autoClock=new CheckBox(a);autoClock.setText("Sync date & time with phone on WRITE");autoClock.setTextColor(WHITE);autoClock.setChecked(true);page.addView(autoClock);
 btn(page,"DATE & TIME · SYNC NOW",clockOnly,false);btn(page,"DEVICE INFO / COIN TUBES",deviceInfo,false);
 status=label(page,"Ready · select READ or NEW",14,GREEN);
 editorPanel=new LinearLayout(a);editorPanel.setOrientation(1);page.addView(editorPanel);editorPanel.setVisibility(View.GONE);
 sync=new CheckBox(a);sync.setText("SYNC MONETA + CHIAVE");sync.setTextColor(WHITE);sync.setChecked(true);editorPanel.addView(sync);
 search=edit(editorPanel,"Kërko linjën",false);LinearLayout header=row(editorPanel);cell(header,"MONETA",1);cell(header,"ALL",1.4f);cell(header,"CHIAVE",1);cell(header,"ALL",1.4f);
 ScrollView sc=new ScrollView(a);LinearLayout list=new LinearLayout(a);list.setOrientation(1);sc.addView(list);editorPanel.addView(sc,new LinearLayout.LayoutParams(-1,dp(350)));
 for(int i=0;i<100;i++){final int n=i;LinearLayout l=row(list);lines[i]=l;cell(l,String.format(Locale.ROOT,"%02d",i+1),1);cash[i]=price(l);cell(l,Integer.toString(i+101),1);key[i]=price(l);key[i].setEnabled(false);cash[i].addTextChangedListener(watch(()->{if(!updating&&sync.isChecked()){updating=true;key[n].setText(cash[n].getText().toString());updating=false;}}));}
 sync.setOnCheckedChangeListener((v,on)->{if(updating)return;if(on){new AlertDialog.Builder(a).setTitle("SYNC").setMessage("Kopjo çmimet MONETA te CHIAVE?").setNegativeButton("Anulo",(d,w)->{updating=true;sync.setChecked(false);updating=false;}).setOnCancelListener(d->{updating=true;sync.setChecked(false);updating=false;}).setPositiveButton("Po",(d,w)->{updating=true;for(int i=0;i<100;i++){key[i].setText(cash[i].getText().toString());key[i].setEnabled(false);}updating=false;}).show();}else for(EditText e:key)e.setEnabled(true);});
 search.addTextChangedListener(watch(()->{String q=search.getText().toString().trim();for(int i=0;i<100;i++)lines[i].setVisibility(q.isEmpty()||String.format(Locale.ROOT,"%02d",i+1).contains(q)||Integer.toString(i+101).contains(q)?View.VISIBLE:View.GONE);}));
 name=edit(editorPanel,"Emri i file",false);name.setVisibility(View.GONE);
 submit=new Button(a);submit.setText("SAVE & WRITE");submit.setTextColor(BG);submit.setBackgroundColor(GREEN);editorPanel.addView(submit,new LinearLayout.LayoutParams(-1,dp(54)));
 submit.setOnClickListener(v->{if(busy)return;try{program.accept(PricePlan.parse(json().toString()));}catch(Exception ex){status.setText(ex.getMessage());}});
 }
 void home(){direct=false;updating=true;for(int i=0;i<100;i++){cash[i].setText("");key[i].setText("");}sync.setChecked(false);for(EditText x:key)x.setEnabled(true);updating=false;editorPanel.setVisibility(View.GONE);status.setText("Ready · select READ or NEW");}
 void setBusy(boolean b){busy=b;submit.setEnabled(!b);autoClock.setEnabled(!b);}
 void done(String message){home();status.setText(message);}
 void wheel(){
    if(busy)return;
    LinearLayout p=new LinearLayout(a);p.setOrientation(1);p.setPadding(dp(16),dp(8),dp(16),dp(8));
    LinearLayout labels=row(p);cell(labels,"SELECTION",1);cell(labels,"PRICE · ALL",1);
    LinearLayout wheels=row(p);
    NumberPicker selection=new NumberPicker(a);selection.setMinValue(1);selection.setMaxValue(100);selection.setFormatter(v->String.format(Locale.ROOT,"%02d",v));selection.setWrapSelectorWheel(true);
    NumberPicker price=new NumberPicker(a);price.setMinValue(0);price.setMaxValue(9999);price.setValue(50);price.setWrapSelectorWheel(false);
    wheels.addView(selection,new LinearLayout.LayoutParams(0,dp(160),1));wheels.addView(price,new LinearLayout.LayoutParams(0,dp(160),1));
    CheckBox moneta=new CheckBox(a);moneta.setText("MONETA");moneta.setChecked(true);p.addView(moneta);
    CheckBox chiave=new CheckBox(a);chiave.setText("CHIAVE");p.addView(chiave);
    CheckBox both=new CheckBox(a);both.setText("SYNC MONETA + CHIAVE");p.addView(both);both.setOnCheckedChangeListener((v,on)->{if(on){moneta.setChecked(true);chiave.setChecked(true);}moneta.setEnabled(!on);chiave.setEnabled(!on);});
    new AlertDialog.Builder(a).setTitle("NEW · Direct price").setView(p).setNegativeButton("Cancel",null).setPositiveButton("ADD",(dlg,w)->{
       selection.clearFocus();price.clearFocus();if(!moneta.isChecked()&&!chiave.isChecked()){status.setText("Select MONETA or CHIAVE");return;}
       direct=true;int n=selection.getValue()-1;updating=true;sync.setChecked(false);for(EditText x:key)x.setEnabled(true);if(moneta.isChecked())cash[n].setText(""+price.getValue());if(chiave.isChecked())key[n].setText(""+price.getValue());updating=false;editorPanel.setVisibility(View.VISIBLE);status.setText("Direct mode · only entered prices"); 
    }).show();
 }
 void showNative(PriceRead report){direct=false;
    try{List<PricePlan.Row> rows=report.rows();load(rows,"");updating=true;sync.setChecked(false);for(EditText field:key)field.setEnabled(true);updating=false;status.setText(rows.size()+" selections loaded · edit and SAVE & WRITE");}catch(Exception ex){status.setText(report.summary()+" · "+ex.getMessage());}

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
