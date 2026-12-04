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
 final Activity a; final LinearLayout page; final File dir; final EditText[] cash=new EditText[100],key=new EditText[100];final LinearLayout[] lines=new LinearLayout[100];final CheckBox sync;final EditText name,search;final TextView status; boolean updating;
 static final int BG=0xff101820,PANEL=0xff1c2a36,GREEN=0xff36d6a3,WHITE=0xffe8f0f5;
 PriceEditor(Activity a,LinearLayout page,Runnable importFile,Runnable files,java.util.function.Consumer<List<PricePlan.Row>> program,Runnable readPrices){this.a=a;this.page=page;dir=new File(a.getFilesDir(),"price-plans");dir.mkdirs();label(page,"Çmimet · 01–100 / 101–200",18,GREEN);LinearLayout toolbar=row(page);btn(toolbar,"IMPORT JSON",importFile,true);btn(toolbar,"NEW FILE",()->new AlertDialog.Builder(a).setMessage("Pastro editorin aktual?").setNegativeButton("Anulo",null).setPositiveButton("Po",(d,w)->load(Collections.emptyList(),"")).show(),true);
 btn(page,"READ CONFIG FROM PAYMENT SYSTEM",readPrices,false);
 sync=new CheckBox(a);sync.setText("SYNC MONETA + CHIAVE");sync.setTextColor(WHITE);sync.setChecked(true);page.addView(sync);
 search=edit(page,"Kërko linjën",false);LinearLayout header=row(page);cell(header,"MONETA",1);cell(header,"ALL",1.4f);cell(header,"CHIAVE",1);cell(header,"ALL",1.4f);
 ScrollView sc=new ScrollView(a);LinearLayout list=new LinearLayout(a);list.setOrientation(1);sc.addView(list);page.addView(sc,new LinearLayout.LayoutParams(-1,dp(350)));
 for(int i=0;i<100;i++){final int n=i;LinearLayout l=row(list);lines[i]=l;cell(l,String.format(Locale.ROOT,"%02d",i+1),1);cash[i]=price(l);cell(l,Integer.toString(i+101),1);key[i]=price(l);key[i].setEnabled(false);cash[i].addTextChangedListener(watch(()->{if(!updating&&sync.isChecked()){updating=true;key[n].setText(cash[n].getText().toString());updating=false;}}));}
 sync.setOnCheckedChangeListener((v,on)->{if(updating)return;if(on){new AlertDialog.Builder(a).setTitle("SYNC").setMessage("Kopjo çmimet MONETA te CHIAVE?").setNegativeButton("Anulo",(d,w)->{updating=true;sync.setChecked(false);updating=false;}).setOnCancelListener(d->{updating=true;sync.setChecked(false);updating=false;}).setPositiveButton("Po",(d,w)->{updating=true;for(int i=0;i<100;i++){key[i].setText(cash[i].getText().toString());key[i].setEnabled(false);}updating=false;}).show();}else for(EditText e:key)e.setEnabled(true);});
 search.addTextChangedListener(watch(()->{String q=search.getText().toString().trim();for(int i=0;i<100;i++)lines[i].setVisibility(q.isEmpty()||String.format(Locale.ROOT,"%02d",i+1).contains(q)||Integer.toString(i+101).contains(q)?View.VISIBLE:View.GONE);}));
 name=edit(page,"Emri i file",false);status=label(page,"",13,WHITE);btn(page,"RUAJ FILE",()->save(),false);btn(page,"FILES",files,false);btn(page,"PREVIEW PA1",()->{try{String data=PricePlan.preview(PricePlan.parse(json().toString()));ScrollView previewScroll=new ScrollView(a);TextView tv=new TextView(a);tv.setText(data);tv.setTextIsSelectable(true);tv.setTypeface(android.graphics.Typeface.MONOSPACE);previewScroll.addView(tv);new AlertDialog.Builder(a).setTitle("PA1 · preview only").setView(previewScroll).setPositiveButton("OK",null).show();}catch(Exception ex){status.setText(ex.getMessage());}},false);btn(page,"SAVE & WRITE",()->{try{List<PricePlan.Row> rs=PricePlan.parse(json().toString());program.accept(rs);}catch(Exception e){status.setText(e.getMessage());}},false);}
 void showNative(PriceRead report){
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
 void load(List<PricePlan.Row> rs,String n){updating=true;boolean equal=true;for(int i=0;i<100;i++){cash[i].setText("");key[i].setText("");}for(PricePlan.Row r:rs){cash[r.cash-1].setText(PricePlan.value(r.price));key[r.cash-1].setText(PricePlan.value(r.keyPrice));if(!PricePlan.value(r.price).equals(PricePlan.value(r.keyPrice)))equal=false;}sync.setChecked(equal);for(EditText e:key)e.setEnabled(!equal);name.setText(n);search.setText("");updating=false;status.setText(rs.size()+" çifte të ngarkuara");}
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
