package br.com.neoremote;

import java.io.IOException;

/** Experimental local WebSocket key events. Based on the public Bytello protocol
 * description in amolood/Universal-Remote (MIT); independent Java implementation.
 * There is no PIN flow implemented here. A protected endpoint must refuse access. */
final class CvteRemote implements ExtraRemote {
    static final int PORT=8125;
    private final LanWebSocket connection;
    CvteRemote(String ip)throws Exception{this(ip,PORT);}
    CvteRemote(String ip,int port)throws Exception{
        this(new LanWebSocket(ip,port,"/",false,"",3500));
    }
    CvteRemote(LanWebSocket socket){
        connection=socket;connection.startDrain();
    }
    static boolean probe(String ip){
        try(LanWebSocket ws=new LanWebSocket(ip,PORT,"/",false,"",2000)){return true;}
        catch(Exception e){return false;}
    }
    static boolean validKey(int key){
        if(key>=7&&key<=26)return true;
        switch(key){case 3:case 4:case 82:case 85:case 89:case 90:case 164:case 165:case 166:case 167:case 178:return true;default:return false;}
    }
    static byte[] encodeKey(int key){
        if(!validKey(key))throw new IllegalArgumentException("Tecla não suportada.");
        return Wire.join(Wire.num(1,1),Wire.str(2,Integer.toString(key)));
    }
    public boolean supports(int key){return validKey(key);}
    public void press(int key)throws IOException{connection.sendBinary(encodeKey(key));}
    public String label(){return "CVTE/Bytello (teste)";}
    public void close(){connection.close();}
}
