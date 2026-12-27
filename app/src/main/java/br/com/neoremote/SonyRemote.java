package br.com.neoremote;
import java.io.*;
import java.util.*;
import org.json.*;
/** Sony BRAVIA IRCC: use only codes the TV supplies, and the user's own PSK. */
final class SonyRemote implements ExtraRemote {
    private final String host,psk;
    private final Map<String,String> keys=new HashMap<>();
    SonyRemote(String ip,String password)throws Exception{
        host=LocalNetwork.validate(ip);psk=password;
        LanHttp.Reply r=LanHttp.post(host,80,"/sony/system",headers("application/json"),"{\"method\":\"getRemoteControllerInfo\",\"params\":[],\"id\":1,\"version\":\"1.0\"}");
        if(r.code!=200)throw new IOException("A Sony recusou a consulta (HTTP "+r.code+"). Confira Controle IP e a chave PSK.");
        JSONObject j=new JSONObject(r.body);JSONArray result=j.optJSONArray("result");if(result==null)throw new IOException("Resposta BRAVIA inválida.");
        for(int i=0;i<result.length();i++){
            JSONArray a=result.optJSONArray(i);if(a==null)continue;
            for(int z=0;z<a.length();z++){JSONObject obj=a.optJSONObject(z);if(obj==null)continue;String name=obj.optString("name"),value=obj.optString("value");if(name.length()<80&&value.matches("[A-Za-z0-9+/=]{8,128}"))keys.put(name,value);}
        }
        if(keys.isEmpty())throw new IOException("A TV não anunciou teclas IRCC.");
    }
    private Map<String,String> headers(String type){Map<String,String> h=new HashMap<>();h.put("Content-Type",type);if(!psk.isEmpty())h.put("X-Auth-PSK",psk);return h;}
    static String name(int code){switch(code){case 3:return "Home";case 4:return "Back";case 19:return "Up";case 20:return "Down";case 21:return "Left";case 22:return "Right";case 23:return "Confirm";case 24:return "VolumeUp";case 25:return "VolumeDown";case 26:return "Power";case 82:return "Options";case 85:return "Play";case 89:return "Rewind";case 90:return "Forward";case 164:return "Mute";case 165:return "Display";case 166:return "ChannelUp";case 167:return "ChannelDown";case 178:return "Input";default:return code>=7&&code<=16?"Num"+(code-7):"";}}
    public boolean supports(int code){return keys.containsKey(name(code));}
    public String label(){return "Sony BRAVIA IRCC";}
    public void press(int code)throws Exception{
        String value=keys.get(name(code));if(value==null)throw new IOException("Tecla não anunciada pela televisão.");
        Map<String,String> h=headers("text/xml; charset=UTF-8");h.put("SOAPAction","\"urn:schemas-sony-com:service:IRCC:1#X_SendIRCC\"");
        LanHttp.Reply r=LanHttp.post(host,80,"/sony/ircc",h,"<?xml version=\"1.0\"?><s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\" s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\"><s:Body><u:X_SendIRCC xmlns:u=\"urn:schemas-sony-com:service:IRCC:1\"><IRCCCode>"+value+"</IRCCCode></u:X_SendIRCC></s:Body></s:Envelope>");
        if(r.code!=200||r.body.contains("Fault"))throw new IOException("Comando BRAVIA recusado (HTTP "+r.code+").");
    }
}
