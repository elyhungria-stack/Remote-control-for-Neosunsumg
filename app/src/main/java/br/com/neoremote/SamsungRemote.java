package br.com.neoremote;
import java.io.*;
import java.net.URLEncoder;
import java.util.Base64;
import org.json.*;
final class SamsungRemote implements ExtraRemote {
    private final LanWebSocket ws; final String token;
    SamsungRemote(String host,boolean tls,String pin,String previous)throws Exception{
        String name=URLEncoder.encode(Base64.getEncoder().encodeToString("NeoRemote".getBytes(java.nio.charset.StandardCharsets.UTF_8)),"UTF-8");
        String path="/api/v2/channels/samsung.remote.control?name="+name;
        if(previous!=null&&!previous.isEmpty())path+="&token="+URLEncoder.encode(previous,"UTF-8");
        ws=new LanWebSocket(host,tls?8002:8001,path,tls,pin);
        try{
            long end=System.nanoTime()+40000000000L;String found="";
            while(System.nanoTime()<end){
                JSONObject j=new JSONObject(ws.readText());String event=j.optString("event");
                if(event.equals("ms.channel.connect")){
                    JSONObject data=j.optJSONObject("data");if(data!=null)found=data.optString("token");
                    token=found.isEmpty()?(previous==null?"":previous):found;ws.startDrain();return;
                }
                if(event.equals("ms.channel.unauthorized")||event.equals("ms.channel.timeOut"))throw new IOException("Autorize NeoRemote na tela da Samsung.");
            }
            throw new IOException("Sem confirmação de pareamento Samsung.");
        }catch(Exception e){close();throw e;}
    }
    static String key(int c){switch(c){case 3:return "KEY_HOME";case 4:return "KEY_RETURN";case 19:return "KEY_UP";case 20:return "KEY_DOWN";case 21:return "KEY_LEFT";case 22:return "KEY_RIGHT";case 23:return "KEY_ENTER";case 24:return "KEY_VOLUP";case 25:return "KEY_VOLDOWN";case 26:return "KEY_POWER";case 82:return "KEY_MENU";case 85:return "KEY_PLAY";case 89:return "KEY_REWIND";case 90:return "KEY_FF";case 164:return "KEY_MUTE";case 165:return "KEY_INFO";case 166:return "KEY_CHUP";case 167:return "KEY_CHDOWN";case 178:return "KEY_SOURCE";default:return c>=7&&c<=16?"KEY_"+(c-7):null;}}
    public boolean supports(int c){return key(c)!=null;}
    public String label(){return "Samsung Tizen";}
    public void press(int c)throws Exception{String k=key(c);if(k==null)throw new IOException("Tecla indisponível.");
        ws.sendText(new JSONObject().put("method","ms.remote.control").put("params",new JSONObject().put("Cmd","Click").put("DataOfCmd",k).put("Option","false").put("TypeOfRemote","SendRemoteKey")).toString());
    }
    public void close(){ws.close();}
}
