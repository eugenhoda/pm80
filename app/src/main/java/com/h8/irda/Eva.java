package com.h8.irda;
import java.nio.charset.StandardCharsets;
import java.util.regex.*;
import java.util.*;

public final class Eva {
    static String text(byte[] data){return new String(data,StandardCharsets.ISO_8859_1);}
    static boolean looksComplete(byte[] b){String s=text(b);return Pattern.compile("(?m)^DXS\\*.*").matcher(s).find()&&Pattern.compile("(?m)^DXE(?:\\*[^\\r\\n]*)?\\s*$").matcher(s).find()&&Pattern.compile("(?m)^ST\\*.*").matcher(s).find()&&Pattern.compile("(?m)^SE\\*.*").matcher(s).find();}
    static String field(String[] r,int i){return i<r.length&&!r[i].isEmpty()?r[i]:"—";}
    static void add(StringBuilder s,String label,String[] r,int i){s.append(label).append(": ").append(field(r,i)).append('\n');}
    static Set<String> identifiers(byte[] data){Set<String> ids=new LinkedHashSet<>();Matcher m=Pattern.compile("(?i)\\b(?:NRI|SHP|NOVE9)[A-Z0-9]{4,30}").matcher(text(data));while(m.find())ids.add(m.group().toUpperCase(Locale.ROOT));return ids;}
    static String identityLabel(byte[] data){Set<String> ids=identifiers(data);if(!ids.isEmpty())return String.join(", ",ids);for(String line:text(data).split("\\r\\n|\\r|\\n")){String[] r=line.split("\\*",-1);if(r.length>1&&r[0].equals("ID1")&&!r[1].trim().isEmpty())return r[1].trim();}return "I panjohur";}
    static String events(byte[] data){StringBuilder s=new StringBuilder();for(String l:text(data).split("\\r\\n|\\r|\\n"))if(l.matches("^EA[0-9]+\\*.*"))s.append(l).append('\n');return s.toString();}
    public static String summary(byte[] b){
        String raw=text(b);StringBuilder head=new StringBuilder(),sales=new StringBuilder(),products=new StringBuilder();int lines=0;String selection="—";Set<String> ids=new LinkedHashSet<>();
        Matcher m=Pattern.compile("(?i)\\b(?:NRI|SHP|NOVE9)[A-Z0-9]{4,30}").matcher(raw);while(m.find())ids.add(m.group());
        head.append("Payment identifiers: ").append(ids.isEmpty()?"—":String.join(", ",ids)).append('\n');
        for(String line:raw.split("\\r\\n|\\r|\\n")){String[] r=line.trim().split("\\*",-1);if(r.length==0)continue;lines++;switch(r[0]){
            case "ID1": add(head,"Machine serial",r,1);add(head,"Model",r,2);add(head,"Asset ID",r,6);break;
            case "VA1":add(sales,"Total sales since initialization (VA101)",r,1);add(sales,"Total paid vends (VA102)",r,2);add(sales,"Sales since reset (VA103)",r,3);add(sales,"Paid vends since reset (VA104)",r,4);break;
            case "CA2":add(sales,"Cash sales since initialization (CA201)",r,1);add(sales,"Cash sales since reset (CA203)",r,3);break;
            case "DA2":add(sales,"Cashless sales since initialization (DA201)",r,1);add(sales,"Cashless sales since reset (DA203)",r,3);break;
            case "PA1":selection=field(r,1);products.append("Selection ").append(selection).append(" | Price ").append(field(r,2)).append('\n');break;
            case "PA2":products.append("  ").append(selection).append(" | lifetime qty ").append(field(r,1)).append(" | interim qty ").append(field(r,3)).append(" | raw ").append(line).append('\n');break;
            case "LA1":products.append("Price list ").append(field(r,1)).append(" | Selection ").append(field(r,2)).append(" | Price ").append(field(r,3)).append('\n');break;
            case "ID5":add(head,"Machine date (ID501)",r,1);add(head,"Machine time (ID502)",r,2);break;
            case "ID4":add(head,"Decimal position (ID401)",r,1);add(head,"Currency description (ID403)",r,3);break;
            case "DXS":case "EA1":break;
        }}
        return (looksComplete(b)?"EVA transaction markers present":"Partial/unrecognized report")+"\n"+b.length+" bytes / "+lines+" lines\n\n"+head+"\nSALES (raw EVA units)\n"+sales+"\nSELECTIONS\n"+products;
    }
}
