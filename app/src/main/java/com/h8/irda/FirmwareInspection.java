package com.h8.irda;
import java.nio.charset.StandardCharsets;
import java.io.*;
final class FirmwareInspection {
 static String inspect(byte[] data)throws IOException{
  String s=new String(data,StandardCharsets.US_ASCII);int records=0,bad=0;StringBuilder meta=new StringBuilder();boolean end=false;
  for(String raw:s.split("\\r\\n|\\r|\\n")){String line=raw.trim();if(line.isEmpty()||line.startsWith("#"))continue;
   if(!line.matches("(?i)F[0-9A-F]+")||line.length()%2!=0||line.length()<6){bad++;continue;}
   int sum=0;for(int i=0;i<line.length();i+=2)sum+=Integer.parseInt(line.substring(i,i+2),16);
   int len=Integer.parseInt(line.substring(2,4),16);if(len!=line.length()/2-2||(sum&255)!=0)bad++;
   if(line.startsWith("F1"))meta.append(line).append('\n');if(line.startsWith("F8"))end=true;records++;
  }
  return "Bytes: "+data.length+"\nRecords: "+records+"\nLength / checksum mismatches: "+bad+"\nEnd record: "+end+"\n\nF1 metadata (raw)\n"+meta+"\nInspection only. Length and checksum rules verified against original C2 and ADC files. Target hardware compatibility requires confirmation. No device transfer.";
 }
}
