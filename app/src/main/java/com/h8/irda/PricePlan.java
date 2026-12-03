package com.h8.irda;
import java.math.BigDecimal;import java.util.*;import org.json.*;
final class PricePlan {
 static final class Row{final int cash,key;final BigDecimal price;Row(int c,int k,BigDecimal p){cash=c;key=k;price=p;}}
 static List<Row> parse(String json)throws Exception{Object root=new JSONTokener(json).nextValue();JSONArray lines=root instanceof JSONArray?(JSONArray)root:((JSONObject)root).optJSONArray("lines");if(lines==null)throw new IllegalArgumentException("JSON: lines missing");List<Row> out=new ArrayList<>();Set<Integer> used=new HashSet<>();for(int i=0;i<lines.length();i++){JSONObject r=lines.getJSONObject(i);if(!"READY".equalsIgnoreCase(r.optString("status")))continue;int m=new BigDecimal(r.getString("button")).intValueExact(),k=new BigDecimal(r.getString("chiaveButton")).intValueExact();BigDecimal p=new BigDecimal(r.getString("price"));if(m<1||m>100||k!=m+100||p.signum()<0||!used.add(m))throw new IllegalArgumentException("Invalid or duplicate selection: "+m);out.add(new Row(m,k,p));}if(out.isEmpty())throw new IllegalArgumentException("No READY rows");out.sort(Comparator.comparingInt(r->r.cash));return out;}
}
