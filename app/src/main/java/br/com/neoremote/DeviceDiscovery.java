package br.com.neoremote;

import android.content.Context;
import android.net.nsd.*;
import android.net.wifi.WifiManager;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;
import java.util.regex.Matcher;

/** Read-only local announcements: no credentials, no arbitrary Internet URLs, no control commands. */
final class DeviceDiscovery {
    private static final String[] TYPES={"_androidtvremote2._tcp.","_androidtvremote._tcp.","_googlecast._tcp.","_airplay._tcp.","_ipp._tcp.","_ipps._tcp.","_smb._tcp.","_http._tcp.","_workstation._tcp."};
    private static final class Found {
        final NsdServiceInfo service; final String type;
        Found(NsdServiceInfo s,String t){service=s;type=t;}
    }
    static void mdns(ScanController c) throws Exception {
        NsdManager manager=(NsdManager)c.activity.getSystemService(Context.NSD_SERVICE);
        if(manager==null)return;
        List<Found> found=Collections.synchronizedList(new ArrayList<>());
        List<NsdManager.DiscoveryListener> listeners=new ArrayList<>();
        for(String type:TYPES){
            NsdManager.DiscoveryListener listener=new NsdManager.DiscoveryListener(){
                public void onDiscoveryStarted(String t){}
                public void onDiscoveryStopped(String t){}
                public void onStartDiscoveryFailed(String t,int e){}
                public void onStopDiscoveryFailed(String t,int e){}
                public void onServiceLost(NsdServiceInfo s){}
                public void onServiceFound(NsdServiceInfo s){
                    synchronized(found){if(found.size()<48)found.add(new Found(s,type));}
                }
            };
            try{manager.discoverServices(type,NsdManager.PROTOCOL_DNS_SD,listener);listeners.add(listener);}
            catch(Exception ignored){}
        }
        try{Thread.sleep(3500);}finally{
            for(NsdManager.DiscoveryListener listener:listeners)try{manager.stopServiceDiscovery(listener);}catch(Exception ignored){}
        }
        List<Found> copy;
        synchronized(found){copy=new ArrayList<>(found);}
        copy.sort(Comparator.comparingInt(x->x.type.contains("androidtv")?0:x.type.contains("cast")||x.type.contains("airplay")?1:2));
        Set<String> seen=new HashSet<>();long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(17);
        for(Found f:copy){
            if(System.nanoTime()>deadline)break;
            String key=f.type+"|"+f.service.getServiceName();if(!seen.add(key))continue;
            CountDownLatch latch=new CountDownLatch(1);AtomicBoolean active=new AtomicBoolean(true);
            try{
                manager.resolveService(f.service,new NsdManager.ResolveListener(){
                    public void onResolveFailed(NsdServiceInfo s,int error){latch.countDown();}
                    public void onServiceResolved(NsdServiceInfo s){
                        try{
                            if(!active.getAndSet(false))return;
                            InetAddress host=s.getHost();if(!(host instanceof Inet4Address))return;
                            String ip=host.getHostAddress(),name=s.getServiceName();
                            String kind="Dispositivo de rede";int priority=15;
                            if(f.type.contains("androidtv")){kind="Android TV provável";priority=85;}
                            else if(f.type.contains("cast")){kind="Dispositivo Cast / mídia";priority=55;}
                            else if(f.type.contains("airplay")){kind="Dispositivo AirPlay / mídia";priority=55;}
                            else if(f.type.contains("ipp")){kind="Impressora";priority=70;}
                            else if(f.type.contains("smb")||f.type.contains("workstation")){kind="Computador / servidor";priority=45;}
                            if(isTv(name)){kind="Smart TV provável";priority=Math.max(priority,70);}
                            c.advertise(ip,name,60,kind,priority,"mDNS "+f.type.replace("._tcp.",""));
                        }finally{latch.countDown();}
                    }
                });
                latch.await(1000,TimeUnit.MILLISECONDS);active.set(false);
            }catch(Exception ignored){}
        }
    }
    static void ssdp(ScanController c,WifiManager wifi) throws Exception {
        WifiManager.MulticastLock lock=null;
        try{
            if(wifi!=null){lock=wifi.createMulticastLock("neo-device-discovery");lock.setReferenceCounted(false);lock.acquire();}
            try(DatagramSocket sock=new DatagramSocket(new InetSocketAddress(InetAddress.getByName(c.ownIp),0))){
                sock.setSoTimeout(300);
                for(String target:new String[]{"ssdp:all","urn:schemas-upnp-org:device:MediaRenderer:1","urn:dial-multiscreen-org:service:dial:1"}){
                    byte[] request=("M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\nMAN: \"ssdp:discover\"\r\nMX: 2\r\nST: "+target+"\r\n\r\n").getBytes(StandardCharsets.US_ASCII);
                    sock.send(new DatagramPacket(request,request.length,InetAddress.getByName("239.255.255.250"),1900));
                }
                Set<String> locations=new HashSet<>();long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(6);
                while(System.nanoTime()<deadline){
                    try{
                        byte[] data=new byte[8192];DatagramPacket packet=new DatagramPacket(data,data.length);sock.receive(packet);
                        String ip=packet.getAddress().getHostAddress();if(!c.accepts(ip))continue;
                        Map<String,String> fields=headers(new String(packet.getData(),0,packet.getLength(),StandardCharsets.UTF_8));
                        String server=fields.getOrDefault("server",""),st=fields.getOrDefault("st",""),location=fields.getOrDefault("location","");
                        String clues=server+" "+st+" "+fields.getOrDefault("usn","");
                        String kind=guessKind(clues);
                        c.advertise(ip,"",0,kind,kindPriority(kind),"UPnP / SSDP");
                        if(!location.isEmpty()&&locations.size()<12&&locations.add(location)){
                            String xml=description(ip,location);if(xml.isEmpty())continue;
                            String name=tag(xml,"friendlyName"),maker=tag(xml,"manufacturer"),model=tag(xml,"modelName"),type=tag(xml,"deviceType");
                            kind=guessKind(clues+" "+name+" "+maker+" "+model+" "+type);
                            String detail=(maker+" "+model).trim();
                            c.advertise(ip,name.isEmpty()?detail:name,90,kind,kindPriority(kind),detail.isEmpty()?"UPnP descrição":detail);
                        }
                    }catch(SocketTimeoutException ignored){}
                }
            }
        }finally{if(lock!=null&&lock.isHeld())lock.release();}
    }
    static Map<String,String> headers(String text){
        Map<String,String> result=new HashMap<>();
        for(String line:text.split("\\r?\\n")){int colon=line.indexOf(':');if(colon>0)result.put(line.substring(0,colon).trim().toLowerCase(Locale.ROOT),line.substring(colon+1).trim());}
        return result;
    }
    static boolean isTv(String s){
        String v=s.toLowerCase(Locale.ROOT);
        return v.contains("neosansung")||v.contains("neosunsumg")||v.contains("android tv")||v.contains("google tv")||v.contains("smart tv")||v.contains("television")||v.matches("(?s).*\\btv\\b.*");
    }
    static String guessKind(String clues){
        String s=clues.toLowerCase(Locale.ROOT);
        if(isTv(clues))return "Smart TV provável";
        if(s.contains("internetgatewaydevice")||s.contains("wanipconnection")||s.contains("router"))return "Roteador / gateway";
        if(s.contains("printer")||s.contains("ipp"))return "Impressora";
        if(s.contains("mediarenderer")||s.contains("dial-multiscreen")||s.contains("chromecast"))return "Dispositivo de mídia / possível TV";
        if(s.contains("mediaserver"))return "Servidor de mídia";
        return "Dispositivo UPnP";
    }
    static int kindPriority(String kind){if(kind.startsWith("Smart TV"))return 75;if(kind.startsWith("Roteador")||kind.equals("Impressora"))return 70;if(kind.contains("mídia"))return 45;return 20;}
    static String tag(String xml,String name){
        Matcher m=Pattern.compile("(?is)<(?:[\\w-]+:)?"+name+"(?:\\s[^>]*)?>(.*?)</(?:[\\w-]+:)?"+name+"\\s*>").matcher(xml);
        if(!m.find())return "";String v=m.group(1).replaceAll("<[^>]*>","").replace("&amp;","&").replace("&lt;","<").replace("&gt;",">").replace("&quot;","\"").replace("&apos;","'").trim();
        return v.length()>180?v.substring(0,180):v;
    }
    // A device's advertised description is accepted only on the very same private
    // IPv4 sender. HTTP GET is bounded, does not follow redirects or execute requests.
    static String description(String sender,String location){
        try{
            URI uri=new URI(location);
            if(!"http".equalsIgnoreCase(uri.getScheme())||uri.getUserInfo()!=null||uri.getHost()==null||!sender.equals(uri.getHost())||uri.getFragment()!=null)return "";
            LocalNetwork.validate(sender);
            int port=uri.getPort()==-1?80:uri.getPort();if(port<1||port>65535)return "";
            String path=uri.getRawPath();if(path==null||path.isEmpty())path="/";if(uri.getRawQuery()!=null)path+="?"+uri.getRawQuery();
            if(!path.startsWith("/")||path.length()>2048||path.indexOf('\r')>=0||path.indexOf('\n')>=0)return "";
            try(Socket s=new Socket()){
                s.connect(new InetSocketAddress(sender,port),350);s.setSoTimeout(550);
                String request="GET "+path+" HTTP/1.0\r\nHost: "+sender+":"+port+"\r\nAccept-Encoding: identity\r\nConnection: close\r\n\r\n";
                s.getOutputStream().write(request.getBytes(StandardCharsets.US_ASCII));
                ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[2048];long deadline=System.nanoTime()+TimeUnit.MILLISECONDS.toNanos(1000);
                while(out.size()<49152&&System.nanoTime()<deadline){int n=s.getInputStream().read(b,0,Math.min(b.length,49152-out.size()));if(n<0)break;out.write(b,0,n);}
                String response=new String(out.toByteArray(),StandardCharsets.UTF_8);int headerEnd=response.indexOf("\r\n\r\n");
                if(headerEnd<0||!response.matches("(?s)^HTTP/1\\.[01] 200(?: |\\r).*"))return "";
                return response.substring(headerEnd+4);
            }
        }catch(Exception e){return "";}
    }
}
