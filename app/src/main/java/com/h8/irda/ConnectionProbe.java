package com.h8.irda;
import android.content.Context;
import android.net.*;
import java.net.*;
import java.io.*;
import java.util.*;

final class ConnectionProbe {
 static String run(Context context,ServerTransfer.Config c)throws Exception{
  if(c.mobilePort==0)throw new IOException("Vendosni portën");
  InetAddress ip=InetAddress.getByName(c.address());
  ConnectivityManager cm=(ConnectivityManager)context.getSystemService(Context.CONNECTIVITY_SERVICE);
  StringBuilder out=new StringBuilder();
  List<Network> vpns=new ArrayList<>();
  for(Network n:cm.getAllNetworks()){
   NetworkCapabilities caps=cm.getNetworkCapabilities(n);
   if(caps!=null&&caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN))vpns.add(n);
  }
  out.append("VPN visible: ").append(vpns.size()).append('\n');
  Network active=cm.getActiveNetwork();
  if(active!=null){
   NetworkCapabilities caps=cm.getNetworkCapabilities(active);
   out.append("Default: ").append(caps!=null&&caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)?"VPN":"non-VPN").append('\n');
  }
  boolean connected=false;
  for(Network n:vpns){
   LinkProperties lp=cm.getLinkProperties(n);
   out.append("\nVPN interface: ").append(lp==null?"unknown":lp.getInterfaceName()).append('\n');
   boolean routed=false;
   if(lp!=null){
    out.append("Addresses: ").append(lp.getLinkAddresses()).append('\n');
    for(RouteInfo route:lp.getRoutes())if(route.getDestination().contains(ip)){routed=true;out.append("Matching route: ").append(route.getDestination()).append('\n');}
   }
   if(!routed){out.append("No matching VPN route\n");continue;}
   try(Socket socket=n.getSocketFactory().createSocket()){
    socket.connect(new InetSocketAddress(ip,c.mobilePort),7000);
    connected=true;
    out.append("VPN TCP OK; source: ").append(socket.getLocalAddress().getHostAddress()).append('\n');
   }catch(Exception e){out.append("VPN TCP failed: ").append(e.getMessage()).append('\n');continue;}
   try{
    URL url=new URL("http://"+ip.getHostAddress()+":"+c.mobilePort+"/");
    HttpURLConnection http=(HttpURLConnection)n.openConnection(url,java.net.Proxy.NO_PROXY);
    http.setConnectTimeout(7000);http.setReadTimeout(7000);http.setInstanceFollowRedirects(false);
    try{out.append("VPN HTTP: ").append(http.getResponseCode()).append('\n');}finally{http.disconnect();}
   }catch(Exception e){out.append("VPN HTTP failed: ").append(e.getMessage()).append('\n');}
   break;
  }
  if(!connected){
   try(Socket socket=new Socket()){
    socket.connect(new InetSocketAddress(ip,c.mobilePort),7000);
    connected=true;
    out.append("\nDefault TCP OK; source: ").append(socket.getLocalAddress().getHostAddress()).append('\n');
   }catch(Exception e){out.append("\nDefault TCP failed: ").append(e.getMessage()).append('\n');}
   if(connected)try{
    HttpURLConnection http=(HttpURLConnection)new URL("http://"+ip.getHostAddress()+":"+c.mobilePort+"/").openConnection(java.net.Proxy.NO_PROXY);
    http.setConnectTimeout(7000);http.setReadTimeout(7000);http.setInstanceFollowRedirects(false);
    try{out.append("Default HTTP: ").append(http.getResponseCode()).append('\n');}finally{http.disconnect();}
   }catch(Exception e){out.append("Default HTTP failed: ").append(e.getMessage()).append('\n');}
  }
  out.append("\n").append(connected?"TCP reachable; GD transfer not yet verified":"TCP unreachable; check VPN route / peer.");
  return out.toString();
 }
}
