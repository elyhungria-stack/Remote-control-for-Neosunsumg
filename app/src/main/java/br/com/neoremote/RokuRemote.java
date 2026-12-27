package br.com.neoremote;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;

/** Roku ECP, used only after the user selects a device with a verified ECP response. */
final class RokuRemote {
    static String readName(String ip)throws IOException{
        LocalNetwork.validate(ip);
        SmartTvFingerprint.Result r=new SmartTvFingerprint.Result(ip);
        String xml=DeviceDiscovery.description(ip,"http://"+ip+":8060/query/device-info");
        SmartTvFingerprint.readRoku(r,xml);
        if(!r.rokuConfirmed)throw new IOException("O dispositivo não confirmou Roku ECP.");
        return r.name.isEmpty()?"Roku":r.name;
    }
    static String key(int code){
        switch(code){
            case 3:return "Home";case 4:return "Back";case 19:return "Up";case 20:return "Down";
            case 21:return "Left";case 22:return "Right";case 23:return "Select";
            case 24:return "VolumeUp";case 25:return "VolumeDown";case 164:return "VolumeMute";
            case 26:return "PowerOff";case 85:return "Play";case 89:return "Rev";case 90:return "Fwd";
            case 165:return "Info";case 166:return "ChannelUp";case 167:return "ChannelDown";
            default:return null;
        }
    }
    static void press(String ip,int code)throws IOException{
        LocalNetwork.validate(ip);String k=key(code);if(k==null)throw new IOException("Essa tecla não é oferecida pelo Roku ECP.");
        try(Socket s=new Socket()){
            s.connect(new InetSocketAddress(ip,8060),1100);s.setSoTimeout(1800);
            String request="POST /keypress/"+k+" HTTP/1.1\r\nHost: "+ip+":8060\r\nContent-Length: 0\r\nConnection: close\r\n\r\n";
            s.getOutputStream().write(request.getBytes(StandardCharsets.US_ASCII));
            ByteArrayOutputStream line=new ByteArrayOutputStream();
            while(line.size()<512){int b=s.getInputStream().read();if(b<0||b=='\n')break;line.write(b);}
            String status=new String(line.toByteArray(),StandardCharsets.US_ASCII).trim();
            if(status.matches("HTTP/1\\.[01] 2[0-9][0-9].*"))return;
            if(status.contains(" 403 ")||status.contains(" 401 "))throw new IOException("O Roku bloqueou o comando. Verifique Controle por aplicativos móveis nas configurações da TV.");
            throw new IOException("O Roku não confirmou o comando: "+status.trim());
        }
    }
}
