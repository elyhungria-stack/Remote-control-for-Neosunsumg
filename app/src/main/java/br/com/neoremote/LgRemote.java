package br.com.neoremote;
import java.io.*;
import java.net.URI;
import org.json.*;
/** webOS SSAP registration uses an ordinary access prompt and the TV's own pointer socket. */
final class LgRemote implements ExtraRemote {
    final String token;private final LanWebSocket main,pointer;
    LgRemote(String host,boolean tls,String pin,String previous)throws Exception{
        int port=tls?3001:3000;main=new LanWebSocket(host,port,"/",tls,pin);LanWebSocket p=null;
        try{
            JSONObject manifest=new JSONObject().put("manifestVersion",1).put("appVersion","1.3").put("permissions",new JSONArray().put("CONTROL_MOUSE_AND_KEYBOARD").put("CONTROL_AUDIO").put("CONTROL_INPUT_TV").put("CONTROL_POWER"));
            JSONObject payload=new JSONObject().put("pairingType","PROMPT").put("forcePairing",false).put("manifest",manifest);
            if(previous!=null&&!previous.isEmpty())payload.put("client-key",previous);
            main.sendText(new JSONObject().put("id","register-1").put("type","register").put("payload",payload).toString());
            long end=System.nanoTime()+40000000000L;String found=null;
            while(System.nanoTime()<end){JSONObject j=new JSONObject(main.readText());String type=j.optString("type");
                if(type.equals("registered")){JSONObject data=j.optJSONObject("payload");found=data==null?"":data.optString("client-key");break;}
                if(type.equals("error"))throw new IOException("LG recusou o acesso de controle.");
            }
            if(found==null)throw new IOException("Autorize NeoRemote na tela da LG.");
            token=found.isEmpty()?(previous==null?"":previous):found;
            main.sendText(new JSONObject().put("type","request").put("id","pointer-1").put("uri","ssap://com.webos.service.networkinput/getPointerInputSocket").toString());
            main.timeout(6000);URI uri=null;
            for(int i=0;i<10;i++){JSONObject j=new JSONObject(main.readText());if(!"pointer-1".equals(j.optString("id")))continue;JSONObject data=j.optJSONObject("payload");if(data==null||!"response".equals(j.optString("type")))throw new IOException("LG não liberou o teclado remoto.");uri=new URI(data.optString("socketPath"));break;}
            if(uri==null||!host.equals(uri.getHost())||uri.getPort()!=port||!(tls?"wss":"ws").equals(uri.getScheme())||uri.getUserInfo()!=null||uri.getFragment()!=null)throw new IOException("Endereço de teclado remoto não confirmado.");
            String path=uri.getRawPath();if(uri.getRawQuery()!=null)path+="?"+uri.getRawQuery();
            p=new LanWebSocket(host,port,path,tls,pin);pointer=p;main.startDrain();pointer.startDrain();
        }catch(Exception e){if(p!=null)p.close();main.close();throw e;}
    }
    static String key(int c){switch(c){case 3:return "HOME";case 4:return "BACK";case 19:return "UP";case 20:return "DOWN";case 21:return "LEFT";case 22:return "RIGHT";case 23:return "ENTER";case 24:return "VOLUMEUP";case 25:return "VOLUMEDOWN";case 26:return "POWER";case 82:return "MENU";case 85:return "PLAY";case 89:return "REWIND";case 90:return "FASTFORWARD";case 164:return "MUTE";case 165:return "INFO";case 166:return "CHANNELUP";case 167:return "CHANNELDOWN";case 178:return "INPUT";default:return c>=7&&c<=16?String.valueOf(c-7):null;}}
    public boolean supports(int c){return key(c)!=null;}
    public String label(){return "LG webOS";}
    public void press(int c)throws Exception{String k=key(c);if(k==null)throw new IOException("Tecla indisponível.");pointer.sendText("type:button\nname:"+k+"\n\n");}
    public void close(){pointer.close();main.close();}
}
