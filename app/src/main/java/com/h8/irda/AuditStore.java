package com.h8.irda;
import android.content.*;import android.os.*;import android.provider.MediaStore;import android.net.Uri;import android.util.AtomicFile;import java.io.*;import java.text.SimpleDateFormat;import java.util.*;import org.json.*;
final class AuditStore {
 final Context c;final File dir;
 AuditStore(Context c){this.c=c;dir=new File(c.getFilesDir(),"audits");dir.mkdirs();}
 static class Entry {final String id;final JSONObject meta;Entry(String id,JSONObject m){this.id=id;meta=m;}String get(String k){return meta.optString(k,"");}boolean sent(){return meta.optBoolean("sent");}}
 static String safe(String s){s=s.replaceAll("[^\\p{L}\\p{N}._ -]","_").trim();return s.isEmpty()?"Unknown":s.substring(0,Math.min(60,s.length()));}
 void write(File f,byte[] data)throws IOException{AtomicFile a=new AtomicFile(f);FileOutputStream out=a.startWrite();try{out.write(data);a.finishWrite(out);}catch(IOException e){a.failWrite(out);throw e;}}
 void update(Entry e)throws Exception{write(new File(dir,e.id+".json"),e.meta.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));}
 byte[] data(Entry e)throws IOException{return new AtomicFile(new File(dir,e.id+".EVA")).readFully();}
 Entry save(byte[] data,String client,ServerTransfer.Operator op)throws Exception{if(!Eva.looksComplete(data))throw new IOException("Audit incomplete");String hash=ServerTransfer.hash(data);String id=hash+"_"+(op==null?"pending":op.folder);File f=new File(dir,id+".json");if(f.exists())return new Entry(id,new JSONObject(new String(new AtomicFile(f).readFully(),java.nio.charset.StandardCharsets.UTF_8)));JSONObject m=new JSONObject();m.put("client",client);m.put("operator",op==null?"":op.name);m.put("folder",op==null?"":op.folder);m.put("serial",String.join(", ",Eva.identifiers(data)));m.put("time",System.currentTimeMillis());m.put("sent",false);m.put("filename",safe(client)+"_"+safe(op==null?"":op.name)+"_"+new SimpleDateFormat("yyyyMMdd_HHmmss",Locale.ROOT).format(new Date())+"_"+hash.substring(0,8)+".EVA");write(new File(dir,id+".EVA"),data);Entry e=new Entry(id,m);update(e);return e;}
 // A collection gets its own durable entry before FINISH. No duplicate FINISH for the same bytes.
 synchronized Entry saveCollection(byte[] data)throws Exception{
  if(!Eva.looksComplete(data))throw new IOException("Incomplete audit");
  String hash=ServerTransfer.hash(data),id=hash+"_collection";
  File meta=new File(dir,id+".json"),raw=new File(dir,id+".EVA");
  if(meta.exists())throw new IOException("Identical collection already saved; FINISH not sent. Check existing audit.");
  JSONObject m=new JSONObject();m.put("client","");m.put("operator","");m.put("folder","");m.put("serial",String.join(", ",Eva.identifiers(data)));m.put("time",System.currentTimeMillis());m.put("sent",false);
  m.put("filename","Audit_"+safe(Eva.identityLabel(data))+"_"+new SimpleDateFormat("yyyyMMdd_HHmmss",Locale.ROOT).format(new Date())+"_"+hash.substring(0,8)+".EVA");
  m.put("collectionStatus","FINISH_PENDING_OR_UNKNOWN");m.put("auditList",1);
  write(raw,data);Entry e=new Entry(id,m);update(e);
  if(!Arrays.equals(data,data(e)))throw new IOException("Saved audit readback mismatch");
  return e;
 }
 List<Entry> list(){List<Entry> es=new ArrayList<>();File[] fs=dir.listFiles((d,n)->n.endsWith(".json"));if(fs!=null)for(File f:fs)try{es.add(new Entry(f.getName().substring(0,f.getName().length()-5),new JSONObject(new String(new AtomicFile(f).readFully(),java.nio.charset.StandardCharsets.UTF_8))));}catch(Exception ignored){}es.sort((a,b)->Long.compare(b.meta.optLong("time"),a.meta.optLong("time")));return es;}
 void export(Entry e,byte[] data)throws Exception{if(!e.get("copy").isEmpty())return;if(Build.VERSION.SDK_INT>=29){ContentValues v=new ContentValues();v.put(MediaStore.MediaColumns.DISPLAY_NAME,e.get("filename"));v.put(MediaStore.MediaColumns.MIME_TYPE,"application/octet-stream");v.put(MediaStore.MediaColumns.RELATIVE_PATH,Environment.DIRECTORY_DOWNLOADS+"/H8 IrDA");v.put(MediaStore.MediaColumns.IS_PENDING,1);Uri u=c.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,v);if(u==null)throw new IOException("Cannot create phone copy");try{try(OutputStream o=c.getContentResolver().openOutputStream(u,"w")){if(o==null)throw new IOException("Cannot open phone copy");o.write(data);}try(InputStream in=c.getContentResolver().openInputStream(u)){if(in==null)throw new IOException("Cannot verify copy");ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1){out.write(b,0,n);if(out.size()>data.length)throw new IOException("Copy mismatch");}if(!Arrays.equals(data,out.toByteArray()))throw new IOException("Copy mismatch");}v.clear();v.put(MediaStore.MediaColumns.IS_PENDING,0);if(c.getContentResolver().update(u,v,null,null)!=1)throw new IOException("Cannot finalize copy");}catch(Exception ex){c.getContentResolver().delete(u,null,null);throw ex;}e.meta.put("copy",u.toString());}else{File folder=c.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);if(folder==null)throw new IOException("Phone storage unavailable");File f=new File(folder,e.get("filename"));write(f,data);e.meta.put("copy",f.getAbsolutePath());}update(e);}
}
