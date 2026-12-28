package br.com.neoremote;

import java.io.IOException;
import java.util.regex.*;

/** Local HTTP protocol documented on a CloudWalker-based CVTE television.
 * A read-only tvInfo response must pass identity checks before key commands. */
final class CloudWalkerRemote implements ExtraRemote {
    static final int PORT=5511;
    private final String ip;
    private final int port;
    final String device;
    interface Getter{LanHttp.Reply get(String ip,int port,String path)throws IOException;}
    private final Getter getter;
    CloudWalkerRemote(String ip)throws IOException{this(ip,PORT);}
    CloudWalkerRemote(String ip,int port)throws IOException{
        this(ip,port,LanHttp::get);
    }
    CloudWalkerRemote(String ip,int port,Getter getter)throws IOException{
        this.ip=LocalNetwork.validate(ip);this.port=port;this.getter=getter;
        device=identify(this.ip,port,getter);
        if(device==null)throw new IOException("CloudWalker: /tvInfo não identificou uma TV compatível.");
    }
    static String identify(String ip,int port)throws IOException{
        return identify(ip,port,LanHttp::get);
    }
    private static String identify(String ip,int port,Getter getter)throws IOException{
        LanHttp.Reply reply=getter.get(ip,port,"/tvInfo");
        if(reply.code!=200)return null;
        return identityFrom(reply.body);
    }
    static String identityFrom(String body){
        if(body==null||!body.trim().startsWith("{")||!body.trim().endsWith("}"))return null;
        String model=field(body,"model(?:name|number)?|tvmodel|model_name");
        String board=field(body,"board(?:name|type|model)?|board_name");
        String panel=field(body,"panel(?:name|type|model)?|panel_name");
        String mac=field(body,"(?:wifi|eth|ethernet|lan)?_?mac(?:address|addr)?");
        int clues=(model.isEmpty()?0:1)+(board.isEmpty()?0:1)+(panel.isEmpty()?0:1)+(mac.isEmpty()?0:1);
        if(clues<2)return null;
        return (model.isEmpty()?(board.isEmpty()?"CloudWalker TV":board):model).replaceAll("[\\p{Cntrl}]"," ").trim();
    }
    private static String field(String body,String names){
        Matcher m=Pattern.compile("\"(?:"+names+")\"\\s*:\\s*\"([^\"]{1,100})\"",Pattern.CASE_INSENSITIVE).matcher(body);
        return m.find()?m.group(1).trim():"";
    }
    public boolean supports(int key){return CvteRemote.validKey(key);}
    public void press(int key)throws IOException{
        if(!supports(key))throw new IOException("Tecla não suportada.");
        LanHttp.Reply reply=getter.get(ip,port,"/input/?keycode="+key);
        if(reply.code<200||reply.code>=300)throw new IOException("TV respondeu HTTP "+reply.code);
    }
    public String label(){return "CloudWalker (HTTP)";}
}
