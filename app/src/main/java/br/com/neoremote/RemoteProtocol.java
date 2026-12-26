package br.com.neoremote;

import java.io.*;
import java.security.cert.X509Certificate;
import java.security.interfaces.RSAPublicKey;
import javax.net.ssl.SSLSocket;

/** TLS streams are created by the caller; session messages use length-delimited protobuf. */
final class RemoteProtocol {
    interface Events { void ready(String model); void closed(String error); }
    private final SSLSocket sock; private final InputStream input; private final OutputStream output;
    private volatile boolean ready, closed; private int features;
    RemoteProtocol(SSLSocket s)throws IOException{sock=s;input=s.getInputStream();output=s.getOutputStream();}
    synchronized void send(byte[] b)throws IOException{if(closed)throw new IOException("Desconectado");Wire.frame(output,b);}
    Wire.Message read()throws IOException{return Wire.parse(Wire.readFrame(input));}
    void expect(int field)throws IOException{Wire.Message msg=read();if(msg.n(2)!=200||!msg.has(field))throw new IOException("Pareamento recusado pela TV (status "+msg.n(2)+").");}
    void startPair()throws IOException{
        send(Wire.pairing(10,Wire.join(Wire.str(1,"atvremote"),Wire.str(2,"Neo Remote"))));expect(11);
        send(Wire.options());expect(20);send(Wire.configuration());expect(31);
    }
    void finishPair(X509Certificate client,X509Certificate server,String code)throws Exception{
        if(!(client.getPublicKey() instanceof RSAPublicKey)||!(server.getPublicKey() instanceof RSAPublicKey))throw new IOException("Certificado RSA necessário.");
        byte[] secret=PairingMath.secret((RSAPublicKey)client.getPublicKey(),(RSAPublicKey)server.getPublicKey(),code);
        send(Wire.pairing(40,Wire.bytes(1,secret)));expect(41);
    }
    void listen(Events callback){String name="Android TV";try{while(!closed){Wire.Message msg=read();if(msg.has(1)){
        Wire.Message cfg=msg.m(1);features=((int)cfg.n(1)) & (1|2|32|64);if((features&2)==0)throw new IOException("O serviço não oferece comandos de teclado.");
        Wire.Message device=cfg.m(2);String n=(device.s(2)+" "+device.s(1)).trim();if(!n.isEmpty())name=n;
        byte[] info=Wire.join(Wire.num(3,1),Wire.str(4,"1"),Wire.str(5,"br.com.neoremote"),Wire.str(6,"0.1"));send(Wire.bytes(1,Wire.join(Wire.num(1,features),Wire.bytes(2,info))));
    }else if(msg.has(2)){send(Wire.bytes(2,Wire.num(1,features)));}else if(msg.has(8)){send(Wire.bytes(9,Wire.num(1,msg.m(8).n(1))));}else if(msg.has(40)){if(!ready){ready=true;callback.ready(name);}}else if(msg.has(3)){throw new IOException("O serviço da TV retornou um erro.");}}}catch(Exception e){if(!closed)callback.closed(e.getMessage()==null?e.getClass().getSimpleName():e.getMessage());}finally{close();}}
    void press(int code)throws IOException{if(!ready)throw new IOException("A TV ainda não confirmou a conexão.");send(Wire.key(code));}
    boolean isReady(){return ready&&!closed;}
    void close(){closed=true;ready=false;try{sock.close();}catch(IOException ignored){}}
}
