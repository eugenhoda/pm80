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
 interface NativeWrite {void run(int[] maximum,int[] floats,int flags,int acceptance,int preset);}
 Runnable nativeServiceRead=()->{}; NativeWrite nativeServiceWrite=(m,f,s,c,p)->{}; HenriNative.Snapshot nativeSnapshot; String nativeValidator="Not returned";
 final Activity a; final LinearLayout page; final File dir; final EditText[] cash=new EditText[100],key=new EditText[100];final LinearLayout[] lines=new LinearLayout[100];final CheckBox sync;final EditText name,search;final TextView status; boolean updating; boolean direct; final CheckBox autoClock; boolean clockAuto=true; LinearLayout editorPanel; Button submit; Runnable resetSession; boolean busy; LinearLayout systems,c2,sections,detail,priceHost; TextView summary; byte[] sessionData; String source=""; List<PricePlan.Row> staged=null; ScrollView logs; boolean selected; Runnable readPricesAction; LinearLayout configMenu; Runnable logAction=()->{}; Runnable writeAction; TextView serialLabel; boolean hasPriceBaseline; LinearLayout resultsPage; boolean resultsAvailable; static byte[] ramCapture,ramAdditional; static String ramOrigin="",ramNote=""; byte[] additionalData; String nativeNote=""; byte[] viewData(){return C2Settings.viewData(sessionData,additionalData);} TextView priceReadInfo; boolean writeBaselineReady; Runnable nativeReadAction=()->{}; static JSONObject tubeDraft,machineDraft; static String draftSerial=""; boolean openPricesAfterRead; int bankMode=0,reportedBanks=0; Spinner bankSelector; LinearLayout priceHeader; boolean writeOutcomeUnknown,priceDirty; static String manualClock="",changerFile="",validatorFile=""; static byte[] changerFirmware,validatorFirmware; java.util.function.Consumer<String> blockedWrite=x->{}; static boolean ramClock,ramWriteOutcomeUnknown; static boolean fullYearClock=false; static int ramBank; static String ramPriceDraft=""; String flashTarget=""; Runnable leaveDraft=()->{}; interface CombinedWrite{void run(List<PricePlan.Row> rows,String asset,boolean clock);} CombinedWrite combinedWrite=(r,n,b)->{}; Runnable firmwareImport=()->{}; java.util.function.BiConsumer<byte[],String> exportConfig=(b,x)->{};
 static final int BG=0xff101820,PANEL=0xff1c2a36,GREEN=0xff36d6a3,WHITE=0xffe8f0f5;
 PriceEditor(Activity a,LinearLayout page,Runnable importFile,Runnable files,java.util.function.Consumer<List<PricePlan.Row>> program,Runnable readPrices,Runnable resetSession,Runnable clockOnly,Runnable deviceInfo){this.resetSession=resetSession;this.a=a;this.page=page;dir=new File(a.getFilesDir(),"price-plans");dir.mkdirs();this.readPricesAction=readPrices;this.nativeReadAction=deviceInfo;
 systems=new LinearLayout(a);systems.setOrientation(1);page.addView(systems);
 label(systems,"Configuration",27,WHITE).setTypeface(null,android.graphics.Typeface.BOLD);label(systems,"Select payment system",14,0xff93a4b1);
 actionCard(systems,"Currenza C2","IrDA · EVA-DTS","cpu",()->{selected=true;show(resultsAvailable?resultsPage:c2);});
 actionCard(systems,"WorldKey Lite","Separate module · not enabled","file",()->{selected=false;detailPage("WorldKey Lite","Protocol support pending. No C2 commands will be sent.");});
 c2=new LinearLayout(a);c2.setOrientation(1);page.addView(c2);
 LinearLayout bar=row(c2);btn(bar,"‹ Systems",()->leaveSystems(),true);btn(bar,"Logs",()->logAction.run(),true);
 label(c2,"Currenza C2",27,WHITE).setTypeface(null,android.graphics.Typeface.BOLD);
 LinearLayout device=card(c2,PANEL);heading(device,"cpu","NRI / SUZOHAPP");
 serialLabel=label(device,"Device not read",13,0xff93a4b1);
 summary=label(device,"Ready to connect",15,WHITE);
 status=label(c2,"",13,GREEN);status.setVisibility(View.GONE);
 sections=new LinearLayout(a);sections.setOrientation(1);c2.addView(sections);
 autoClock=new CheckBox(a);autoClock.setText("Synchronize with phone on WRITE");autoClock.setTextColor(WHITE);autoClock.setChecked(false);autoClock.setButtonTintList(android.content.res.ColorStateList.valueOf(GREEN));
 Runnable readDevice=()->{if(busy)return;Runnable go=()->{openPricesAfterRead=false;readPrices.run();};if(hasPending())new AlertDialog.Builder(a).setMessage("Discard staged changes and read again?").setNegativeButton("Cancel",null).setPositiveButton("Read",(x,y)->go.run()).show();else go.run();};
 writeAction=()->reviewWrite();
 btn(sections,"READ C2",readDevice,false);
 label(sections,"IrDA audit/price or wired HENRI native service (auto-detected).",13,WHITE);
 label(sections,"Read the connected C2 to open its configuration.",14,WHITE);
 configMenu=new LinearLayout(a);configMenu.setOrientation(1);page.addView(configMenu);
 btn(configMenu,"‹ Configuration",()->show(resultsPage),false);label(configMenu,"Diagnostics",25,WHITE);
 actionCard(configMenu,"Original EVA","Complete captured data","file",()->detailPage("Original records",Eva.text(sessionData)));
 actionCard(configMenu,"Native configuration","Read List 64 separately","scan",()->{if(hasPending()){toast("Finish pending changes before another read");return;}deviceInfo.run();});
 actionCard(configMenu,"Export configuration","Original List 2","file",()->exportConfig.accept(sessionData.clone(),".eva"));
 actionCard(configMenu,"Export native configuration","Original List 64, when available","file",()->{if(additionalData!=null)exportConfig.accept(additionalData.clone(),".eva");else toast("List 64 not received");});
 actionCard(configMenu,"Logs","Communication and diagnostic files","terminal",()->logAction.run());
 actionCard(configMenu,"Files","Saved audits, price plans and logs","folder",files);
 resultsPage=new LinearLayout(a);resultsPage.setOrientation(1);page.addView(resultsPage);


 detail=new LinearLayout(a);detail.setOrientation(1);page.addView(detail);
 priceHost=new LinearLayout(a);priceHost.setOrientation(1);page.addView(priceHost);
 LinearLayout ph=row(priceHost);btn(ph,"‹ Back",()->{if(!priceDirty||stagePrices(false))openReadResults();},true);btn(ph,"NEW",()->newPrice(),true);btn(ph,"IMPORT",()->{if(staged!=null){Toast.makeText(a,"Write or discard staged changes first",Toast.LENGTH_LONG).show();return;}importFile.run();},true);
 label(priceHost,"Prices",25,WHITE).setTypeface(null,android.graphics.Typeface.BOLD);priceReadInfo=label(priceHost,"Read a device or enter a direct price",14,GREEN);bankSelector=new Spinner(a);bankSelector.setAdapter(new ArrayAdapter<String>(a,android.R.layout.simple_spinner_dropdown_item,new String[]{"Select price banks","100 × 1 · MONETA","100 × 2 · MONETA + CHIAVE"}));priceHost.addView(bankSelector);btn(priceHost,"SAVE & BACK",()->{if(!priceDirty||stagePrices(false))openReadResults();},false);
 editorPanel=card(priceHost,PANEL);
 sync=new CheckBox(a);sync.setText("SYNC MONETA + CHIAVE");sync.setTextColor(WHITE);sync.setButtonTintList(android.content.res.ColorStateList.valueOf(GREEN));sync.setChecked(true);editorPanel.addView(sync);
 search=edit(editorPanel,"Kërko linjën",false);LinearLayout header=row(editorPanel);priceHeader=header;cell(header,"MONETA",1);cell(header,"ALL",1.4f);cell(header,"CHIAVE",1);cell(header,"ALL",1.4f);
 ScrollView sc=new ScrollView(a);LinearLayout list=new LinearLayout(a);list.setOrientation(1);sc.addView(list);editorPanel.addView(sc,new LinearLayout.LayoutParams(-1,-2));
 for(int i=0;i<100;i++){final int n=i;LinearLayout l=row(list);lines[i]=l;cell(l,String.format(Locale.ROOT,"%02d",i+1),1);cash[i]=price(l);cell(l,Integer.toString(i+101),1);key[i]=price(l);key[i].setEnabled(false);cash[i].addTextChangedListener(watch(()->{if(!updating)priceDirty=true;if(!updating&&bankMode==2&&sync.isChecked()){updating=true;key[n].setText(cash[n].getText().toString());updating=false;}}));key[i].addTextChangedListener(watch(()->{if(!updating)priceDirty=true;}));}
 sync.setOnCheckedChangeListener((v,on)->{if(updating||bankMode!=2)return;if(on){new AlertDialog.Builder(a).setTitle("SYNC").setMessage("Kopjo çmimet MONETA te CHIAVE?").setNegativeButton("Anulo",(d,w)->{updating=true;sync.setChecked(false);updating=false;}).setOnCancelListener(d->{updating=true;sync.setChecked(false);updating=false;}).setPositiveButton("Po",(d,w)->{updating=true;for(int i=0;i<100;i++){key[i].setText(cash[i].getText().toString());key[i].setEnabled(false);}updating=false;priceDirty=true;}).show();}else for(EditText e:key)e.setEnabled(true);});
 search.addTextChangedListener(watch(()->{String q=search.getText().toString().trim();for(int i=0;i<100;i++)lines[i].setVisibility(q.isEmpty()||String.format(Locale.ROOT,"%02d",i+1).contains(q)||Integer.toString(i+101).contains(q)?View.VISIBLE:View.GONE);}));
 name=edit(editorPanel,"Emri i file",false);name.setVisibility(View.GONE);
 submit=new Button(a);submit.setText("SAVE CHANGES LOCALLY");submit.setTextColor(BG);submit.setBackground(rounded(GREEN,0));submit.setAllCaps(false);submit.setTextSize(16);editorPanel.addView(submit,new LinearLayout.LayoutParams(-1,dp(54)));
 submit.setOnClickListener(v->{if(stagePrices(false))openReadResults();});submit.setText("SAVE & BACK");
 bankSelector.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?> p,View v,int pos,long id){if(bankMode!=pos){if(sessionData!=null&&!updating)priceDirty=true;bankMode=pos;}applyBankMode();}public void onNothingSelected(AdapterView<?> p){}});

 show(systems);
 }
 void show(LinearLayout target){if(target!=detail&&detail!=null&&detail.getVisibility()==View.VISIBLE){leaveDraft.run();leaveDraft=()->{};}for(LinearLayout p:new LinearLayout[]{systems,c2,detail,priceHost,configMenu,resultsPage})if(p!=null)p.setVisibility(p==target?View.VISIBLE:View.GONE);if(logs!=null)logs.setVisibility(View.GONE);ViewParent parent=page.getParent();while(parent!=null&&!(parent instanceof ScrollView))parent=parent.getParent();if(parent instanceof ScrollView){final ScrollView sc=(ScrollView)parent;sc.post(()->sc.scrollTo(0,0));}}
 void attachLogs(ScrollView sc){logs=sc;sc.setVisibility(View.GONE);}
 void leaveSystems(){if(busy)return;selected=false;show(systems);}
 void openPrices(){if(busy||!requireRead())return;show(priceHost);editorPanel.setVisibility(View.VISIBLE);applyBankMode();updatePriceInfo();}
 void updatePriceInfo(){
  if(priceReadInfo==null)return;
  if(direct){priceReadInfo.setText("Direct programming · explicitly entered prices"+(writeOutcomeUnknown?" · previous write not fully verified":""));return;}
  if(sessionData==null){priceReadInfo.setText("No device read yet · READ or NEW");return;}
  PriceRead r=PriceRead.parse(viewData(),false);
  String message="Received LA1: "+r.la1+" · PA1: "+r.pa1+"\n"+(reportedBanks==3?"Detected 100 × 2 · both banks reported":reportedBanks==1?"100 × 1 reported · MONETA (second bank not reported)":reportedBanks==2?"Bank 1 reported":"Bank count not reported; choose 100 × 1 or 100 × 2");
  if(hasPriceBaseline)message+="\nPrice table loaded"+(writeBaselineReady?" · ready to stage":" · direct programming available");
  else message+="\nNo prices returned. Select 100 × 1 / 100 × 2 and enter prices to program. Blank means no change.";if((reportedBanks&2)==0)message+="\nCHIAVE bank not reported. Enable C2 Settings > Operating modes > Selling mode > Price Holding > 2 price lists with cashless, if supported.";message+="\n"+nativeNote;
  priceReadInfo.setText(message);
 }
 void setBankMode(int mode){bankMode=mode;if(bankSelector!=null)bankSelector.setSelection(mode);applyBankMode();}
 void applyBankMode(){if(priceHeader==null||sync==null)return;boolean two=bankMode!=1;for(int i=2;i<4;i++)priceHeader.getChildAt(i).setVisibility(two?View.VISIBLE:View.GONE);for(int i=0;i<100;i++)if(lines[i]!=null){lines[i].getChildAt(2).setVisibility(two?View.VISIBLE:View.GONE);key[i].setVisibility(two?View.VISIBLE:View.GONE);}if(!two){updating=true;sync.setChecked(false);updating=false;}sync.setVisibility(two?View.VISIBLE:View.GONE);}
 void newPrice(){if(busy)return;if(bankMode==0){toast("Choose 100 × 1 or 100 × 2 first");return;}wheel();}
 boolean stagePrices(boolean send){
  if(busy)return false;if(bankMode==0){toast("Choose 100 × 1 or 100 × 2 first");return false;}
  try{boolean any=false;for(int i=0;i<100;i++)any|=!cash[i].getText().toString().trim().isEmpty()||(bankMode==2&&!key[i].getText().toString().trim().isEmpty());if(!any){staged=null;priceDirty=false;return true;}List<PricePlan.Row> entries=PricePlan.parse(json().toString());
   entries=PriceConfiguration.requestedChanges(entries,viewData());
   if(entries.isEmpty()){staged=null;priceDirty=false;toast("No changed prices");return true;}if(!writeBaselineReady)direct=true;staged=entries;priceDirty=false;summary.setText(staged.size()+" price rows staged");if(send)reviewWrite();else toast("Saved to session · WRITE to apply");return true;
  }catch(Exception ex){toast(ex.getMessage());return false;}
 }
 void reviewWrite(){
  if(busy||!requireRead())return;leaveDraft.run();if(priceDirty&&!stagePrices(false))return;if(writeOutcomeUnknown){toast("Previous write outcome unknown. READ before retrying.");return;}
  boolean hasPrices=staged!=null&&!staged.isEmpty(),clock=true;String asset=machineDraft==null?null:machineDraft.optString("requestedMachineNumber",null);
  if(asset!=null&&asset.equals(C2Settings.machineNumber(viewData())))asset=null;
  final String requested=asset;final List<PricePlan.Row> rows=hasPrices?new ArrayList<>(staged):Collections.emptyList();
  String msg="Prices: "+(hasPrices?rows.size()+" staged rows · "+(bankMode==1?"100 × 1":"100 × 2")+(direct?" · direct LC1":""):"unchanged")+"\nClock: "+"Synchronize with phone"+"\nMachine number: "+(requested==null?"unchanged":requested+" · IC106 experimental; may reset audit data");
  boolean blocked=tubeDraft!=null;if(tubeDraft!=null)msg+="\nTubes / coin acceptance: require wired native HENRI service. Optical draft retained.";if(!changerFile.isEmpty()||!validatorFile.isEmpty())msg+="\nFlash: separate module; no firmware bytes included in configuration write.";
  if(!hasPrices&&!clock&&requested==null){if(blocked)blockedWrite.accept(msg);new AlertDialog.Builder(a).setTitle("No supported changes").setMessage(msg).setPositiveButton("OK",null).show();return;}
  if(requested!=null)msg+="\n\nTarget: "+C2Settings.paymentSerial(viewData())+". Export the original audit first. Confirm the optical adapter is still on this exact test C2. The device may clear audit totals.";
  if(blocked)msg+="\n\nCannot apply every change. Unsupported changes stay staged; no guessed commands are transmitted.";
  new AlertDialog.Builder(a).setTitle(blocked?"WRITE · blocked items require service protocol":"WRITE all changes").setMessage(msg).setNegativeButton("Cancel",null).setPositiveButton(blocked?"Write supported only":"WRITE",(d,w)->combinedWrite.run(rows,requested,clock)).show();
 }
 void openPriceOptions(){openPrices();}
 boolean requireRead(){if(sessionData!=null)return true;toast("READ C2 first");show(c2);return false;}
 boolean hasPending(){return priceDirty||staged!=null||machineDraft!=null||tubeDraft!=null||autoClock.isChecked()||!manualClock.isEmpty();}
 void captureDraft(){if(sessionData==null)return;leaveDraft.run();ramWriteOutcomeUnknown=writeOutcomeUnknown;ramClock=autoClock.isChecked();ramBank=bankMode;try{ramPriceDraft=priceDirty||staged!=null||direct?json().toString():"";}catch(Exception ignored){}}
 void clockPage(){detailPage("Clock / Date",fields("^(ID5|IC5|EA3)\\*.*","ID5 is the reported clock. EA3 is the interrogation timestamp; not independent clock verification."));label(detail,"Phone: "+java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss")),16,GREEN);if(autoClock.getParent()!=null)((ViewGroup)autoClock.getParent()).removeView(autoClock);detail.addView(autoClock);btn(detail,"SAVE SETTINGS",()->show(c2),false);}
 void toast(String s){Toast.makeText(a,s,Toast.LENGTH_LONG).show();}
 int number(EditText v,int max)throws IOException{try{int n=Integer.parseInt(v.getText().toString().trim());if(n<0||n>max)throw new Exception();return n;}catch(Exception ex){throw new IOException("Enter a whole number 0–"+max);}}
 void exportPlan(JSONObject o){exportConfig.accept(o.toString().getBytes(StandardCharsets.UTF_8),".json");}
 void compactDetail(String title){
  leaveDraft.run();leaveDraft=()->{};detail.removeAllViews();btn(detail,"‹ Back",()->show(resultsAvailable?resultsPage:c2),false);label(detail,title,25,WHITE).setTypeface(null,android.graphics.Typeface.BOLD);show(detail);
 }
 void persistTubeDraft(String serial){if(!C2Settings.meaningful(serial))return;android.content.SharedPreferences.Editor e=a.getSharedPreferences("c2_tube_drafts",0).edit();if(tubeDraft==null)e.remove(serial);else e.putString(serial,tubeDraft.toString());e.commit();}
 void restoreTubeDraft(String serial){if(!C2Settings.meaningful(serial))return;String raw=a.getSharedPreferences("c2_tube_drafts",0).getString(serial,"");try{if(!raw.isEmpty()){JSONObject saved=new JSONObject(raw);if(serial.equals(saved.optString("serial"))){tubeDraft=saved;draftSerial=serial;}}}catch(Exception ex){toast("Saved tube draft invalid");}}
 void tubePage(){
  if(!requireRead())return;compactDetail("Tubes A–F");byte[] data=viewData();C2Settings.Tube[] t=C2Settings.tubes(data);
  label(detail,"Current change",14,WHITE);label(detail,C2Settings.inventory(data),28,GREEN);
  if(!C2Settings.currency(data).equals("ALL")){label(detail,"Read an ALL C2 first.",15,WHITE);return;}
  for(C2Settings.Tube x:t)if(x==null){label(detail,"Tube configuration not returned. Open Advanced records.",15,WHITE);return;}
  int[] current=C2Settings.currentTubeCounts(data);int[] den=new int[6],caps=new int[6];
  for(int i=0;i<6;i++){den[i]=t[i].denomination;caps[i]=t[i].max;}
  // Reported MA5 highs are observations, not confirmed programmed limits or physical capacities.
  JSONArray previous=tubeDraft==null?null:tubeDraft.optJSONArray("tubes");
  if(previous!=null&&previous.length()==6)for(int i=0;i<6;i++){JSONObject v=previous.optJSONObject(i);if(v!=null){den[i]=v.optInt("denomination",den[i]);caps[i]=v.optInt("requestedMaximum",caps[i]);}}
  label(detail,"Maximum retained change · requested ALL",14,WHITE);label(detail,"Configured maximum: not returned / unverified\nReported MinMax high total: "+C2Settings.tubeHighTotal(data)+" (observations only)",13,WHITE);
  EditText target=edit(detail,"Maximum ALL",true);target.setText(""+(tubeDraft==null?C2Settings.total(den,caps):tubeDraft.optLong("target",C2Settings.total(den,caps))));
  TextView total=label(detail,"",20,GREEN);
  LinearLayout chart=card(detail,PANEL);LinearLayout chartRow=row(chart);TextView[] values=new TextView[6];TubeGraphic[] graphics=new TubeGraphic[6];
  for(int i=0;i<6;i++){LinearLayout col=new LinearLayout(a);col.setOrientation(1);col.setGravity(Gravity.CENTER);chartRow.addView(col,new LinearLayout.LayoutParams(0,-2,1));label(col,""+t[i].name,15,WHITE);graphics[i]=new TubeGraphic(a);col.addView(graphics[i],new LinearLayout.LayoutParams(-1,dp(105)));values[i]=label(col,"",12,GREEN);values[i].setGravity(Gravity.CENTER);}
  label(detail,"Current coins / requested max · choose denomination and maximum",13,WHITE);
  EditText[] maxs=new EditText[6];Spinner[] denomination=new Spinner[6];
  for(int i=0;i<6;i++){
   LinearLayout r=row(detail);cell(r,""+t[i].name,0.45f);denomination[i]=new Spinner(a);
   ArrayList<String> opts=new ArrayList<>();for(int n:new int[]{5,10,20,50,100})opts.add(""+n);if(!opts.contains(""+den[i]))opts.add(""+den[i]);
   ArrayAdapter<String> adapter=new ArrayAdapter<>(a,android.R.layout.simple_spinner_dropdown_item,opts);denomination[i].setAdapter(adapter);denomination[i].setSelection(opts.indexOf(""+den[i]));r.addView(denomination[i],new LinearLayout.LayoutParams(0,dp(48),1.35f));
   maxs[i]=price(r);maxs[i].setInputType(android.text.InputType.TYPE_CLASS_NUMBER);maxs[i].setText(""+caps[i]);
   cell(r,current==null?"—":""+current[i],0.7f);
  }
  Spinner acceptance=new Spinner(a);acceptance.setAdapter(new ArrayAdapter<String>(a,android.R.layout.simple_spinner_dropdown_item,new String[]{"100 ALL · unchanged / unknown","100 ALL · enable","100 ALL · disable"}));detail.addView(acceptance);
  if(tubeDraft!=null)acceptance.setSelection(Math.max(0,Math.min(2,tubeDraft.optInt("acceptanceChoice",0))));
  TextView note=label(detail,"",13,WHITE);
  Runnable refresh=()->{try{
   int[] mx=new int[6];for(int i=0;i<6;i++){den[i]=Integer.parseInt(denomination[i].getSelectedItem().toString());mx[i]=number(maxs[i],1000);int count=current==null?-1:current[i];graphics[i].setValues(count,mx[i]);values[i].setText(den[i]+" ALL"+(den[i]!=t[i].denomination?"*":"")+"\n"+(count<0?"—":count)+"/"+mx[i]);}
   long sum=C2Settings.total(den,mx);total.setText("Requested max: "+sum+" ALL");long goal=number(target,100000);note.setText("Difference to target: "+(goal-sum)+" ALL\n* Proposed denomination; live count still belongs to the original coin. Enter known cassette capacities before calculating.");
  }catch(Exception ex){note.setText("Enter whole numbers 0–1000 per tube.");}};
  for(EditText x:maxs)x.addTextChangedListener(watch(refresh));target.addTextChangedListener(watch(refresh));for(Spinner s:denomination)s.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?> p,View v,int pos,long id){refresh.run();}public void onNothingSelected(AdapterView<?> p){}});refresh.run();
  btn(detail,"CALCULATE MAXIMUM",()->{try{int[] limits=new int[6];for(int i=0;i<6;i++){den[i]=Integer.parseInt(denomination[i].getSelectedItem().toString());limits[i]=number(maxs[i],1000);}int[] n=C2Settings.allocate(number(target,100000),den,limits);for(int i=0;i<6;i++)maxs[i].setText(""+n[i]);refresh.run();}catch(Exception ex){toast(ex.getMessage());}},false);
  java.util.function.Supplier<Boolean> save=()->{try{JSONArray arr=new JSONArray();int[] mx=new int[6];for(int i=0;i<6;i++){mx[i]=number(maxs[i],1000);den[i]=Integer.parseInt(denomination[i].getSelectedItem().toString());arr.put(new JSONObject().put("tube",""+t[i].name).put("denomination",den[i]).put("requestedMaximum",mx[i]).put("observedRecord",t[i].record));}boolean changed=acceptance.getSelectedItemPosition()!=0||number(target,100000)!=C2Settings.tubeHighTotalRaw(data);for(int i=0;i<6;i++)changed|=den[i]!=t[i].denomination||mx[i]!=t[i].max;if(!changed){tubeDraft=null;persistTubeDraft(C2Settings.paymentSerial(data));return true;}tubeDraft=new JSONObject().put("format","H8-C2-tube-plan-v2").put("deviceWrite",false).put("serial",C2Settings.paymentSerial(data)).put("currency","ALL").put("target",number(target,100000)).put("calculated",C2Settings.total(den,mx)).put("acceptanceChoice",acceptance.getSelectedItemPosition()).put("tubes",arr);draftSerial=C2Settings.paymentSerial(data);persistTubeDraft(draftSerial);toast("Tube changes saved on phone");return true;}catch(Exception ex){toast(ex.getMessage());return false;}};
  final String initialTarget=target.getText().toString();final int[] initialDen=den.clone(),initialCaps=caps.clone();final int initialChoice=acceptance.getSelectedItemPosition();leaveDraft=()->{boolean changed=!initialTarget.equals(target.getText().toString())||initialChoice!=acceptance.getSelectedItemPosition();for(int i=0;i<6;i++)changed|=!String.valueOf(initialDen[i]).equals(denomination[i].getSelectedItem().toString())||!String.valueOf(initialCaps[i]).equals(maxs[i].getText().toString());if(changed)save.get();};btn(detail,"SAVE & BACK",()->{if(save.get()){leaveDraft=()->{};openReadResults();}},false);
  btn(detail,"DISCARD TUBE CHANGES",()->{leaveDraft=()->{};tubeDraft=null;persistTubeDraft(C2Settings.paymentSerial(data));tubePage();},false);label(detail,"Tube settings not writable over verified IrDA protocol. HENRI/C2 Settings > Coin settings > Filling level limitation / Coin sorting; Settings > Inhibit mask. Verify physical cassette capacity.",12,WHITE);
  btn(detail,"ADVANCED RECORDS",()->detailPage("Tube diagnostics",fields("^(CA15|CA17|MA5)\\*.*","MA5 MinMax values are not confirmed filling limits.")),false);
 }
 static final class TubeGraphic extends View{
  final android.graphics.Paint p=new android.graphics.Paint(3);int current=-1,maximum=0;
  TubeGraphic(Context c){super(c);}void setValues(int n,int m){current=n;maximum=m;invalidate();}
  protected void onDraw(android.graphics.Canvas canvas){super.onDraw(canvas);float w=getWidth(),h=getHeight(),x=w*.2f,y=5,r=w*.8f,b=h-5;
   p.setStyle(android.graphics.Paint.Style.FILL);p.setColor(0xff354954);canvas.drawRoundRect(x,y,r,b,9,9,p);
   if(current>=0){float fraction=maximum==0?(current>0?1:0):Math.min(1,(float)current/maximum);p.setColor(current>maximum?0xffe8a951:GREEN);canvas.drawRoundRect(x+2,b-2-(b-y-4)*fraction,r-2,b-2,5,5,p);}
   p.setStyle(android.graphics.Paint.Style.STROKE);p.setStrokeWidth(2);p.setColor(0xff8195a2);canvas.drawRoundRect(x,y,r,b,9,9,p);p.setStyle(android.graphics.Paint.Style.FILL);
  }
 }
 void coinPage(){tubePage();btn(detail,"COIN MOVEMENT COUNTERS",()->detailPage("Coin counters",C2Settings.coinSummary(viewData())+"\n\n"+fields("^(ID4|CA1[0-4]|CC[0-9]+|CA17)\\*.*","Counters are not acceptance settings.")),false);}
 void machinePage(){
  if(!requireRead())return;byte[] data=viewData();String old=C2Settings.machineNumber(data);compactDetail("Audit module");
  String[] am=C2Settings.find(data,"AM1");
  label(detail,"Module: "+C2Settings.display(C2Settings.get(am,2)),18,GREEN);label(detail,"Audit firmware: "+C2Settings.display(C2Settings.get(am,3)),16,WHITE);
  label(detail,"Current machine number",14,WHITE);label(detail,old,25,GREEN);
  EditText num=edit(detail,"Machine number",false);num.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);num.setText(machineDraft!=null?machineDraft.optString("requestedMachineNumber",old):old.equals("Not reported")?"":old);
  label(detail,"Clock / Date",18,GREEN);label(detail,C2Settings.clockReport(data),14,WHITE);btn(detail,"SYNC DATE & TIME",()->{manualClock="";autoClock.setChecked(true);reviewWrite();},false);
  label(detail,"Date and time synchronize automatically on configuration writes.",13,WHITE);
  final String initial=num.getText().toString();
  java.util.function.Supplier<Boolean> save=()->{try{
    String n=num.getText().toString().trim();if(!n.equals(initial)||machineDraft!=null){if(!n.matches("[0-9]{1,10}"))throw new IOException("Machine number must be 1–10 digits");if(n.equals(old))machineDraft=null;else machineDraft=new JSONObject().put("requestedMachineNumber",n).put("previousSerial",C2Settings.paymentSerial(data)).put("previousAsset",old);draftSerial=C2Settings.paymentSerial(data);}
    manualClock="";return true;
   }catch(Exception ex){toast("Invalid audit settings: "+ex.getMessage());return false;}};
  leaveDraft=()->save.get();btn(detail,"SAVE & BACK",()->{if(save.get()){leaveDraft=()->{};openReadResults();}},false);
  label(detail,"Machine number changes can reset existing audit totals. IC106 support must be confirmed by readback.",13,WHITE);
 }
 void limitsPage(){tubePage();}
 void nativeError(String message){compactDetail("Native C2 service");label(detail,message,15,WHITE);btn(detail,"READ C2 (HENRI)",()->nativeServiceRead.run(),false);btn(detail,"BACK TO CONFIG",()->show(sessionData==null?c2:resultsPage),false);}
 void showHenri(HenriNative.Snapshot snap,String validator,String message){
  nativeSnapshot=snap;nativeValidator=validator;compactDetail("Native C2 configuration");
  label(detail,message,15,GREEN);label(detail,"Wired HENRI · separate from optical prices and audits",13,WHITE);
  label(detail,"Changer: "+snap.firmware+"\nValidator: "+validator,15,WHITE);
  label(detail,"Tubes A–F · configured maximum and float coins",18,GREEN);
  int[] maximum=snap.maximum(),floats=snap.floats(),stock=snap.security();
  LinearLayout graph=card(detail,PANEL);LinearLayout gr=row(graph);
  EditText[] maxFields=new EditText[6],floatFields=new EditText[6];
  for(int i=0;i<6;i++){LinearLayout col=new LinearLayout(a);col.setOrientation(1);col.setGravity(Gravity.CENTER);gr.addView(col,new LinearLayout.LayoutParams(0,-2,1));label(col,String.valueOf((char)('A'+i)),14,WHITE);TubeGraphic tg=new TubeGraphic(a);col.addView(tg,new LinearLayout.LayoutParams(-1,dp(95)));tg.setValues(floats[i],maximum[i]);label(col,maximum[i]==0?"Auto":String.valueOf(maximum[i]),13,GREEN);}
  label(detail,"Tube · maximum · float · security stock",13,WHITE);
  for(int i=0;i<6;i++){LinearLayout r=row(detail);cell(r,String.valueOf((char)('A'+i)),0.5f);maxFields[i]=price(r);maxFields[i].setInputType(android.text.InputType.TYPE_CLASS_NUMBER);maxFields[i].setText(String.valueOf(maximum[i]));floatFields[i]=price(r);floatFields[i].setInputType(android.text.InputType.TYPE_CLASS_NUMBER);floatFields[i].setText(String.valueOf(floats[i]));cell(r,String.valueOf(stock[i]),0.6f);}
  label(detail,"Maximum 0 = full-sensor control. Use only capacities approved for the installed cassette.",13,WHITE);
  label(detail,"Selling modes / price banks",18,GREEN);
  int[] flagBits={HenriNative.PRICE_HOLDING,HenriNative.SECOND_BANK,HenriNative.FORCE_VEND,HenriNative.CLEAR_CREDIT,HenriNative.SHOW_PRICE};
  String[] flagNames={"Price holding","Second price list (MONETA + CHIAVE)","Committed to vend","Erase residual credit","Show selected price"};
  CheckBox[] selling=new CheckBox[5];int originalFlags=HenriNative.selling(snap.operating);
  for(int i=0;i<5;i++){selling[i]=new CheckBox(a);selling[i].setText(flagNames[i]);selling[i].setTextColor(WHITE);selling[i].setChecked((originalFlags&flagBits[i])!=0);detail.addView(selling[i]);}
  label(detail,"100 ALL coin acceptance",18,GREEN);
  int channels;try{channels=HenriNative.channels100(snap.coinTypes);}catch(Exception ex){channels=0;}
  int inhibited=HenriNative.inhibition(snap.operating)&channels;
  label(detail,channels==0?"100 ALL not present in live coin table":inhibited==0?"Current: accepted":inhibited==channels?"Current: inhibited":"Current: mixed inhibition",14,WHITE);
  Spinner accept=new Spinner(a);accept.setAdapter(new ArrayAdapter<String>(a,android.R.layout.simple_spinner_dropdown_item,new String[]{"Unchanged","Enable all 100 ALL types","Disable all 100 ALL types"}));accept.setEnabled(channels!=0);detail.addView(accept);
  label(detail,"Tube denominations A–F",18,GREEN);label(detail,"Current: "+HenriNative.cassetteLabel(snap.cassette),14,WHITE);
  ArrayList<String> cassetteLabels=new ArrayList<>();ArrayList<Integer> cassetteIds=new ArrayList<>();cassetteLabels.add("Keep installed cassette");cassetteIds.add(-1);
  for(int i=0;i<8;i++)try{byte[] candidate=HenriNative.cassettePreset(snap,i);if(!Arrays.equals(candidate,snap.cassette)){cassetteLabels.add("Preset "+(i+1)+": "+HenriNative.cassetteLabel(candidate));cassetteIds.add(i);}}catch(Exception ignored){}
  Spinner cassette=new Spinner(a);cassette.setAdapter(new ArrayAdapter<String>(a,android.R.layout.simple_spinner_dropdown_item,cassetteLabels));detail.addView(cassette);
  CheckBox cassetteConfirmed=new CheckBox(a);cassetteConfirmed.setText("Physical cassette matches preset; tubes emptied; limits verified");cassetteConfirmed.setTextColor(WHITE);detail.addView(cassetteConfirmed);
  btn(detail,"WRITE ALL NATIVE CHANGES",()->{try{
      int[] m=new int[6],f=new int[6];for(int i=0;i<6;i++){m[i]=number(maxFields[i],255);f[i]=number(floatFields[i],255);}
      int flags=0;for(int i=0;i<5;i++)if(selling[i].isChecked())flags|=flagBits[i];
      final int targetFlags=flags,choice=accept.getSelectedItemPosition(),preset=cassetteIds.get(cassette.getSelectedItemPosition());
      if(preset!=-1&&!cassetteConfirmed.isChecked())throw new IOException("Confirm matching physical cassette, empty tubes and approved limits");
      HenriNative.Plan plan=new HenriNative.Plan(snap,m,f,targetFlags,choice,preset);
      if(plan.matches(snap)){toast("No native changes");return;}
      new AlertDialog.Builder(a).setTitle("Write native C2 configuration").setMessage("Write changed native blocks only, then reconnect and verify. Existing price table and audit are not written. Test on a spare C2 first.").setNegativeButton("Cancel",null).setPositiveButton("Write",(d,w)->nativeServiceWrite.run(m,f,targetFlags,choice,preset)).show();
    }catch(Exception ex){toast(ex.getMessage());}},false);
  label(detail,"Native C2P service via wired HENRI only. Denominations selectable from live stored ALL cassette presets, not arbitrary coin tuples. Firmware flashing remains unavailable.",14,WHITE);
  btn(detail,"NATIVE RAW BLOCKS",()->{detailPage("Native raw configuration","Block 01: "+nativeHex(snap.cassette)+"\n\nBlock 02: "+nativeHex(snap.limits)+"\n\nBlock 03: "+nativeHex(snap.operating)+"\n\nBlock 10 coin types: "+nativeHex(snap.coinTypes)+"\n\nBlock 0B cassettes: "+nativeHex(snap.cassettes));btn(detail,"BACK TO NATIVE SERVICE",()->showHenri(snap,validator,message),false);},false);
  btn(detail,"READ NATIVE C2 AGAIN",()->nativeServiceRead.run(),false);btn(detail,"BACK TO CONFIG",()->show(sessionData==null?c2:resultsPage),false);
 }
 static String nativeHex(byte[] b){StringBuilder s=new StringBuilder();for(byte v:b)s.append(String.format(Locale.ROOT,"%02X ",v&255));return s.toString();}
 void versionPage(){
  if(!requireRead())return;compactDetail("Flash");
  label(detail,"Coin changer",19,GREEN);label(detail,"Installed: "+C2Settings.changerRevision(viewData())+"\n"+C2Settings.model(viewData()),15,WHITE);btn(detail,"SELECT CHANGER FIRMWARE (.cxp)",()->{flashTarget="changer";firmwareImport.run();},false);if(!changerFile.isEmpty())label(detail,changerFile,13,WHITE);
  label(detail,"Coin validator",19,GREEN);label(detail,"Installed firmware: not separately reported",15,WHITE);btn(detail,"SELECT VALIDATOR FIRMWARE (.cxa / .cxb)",()->{flashTarget="validator";firmwareImport.run();},false);if(!validatorFile.isEmpty())label(detail,validatorFile,13,WHITE);
  btn(detail,"READ NATIVE FIRMWARE VERSIONS (HENRI)",()->nativeServiceRead.run(),false);label(detail,"Firmware selection and inspection only. Flash is independent of WRITE ALL CHANGES. No bootloader transfer is implemented; target compatibility and programming protocol must be established first.",13,WHITE);
  btn(detail,"CLEAR FLASH SELECTION",()->{changerFile="";validatorFile="";changerFirmware=null;validatorFirmware=null;versionPage();},false);
 }
 void firmwareResult(String value,byte[] bytes){if(!requireRead())return;if(value.contains("Length / checksum mismatches: 0\n")&&value.contains("End record: true")){if(flashTarget.equals("changer")){changerFile=value;changerFirmware=bytes.clone();}else if(flashTarget.equals("validator")){validatorFile=value;validatorFirmware=bytes.clone();}}detailPage("Firmware inspection",value);btn(detail,"BACK TO FLASH",()->versionPage(),false);}
 void smallTile(LinearLayout parent,String title,String icon,Runnable action){LinearLayout p=new LinearLayout(a);p.setGravity(Gravity.CENTER_VERTICAL);p.setPadding(dp(8),dp(8),dp(6),dp(8));p.setBackground(rounded(PANEL,0xff30434e));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(66),1);lp.setMargins(dp(3),dp(4),dp(3),dp(4));parent.addView(p,lp);p.addView(new Glyph(a,icon,GREEN),new LinearLayout.LayoutParams(dp(23),dp(23)));TextView tv=label(p,title,14,WHITE);tv.setTypeface(null,android.graphics.Typeface.BOLD);p.setOnClickListener(v->{if(!busy)action.run();});p.setFocusable(true);}

 String fields(String regex,String warning){StringBuilder out=new StringBuilder();if(sessionData!=null)for(String l:Eva.text(viewData()).split("\\r\\n|\\r|\\n"))if(l.matches(regex))out.append(l).append('\n');return (out.length()==0?"Not reported":out.toString())+"\n\n"+warning;}
 void detailPage(String title,String value){leaveDraft.run();leaveDraft=()->{};detail.removeAllViews();btn(detail,"‹ Back",()->show(resultsAvailable?resultsPage:selected?c2:systems),false);label(detail,title,25,WHITE).setTypeface(null,android.graphics.Typeface.BOLD);label(card(detail,PANEL),value,15,WHITE).setTextIsSelectable(true);show(detail);}
 void openReadResults(){
  if(sessionData==null){show(c2);return;}resultsAvailable=true;resultsPage.removeAllViews();
  btn(resultsPage,"‹ Systems",()->leaveSystems(),false);label(resultsPage,"Currenza C2",26,WHITE).setTypeface(null,android.graphics.Typeface.BOLD);
  LinearLayout info=card(resultsPage,PANEL);label(info,C2Settings.paymentSerial(viewData()),16,GREEN);label(info,C2Settings.model(viewData())+" · "+C2Settings.currency(viewData())+"\nMachine: "+C2Settings.machineNumber(viewData())+" · Change: "+C2Settings.inventory(viewData()),14,WHITE);
  label(resultsPage,"Device read · edits kept on phone"+(hasPending()?" · pending changes":"")+(writeOutcomeUnknown?" · previous write not fully verified":""),14,GREEN);label(resultsPage,C2Settings.clockReport(viewData()),14,WHITE);label(resultsPage,nativeNote,12,0xff93a4b1);
  LinearLayout r1=row(resultsPage);smallTile(r1,"Prices","sliders",()->openPrices());smallTile(r1,"Audit","calendar",()->machinePage());
  LinearLayout r2=row(resultsPage);smallTile(r2,"Tubes","tubes",()->tubePage());smallTile(r2,"Flash","cpu",()->versionPage());
  btn(resultsPage,"WRITE ALL CHANGES",()->reviewWrite(),false);
  btn(resultsPage,"READ ANOTHER C2",()->new AlertDialog.Builder(a).setMessage("Replace this session after a successful new read? Pending edits will be discarded.").setNegativeButton("Cancel",null).setPositiveButton("Read",(d,w)->{openPricesAfterRead=false;readPricesAction.run();}).show(),false);
  btn(resultsPage,"CLEAR SESSION",()->new AlertDialog.Builder(a).setMessage("Clear this device and pending changes from RAM? Saved logs and audits are retained.").setNegativeButton("Cancel",null).setPositiveButton("Clear",(d,w)->{resetSession.run();home();show(c2);}).show(),false);
  btn(resultsPage,"NATIVE SERVICE (wired HENRI)",()->nativeServiceRead.run(),false);btn(resultsPage,"Diagnostics / logs",()->show(configMenu),false);show(resultsPage);
 }
 void session(byte[] data,String origin){session(data,origin,null,"");}
 void session(byte[] data,String origin,byte[] extra,String note){leaveDraft=()->{};String serial=C2Settings.paymentSerial(data);if(!serial.equals(draftSerial)||serial.equals("Not reported")){tubeDraft=null;machineDraft=null;}restoreTubeDraft(serial);selected=true;sessionData=data.clone();additionalData=extra==null?null:extra.clone();nativeNote=note;ramCapture=data.clone();ramAdditional=additionalData;ramNote=note;ramOrigin=origin;source=origin;sections.setVisibility(View.VISIBLE);summary.setText("READ OK · "+origin);serialLabel.setText("Payment serial: "+C2Settings.paymentSerial(data));openReadResults();updatePriceInfo();}
 void clearPriceDraft(){ramPriceDraft="";priceDirty=false;staged=null;writeOutcomeUnknown=false;reportedBanks=0;setBankMode(0);hasPriceBaseline=false;writeBaselineReady=false;direct=false;updating=true;for(int i=0;i<100;i++){cash[i].setText("");key[i].setText("");}sync.setChecked(false);for(EditText x:key)x.setEnabled(true);updating=false;editorPanel.setVisibility(View.GONE);}
 void home(){ramWriteOutcomeUnknown=false;leaveDraft=()->{};manualClock="";changerFile="";validatorFile="";changerFirmware=null;validatorFirmware=null;ramClock=false;ramPriceDraft="";ramBank=0;autoClock.setChecked(false);tubeDraft=null;machineDraft=null;draftSerial="";ramCapture=null;ramAdditional=null;additionalData=null;ramOrigin="";ramNote="";nativeNote="";resultsAvailable=false;resultsPage.removeAllViews();sessionData=null;source="";sections.setVisibility(View.VISIBLE);clearPriceDraft();serialLabel.setText("Device not read");summary.setText("Ready to connect");status.setText("Ready · select READ or NEW");}
 boolean restoreSession(){if(ramCapture==null)return false;byte[] b=ramCapture.clone(),extra=ramAdditional;String origin=ramOrigin,note=ramNote,draft=ramPriceDraft;int mode=ramBank;boolean clock=ramClock;clearPriceDraft();showNative(PriceRead.parse(C2Settings.viewData(b,extra),false));writeBaselineReady=false;session(b,origin,extra,note);autoClock.setChecked(clock);writeOutcomeUnknown=ramWriteOutcomeUnknown;if(!draft.isEmpty())try{load(PricePlan.parse(draft),"Restored session");setBankMode(mode);priceDirty=true;}catch(Exception ex){toast(ex.getMessage());}openReadResults();return true;}
 void setBusy(boolean b){busy=b;submit.setEnabled(!b);autoClock.setEnabled(!b);}
 void done(String message){staged=null;writeBaselineReady=false;status.setText(message);summary.setText(message);openReadResults();}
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
    CheckBox chiave=new CheckBox(a);chiave.setText("CHIAVE");chiave.setTextColor(WHITE);chiave.setButtonTintList(android.content.res.ColorStateList.valueOf(GREEN));p.addView(chiave);chiave.setVisibility(bankMode==1?View.GONE:View.VISIBLE);
    CheckBox both=new CheckBox(a);both.setText("SYNC MONETA + CHIAVE");both.setTextColor(WHITE);both.setButtonTintList(android.content.res.ColorStateList.valueOf(GREEN));p.addView(both);both.setVisibility(bankMode==1?View.GONE:View.VISIBLE);both.setOnCheckedChangeListener((v,on)->{if(on){moneta.setChecked(true);chiave.setChecked(true);}moneta.setEnabled(!on);chiave.setEnabled(!on);});
    new AlertDialog.Builder(a,android.R.style.Theme_Material_Dialog_Alert).setTitle("NEW · Direct price").setView(p).setNegativeButton("Cancel",null).setPositiveButton("ADD",(dlg,w)->{
       selection.clearFocus();price.clearFocus();if(!moneta.isChecked()&&!chiave.isChecked()){status.setText("Select MONETA or CHIAVE");return;}
       int n=selection.getValue()-1;updating=true;sync.setChecked(false);for(EditText x:key)x.setEnabled(true);if(moneta.isChecked())cash[n].setText(""+price.getValue());if(bankMode==2&&chiave.isChecked())key[n].setText(""+price.getValue());updating=false;priceDirty=true;editorPanel.setVisibility(View.VISIBLE);status.setText("Direct mode · only entered prices"); 
    }).show();
 }
 void showNative(PriceRead report){direct=false;hasPriceBaseline=false;reportedBanks=report.bankMask();setBankMode(reportedBanks==1?1:reportedBanks==0?0:2);
    try{List<PricePlan.Row> rows=report.rows();load(rows,"");hasPriceBaseline=true;updating=true;sync.setChecked(false);for(EditText field:key)field.setEnabled(true);updating=false;status.setText(rows.size()+" selections loaded · save locally then WRITE");}catch(Exception ex){status.setText(report.summary()+" · "+ex.getMessage());}

 }
 GradientDrawable rounded(int color,int stroke){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(14));if(stroke!=0)d.setStroke(dp(1),stroke);return d;}
 LinearLayout card(LinearLayout parent,int color){LinearLayout p=new LinearLayout(a);p.setOrientation(1);p.setPadding(dp(14),dp(12),dp(14),dp(12));p.setBackground(rounded(color,0));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(7);lp.bottomMargin=dp(5);parent.addView(p,lp);return p;}
 void heading(LinearLayout p,String icon,String title){LinearLayout r=row(p);r.addView(new Glyph(a,icon,GREEN),new LinearLayout.LayoutParams(dp(29),dp(29)));TextView tv=label(r,title,16,WHITE);tv.setTypeface(null,android.graphics.Typeface.BOLD);}
 void actionCard(LinearLayout parent,String title,String subtitle,String icon,Runnable action){LinearLayout p=card(parent,PANEL);LinearLayout r=row(p);r.addView(new Glyph(a,icon,GREEN),new LinearLayout.LayoutParams(dp(26),dp(26)));LinearLayout body=new LinearLayout(a);body.setOrientation(1);LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(0,-2,1);bp.leftMargin=dp(8);r.addView(body,bp);TextView t=label(body,title,15,WHITE);t.setTypeface(null,android.graphics.Typeface.BOLD);label(body,subtitle,12,0xff93a4b1);r.addView(new Glyph(a,"chevron",0xff93a4b1),new LinearLayout.LayoutParams(dp(20),dp(24)));p.setOnClickListener(v->{if(!busy)action.run();});p.setFocusable(true);}
 void tile(LinearLayout parent,String title,String icon,boolean primary,Runnable action){LinearLayout p=new LinearLayout(a);p.setOrientation(1);p.setGravity(Gravity.CENTER);p.setBackground(rounded(primary?GREEN:0xff243741,0));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(82),1);lp.setMargins(dp(3),dp(7),dp(3),dp(5));parent.addView(p,lp);p.addView(new Glyph(a,icon,primary?BG:GREEN),new LinearLayout.LayoutParams(dp(28),dp(28)));TextView tv=label(p,title,17,primary?BG:WHITE);tv.setTypeface(null,android.graphics.Typeface.BOLD);p.setOnClickListener(v->{if(!busy)action.run();});p.setFocusable(true);p.setContentDescription(title);}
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
       case "upload":c.drawLine(12,3,12,16,pen);c.drawLine(7,8,12,3,pen);c.drawLine(12,3,17,8,pen);c.drawLine(4,15,4,21,pen);c.drawLine(4,21,20,21,pen);c.drawLine(20,21,20,15,pen);break;
       case "tubes":for(int j=3;j<=17;j+=7)c.drawRoundRect(j,4,j+4,21,1,1,pen);break;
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
 void load(List<PricePlan.Row> rs,String n){if(bankMode==0||!n.isEmpty()){boolean anyKey=false;for(PricePlan.Row r:rs)if(r.keyPrice!=null)anyKey=true;setBankMode(anyKey?2:1);}selected=true;sections.setVisibility(View.VISIBLE);editorPanel.setVisibility(View.VISIBLE);updating=true;boolean equal=true;for(int i=0;i<100;i++){cash[i].setText("");key[i].setText("");}for(PricePlan.Row r:rs){cash[r.cash-1].setText(PricePlan.value(r.price));key[r.cash-1].setText(PricePlan.value(r.keyPrice));if(!PricePlan.value(r.price).equals(PricePlan.value(r.keyPrice)))equal=false;}sync.setChecked(equal);for(EditText e:key)e.setEnabled(!equal);name.setText(n);search.setText("");updating=false;status.setText(rs.size()+" çifte të ngarkuara");priceDirty=!n.isEmpty();}
 JSONObject json()throws Exception{JSONArray arr=new JSONArray();for(int i=0;i<100;i++){String c=cash[i].getText().toString().trim(),k=bankMode==1?"":key[i].getText().toString().trim();if(c.isEmpty()&&k.isEmpty())continue;JSONObject o=new JSONObject();o.put("button",i+1);o.put("chiaveButton",i+101);o.put("price",c.isEmpty()?JSONObject.NULL:c);o.put("chiavePrice",k.isEmpty()?JSONObject.NULL:k);o.put("status","READY");arr.put(o);}JSONObject o=new JSONObject().put("format","H8-price-plan-v1").put("lines",arr);PricePlan.parse(o.toString());return o;}
 void saveForWrite()throws Exception{
    String n="Price_"+new java.text.SimpleDateFormat("yyyyMMdd_HHmmss_SSS",Locale.ROOT).format(new Date())+".json";
    android.util.AtomicFile af=new android.util.AtomicFile(new File(dir,n));byte[] bytes=json().toString(2).getBytes(StandardCharsets.UTF_8);
    FileOutputStream out=af.startWrite();try{out.write(bytes);af.finishWrite(out);}catch(IOException ex){af.failWrite(out);throw ex;}
    name.setText(n);status.setText("Saved "+n+" · writing");
 }
 void save(){try{String n=name.getText().toString().trim();if(n.isEmpty()||!n.matches("[\\p{L}\\p{N} _.-]{1,80}")||n.equals(".")||n.equals(".."))throw new IOException("Vendos emrin e file");if(!n.toLowerCase(Locale.ROOT).endsWith(".json"))n+=".json";final String filename=n;final byte[] bytes=json().toString(2).getBytes(StandardCharsets.UTF_8);File f=new File(dir,filename);if(f.exists()){new AlertDialog.Builder(a).setMessage("Zëvendëso "+filename+"?").setNegativeButton("Anulo",null).setPositiveButton("Po",(d,w)->write(f,bytes)).show();}else write(f,bytes);}catch(Exception e){status.setText(e.getMessage());}}
 void write(File f,byte[] bytes){try{android.util.AtomicFile af=new android.util.AtomicFile(f);FileOutputStream out=af.startWrite();try{out.write(bytes);af.finishWrite(out);}catch(IOException e){af.failWrite(out);throw e;}if(Build.VERSION.SDK_INT>=29){ContentValues v=new ContentValues();v.put(MediaStore.MediaColumns.DISPLAY_NAME,f.getName());v.put(MediaStore.MediaColumns.MIME_TYPE,"application/json");v.put(MediaStore.MediaColumns.RELATIVE_PATH,Environment.DIRECTORY_DOWNLOADS+"/H8 IrDA/Prices");v.put(MediaStore.MediaColumns.IS_PENDING,1);android.net.Uri u=a.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,v);if(u==null)throw new IOException("Eksporti dështoi");try{try(OutputStream o=a.getContentResolver().openOutputStream(u)){if(o==null)throw new IOException("Eksporti dështoi");o.write(bytes);}v.clear();v.put(MediaStore.MediaColumns.IS_PENDING,0);a.getContentResolver().update(u,v,null,null);}catch(Exception e){a.getContentResolver().delete(u,null,null);throw e;}}status.setText("Ruajtur: "+f.getName());}catch(Exception e){status.setText("File lokal / eksport: "+e.getMessage());}}
 void addSavedFiles(LinearLayout p,Runnable open){label(p,"Price files · JSON",17,GREEN);File[] fs=dir.listFiles((d,n)->n.endsWith(".json"));if(fs==null)return;Arrays.sort(fs,Comparator.comparing(File::getName,String.CASE_INSENSITIVE_ORDER));for(File f:fs)btn(p,f.getName()+"  ·  OPEN",()->{try{byte[] b=new android.util.AtomicFile(f).readFully();if(!requireRead())return;clearPriceDraft();load(PricePlan.parse(new String(b,StandardCharsets.UTF_8)),f.getName());direct=true;openPrices();open.run();}catch(Exception e){Toast.makeText(a,e.getMessage(),Toast.LENGTH_LONG).show();}},false);}
}
