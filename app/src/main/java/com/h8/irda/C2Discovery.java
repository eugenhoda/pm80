package com.h8.irda;
import java.util.*;
import java.io.*;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;

final class C2Discovery {
    // Fail closed at the USB transport: no programming, deletion, or memory commands.
    static void checkRequest(byte[] b)throws IOException{
        if(b.length==8 && Ddcmp.u(b[0])==5 && Ddcmp.valid(b,0,6)){
            int cmd=Ddcmp.u(b[1]);if(cmd==1||cmd==2||cmd==6)return;
        }
        if(b.length>=12 && Ddcmp.u(b[0])==0x81 && Ddcmp.valid(b,0,6)){
            int n=Ddcmp.u(b[1])|((Ddcmp.u(b[2])&63)<<8);
            if(n+10==b.length&&n>=2&&Ddcmp.valid(b,8,n)&&Ddcmp.u(b[8])==0x77){
                int cmd=Ddcmp.u(b[9]);
                if(cmd==0xe0&&n==16)return;
                if(cmd==0xff&&n==2)return;
                if(cmd==0xe2&&n==9&&b[10]==0&&b[12]==1&&b[13]==0&&b[14]==0&&b[15]==0&&b[16]==0){
                    int list=Ddcmp.u(b[11]);if(list==2||list==50||list==64)return;
                }
            }
        }
        throw new IOException("Blocked non-read-only or invalid request");
    }
    static String field(String[] r,int n){return n<r.length&&!r[n].isEmpty()?r[n]:"Not reported";}
    static String currency(String code){
        if(code.equals("1008")||code.equals("008"))return "ALL (Albanian lek)";
        if(code.equals("1978")||code.equals("978"))return "EUR (euro)";
        return "Unknown / other";
    }
    static String who(byte[] b){
        if(b==null)return "Not reported";
        StringBuilder s=new StringBuilder();
        if(b.length>=15)s.append("WHO serial: ").append(new String(b,7,8,StandardCharsets.US_ASCII).trim()).append('\n');
        if(b.length>=16)s.append("WHO software byte: ").append(String.format(Locale.ROOT,"0x%02X",b[15]&255)).append('\n');
        if(b.length>=17)s.append("Manufacturer byte: ").append(String.format(Locale.ROOT,"0x%02X",b[16]&255)).append('\n');
        if(b.length>=18)s.append("Extra reads: ").append(b[17]&255).append('\n');
        if(b.length>=21)s.append("Buffer field: ").append(((b[19]&255)<<8)|(b[20]&255)).append('\n');
        return s.toString();
    }
    static String section(String group,Map<Integer,byte[]> lists,Map<Integer,byte[]> identities){
        StringBuilder s=new StringBuilder();
        for(Map.Entry<Integer,byte[]> en:lists.entrySet()){
            StringBuilder part=new StringBuilder();
            int scale=-1;
            for(String line:Eva.text(en.getValue()).split("\\r\\n|\\r|\\n")){
                String[] r=line.split("\\*",-1);
                if((r[0].equals("ID4")||r[0].equals("IC4"))&&field(r,1).matches("[0-4]"))scale=Integer.parseInt(r[1]);
            }
            for(String line:Eva.text(en.getValue()).split("\\r\\n|\\r|\\n")){
                String[] r=line.split("\\*",-1);String id=r[0];
                switch(group){
                    case "Device":
                        if(id.equals("ID1")||id.equals("IC1"))part.append("Serial: ").append(field(r,1)).append("\nModel: ").append(field(r,2)).append("\nBuild: ").append(field(r,3)).append("\nMachine asset number: ").append(field(r,6)).append("\n");
                        if(id.matches("^(CA1|CC1|CB1|MA[23]|MC[23])$"))part.append(line).append('\n');break;
                    case "Currency":
                        if(id.equals("ID4")||id.equals("IC4"))part.append("Currency: ").append(currency(field(r,2))).append("\nRaw currency code: ").append(field(r,2)).append("\nDecimal position: ").append(field(r,1)).append("\nDescription: ").append(field(r,3)).append('\n');break;
                    case "Audit module":
                        if(id.equals("ID1")||id.equals("IC1"))part.append("Machine serial: ").append(field(r,1)).append("\nAsset number: ").append(field(r,6)).append('\n');
                        if(id.equals("ID5")||id.equals("IC5"))part.append("Date: ").append(field(r,1)).append("\nTime: ").append(field(r,2)).append("\nSeconds: ").append(field(r,3)).append('\n');break;
                    case "Tubes / coins":
                        if(id.equals("CA15"))part.append("Total tube value: ").append(money(field(r,1),scale)).append("\nRaw: ").append(line).append('\n');
                        if(id.equals("CA17"))part.append("Coin type ").append(field(r,1)).append(" · value ").append(money(field(r,2),scale)).append(" · count ").append(field(r,3)).append('\n');
                        break;
                    case "Prices":
                        if(id.equals("LA1")||id.equals("LC1"))part.append("Bank ").append(field(r,1)).append(" | ").append(field(r,2)).append(" | ").append(money(field(r,3),scale)).append('\n');break;
                    case "Firmware":
                        if(id.matches("^(ID1|IC1|CA1|CC1|CB1|MA[23]|MC[23])$"))part.append(line).append('\n');break;
                    case "Native blocks":
                        if(id.matches("^(MA[1-5]|MC[1-5])$"))part.append(line).append('\n');break;
                    case "All records":part.append(line).append('\n');break;
                }
            }
            if(part.length()>0)s.append("LIST ").append(en.getKey()).append('\n').append(part).append('\n');
        }
        if(group.equals("Device")||group.equals("Firmware"))for(Map.Entry<Integer,byte[]> e:identities.entrySet())s.append("WHO · List ").append(e.getKey()).append('\n').append(who(e.getValue())).append('\n');
        if(s.length()==0)s.append("Not reported by the device.\n");
        if(group.equals("Tubes / coins"))s.append("\nCoin counts may combine tubes with the same denomination. A–F mapping, reserve and capacity are not known.");
        if(group.equals("Firmware"))s.append("\nPer-module firmware and currency/configuration block numbers are not inferred from WHO. No flashing enabled.");
        if(group.equals("Currency"))s.append("\nCurrency code alone does not identify the validator dataset or base coin value.");
        return s.toString();
    }
    static String money(String raw,int scale){try{return scale<0?raw+" (raw)":new BigDecimal(raw).movePointLeft(scale).toPlainString();}catch(Exception ex){return raw;}}
}
