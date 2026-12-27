package br.com.neoremote;
import java.net.URI;
import java.io.IOException;
import java.util.*;
import java.util.regex.*;
/** UPnP RenderingControl only: volume and mute, not full TV navigation. */
final class DlnaRemote implements ExtraRemote {
    static final class Endpoint {
        final String ip,service,path; final int port;
        Endpoint(String i,int p,String u,String s){ip=i;port=p;path=u;service=s;}
    }
    static Endpoint find(String ip,String location,String xml){
        try{
            LocalNetwork.validate(ip);URI base=new URI(location);
            if(!"http".equalsIgnoreCase(base.getScheme())||!ip.equals(base.getHost())||base.getUserInfo()!=null)return null;
            Matcher m=Pattern.compile("(?is)<(?:[\\w-]+:)?service(?:\\s[^>]*)?>(.*?)</(?:[\\w-]+:)?service\\s*>").matcher(xml);
            while(m.find()){
                String block=m.group(1);String service=DeviceDiscovery.tag(block,"serviceType");
                if(!service.matches("urn:schemas-upnp-org:service:RenderingControl:[1-9][0-9]?"))continue;
                URI endpoint=base.resolve(DeviceDiscovery.tag(block,"controlURL"));
                if(!"http".equalsIgnoreCase(endpoint.getScheme())||!ip.equals(endpoint.getHost())||endpoint.getUserInfo()!=null||endpoint.getFragment()!=null)continue;
                int port=endpoint.getPort()==-1?80:endpoint.getPort();
                String path=endpoint.getRawPath();if(path==null||path.isEmpty())continue;
                if(endpoint.getRawQuery()!=null)path+="?"+endpoint.getRawQuery();
                if(path.length()>2048||path.contains(" ")||port<1||port>65535)continue;
                return new Endpoint(ip,port,path,service);
            }
        }catch(Exception ignored){}return null;
    }
    final Endpoint endpoint;
    DlnaRemote(Endpoint e)throws Exception{if(e==null)throw new IOException("A TV não anunciou RenderingControl. Escaneie a rede primeiro.");endpoint=e;volume();}
    private String call(String action,String extra)throws Exception{
        String body="<?xml version=\"1.0\" encoding=\"utf-8\"?><s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\" s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\"><s:Body><u:"+action+" xmlns:u=\""+endpoint.service+"\"><InstanceID>0</InstanceID><Channel>Master</Channel>"+extra+"</u:"+action+"></s:Body></s:Envelope>";
        Map<String,String> h=new HashMap<>();h.put("Content-Type","text/xml; charset=utf-8");h.put("SOAPAction","\""+endpoint.service+"#"+action+"\"");LanHttp.Reply r=LanHttp.post(endpoint.ip,endpoint.port,endpoint.path,h,body);
        if(r.code!=200||r.body.contains("Fault"))throw new IOException("DLNA não aceitou "+action+" (HTTP "+r.code+").");
        return r.body;
    }
    private int volume()throws Exception{
        String value=DeviceDiscovery.tag(call("GetVolume",""),"CurrentVolume");if(!value.matches("[0-9]{1,3}"))throw new IOException("Volume não informado pelo aparelho.");int v=Integer.parseInt(value);if(v>100)throw new IOException("Faixa de volume não suportada.");return v;
    }
    public boolean supports(int key){return key==24||key==25||key==164;}
    public String label(){return "DLNA · apenas áudio";}
    public void press(int key)throws Exception{
        if(key==24||key==25){int value=Math.max(0,Math.min(100,volume()+(key==24?2:-2)));call("SetVolume","<DesiredVolume>"+value+"</DesiredVolume>");}
        else if(key==164){String m=DeviceDiscovery.tag(call("GetMute",""),"CurrentMute");if(!Arrays.asList("0","1","true","false").contains(m))throw new IOException("Estado mudo não informado.");call("SetMute","<DesiredMute>"+((m.equals("1")||m.equals("true"))?"0":"1")+"</DesiredMute>");}
        else throw new IOException("DLNA só controla volume/mudo.");
    }
}
