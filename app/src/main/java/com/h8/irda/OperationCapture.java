package com.h8.irda;
import android.content.*;import java.io.*;import java.nio.charset.StandardCharsets;import java.text.SimpleDateFormat;import java.util.*;import java.util.zip.*;
final class OperationCapture{
 final Context context;final String operation;final long start=System.currentTimeMillis();final Map<String,byte[]> files=new LinkedHashMap<>();final StringBuilder wire=new StringBuilder();boolean capped;
 OperationCapture(Context c,String op){context=c;operation=op;}
 static File directory(Context c){File d=new File(c.getFilesDir(),"operation-logs");d.mkdirs();return d;}
 void put(String name,byte[] bytes){if(bytes!=null)files.put(name,bytes.clone());}
 void wire(String dir,byte[] b,int n){if(wire.length()>4000000){capped=true;return;}wire.append(System.currentTimeMillis()).append(' ').append(dir).append(' ').append(Ddcmp.hex(Arrays.copyOf(b,n),n)).append('\n');}
 File finish(String serial,String outcome,String logs)throws IOException{
  String id=serial==null?"unknown":serial.replaceAll("[^A-Za-z0-9_-]","_");String stamp=new SimpleDateFormat("yyyyMMdd_HHmmss_SSS",Locale.ROOT).format(new Date(start));
  File dest=new File(directory(context),id+"_"+operation+"_"+stamp+".zip");android.util.AtomicFile atomic=new android.util.AtomicFile(dest);FileOutputStream stream=atomic.startWrite();
  try{ByteArrayOutputStream buffer=new ByteArrayOutputStream();try(ZipOutputStream z=new ZipOutputStream(buffer)){put("summary.txt",("Device: "+serial+"\nOperation: "+operation+"\nOutcome: "+outcome+"\nWire capped: "+capped+"\n").getBytes(StandardCharsets.UTF_8));put("communication.txt",logs.getBytes(StandardCharsets.UTF_8));put("wire.txt",wire.toString().getBytes(StandardCharsets.UTF_8));for(Map.Entry<String,byte[]> e:files.entrySet()){z.putNextEntry(new ZipEntry(e.getKey()));z.write(e.getValue());z.closeEntry();}}stream.write(buffer.toByteArray());atomic.finishWrite(stream);return dest;}catch(IOException ex){atomic.failWrite(stream);throw ex;}
 }
}
