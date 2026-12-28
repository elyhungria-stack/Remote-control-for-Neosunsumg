package br.com.neoremote;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.cert.*;
import java.util.*;
import javax.net.ssl.*;
/** Small RFC6455 client for local TV sessions. TLS is pinned through an explicit user approval. */
final class LanWebSocket implements AutoCloseable {
    static final class CertificateApproval extends IOException {
        final String fingerprint;
        CertificateApproval(String f){super("A TV apresentou um certificado local. Autorize o certificado para continuar.");fingerprint=f;}
    }
    private final Socket socket;
    private final InputStream in;
    private final OutputStream out;
    private final SecureRandom random=new SecureRandom();
    private volatile boolean closed;
    static String fingerprint(X509Certificate c)throws Exception{
        byte[] sha=MessageDigest.getInstance("SHA-256").digest(c.getEncoded());StringBuilder b=new StringBuilder();for(byte v:sha)b.append(String.format(Locale.ROOT,"%02X",v&255));return b.toString();
    }
    LanWebSocket(String host,int port,String path,boolean tls,String expectedPin)throws Exception{
        this(host,port,path,tls,expectedPin,40000);
    }
    LanWebSocket(String host,int port,String path,boolean tls,String expectedPin,int timeoutMs)throws Exception{
        this(host,port,path,tls,expectedPin,timeoutMs,new Socket());
    }
    LanWebSocket(String host,int port,String path,boolean tls,String expectedPin,int timeoutMs,Socket raw)throws Exception{
        LocalNetwork.validate(host);if(port<1||port>65535||path==null||!path.startsWith("/")||path.length()>4096||path.matches("(?s).*[\\r\\n ].*"))throw new IOException("Endereço de controle inválido.");
        Socket connected=raw;
        try{
            if(!raw.isConnected())raw.connect(new InetSocketAddress(host,port),2500);raw.setSoTimeout(timeoutMs);
            if(tls){
                X509TrustManager tm=new X509TrustManager(){
                    public X509Certificate[] getAcceptedIssuers(){return new X509Certificate[0];}
                    public void checkClientTrusted(X509Certificate[] c,String a)throws CertificateException{throw new CertificateException();}
                    public void checkServerTrusted(X509Certificate[] c,String a)throws CertificateException{if(c==null||c.length==0)throw new CertificateException();}
                };
                SSLContext context=SSLContext.getInstance("TLS");context.init(null,new TrustManager[]{tm},new SecureRandom());
                SSLSocket ssl=(SSLSocket)context.getSocketFactory().createSocket(raw,host,port,true);connected=ssl;ssl.startHandshake();
                String actual=fingerprint((X509Certificate)ssl.getSession().getPeerCertificates()[0]);
                if(expectedPin==null||expectedPin.isEmpty()||!expectedPin.equals(actual))throw new CertificateApproval(actual);
            }
            socket=connected;in=new BufferedInputStream(socket.getInputStream());out=socket.getOutputStream();
            byte[] nonce=new byte[16];random.nextBytes(nonce);String key=Base64.getEncoder().encodeToString(nonce);
            String handshake="GET "+path+" HTTP/1.1\r\nHost: "+host+":"+port+"\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Key: "+key+"\r\nSec-WebSocket-Version: 13\r\n\r\n";
            out.write(handshake.getBytes(StandardCharsets.US_ASCII));out.flush();
            String status=LanHttp.line(in,1024);if(!status.matches("HTTP/1\\.[01] 101.*"))throw new IOException("TV não aceitou o WebSocket: "+status);
            Map<String,String> h=new HashMap<>();int length=0;
            while(true){String l=LanHttp.line(in,2048);length+=l.length();if(length>16384)throw new IOException("Resposta WebSocket longa.");if(l.isEmpty())break;int p=l.indexOf(':');if(p>0)h.put(l.substring(0,p).toLowerCase(Locale.ROOT),l.substring(p+1).trim());}
            String wanted=Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-1").digest((key+"258EAFA5-E914-47DA-95CA-C5AB0DC85B11").getBytes(StandardCharsets.US_ASCII)));
            if(!wanted.equals(h.get("sec-websocket-accept"))||!"websocket".equalsIgnoreCase(h.get("upgrade")))throw new IOException("Resposta WebSocket inválida.");
        }catch(Exception e){try{connected.close();}catch(Exception ignored){}throw e;}
    }
    void timeout(int ms)throws IOException{socket.setSoTimeout(ms);}
    synchronized void sendText(String value)throws IOException{frame(1,value.getBytes(StandardCharsets.UTF_8));}
    synchronized void sendBinary(byte[] bytes)throws IOException{frame(2,bytes);}
    private synchronized void frame(int opcode,byte[] bytes)throws IOException{
        if(closed||socket.isClosed())throw new IOException("Conexão fechada.");
        if(bytes.length>262144)throw new IOException("Mensagem longa.");
        out.write(0x80|opcode);if(bytes.length<126)out.write(0x80|bytes.length);
        else if(bytes.length<=65535){out.write(0x80|126);out.write(bytes.length>>>8);out.write(bytes.length);}
        else{out.write(0x80|127);for(int i=7;i>=0;i--)out.write((int)(((long)bytes.length>>>(8*i))&255));}
        byte[] mask=new byte[4];random.nextBytes(mask);out.write(mask);byte[] b=bytes.clone();for(int i=0;i<b.length;i++)b[i]^=mask[i&3];out.write(b);out.flush();
    }
    String readText()throws IOException{return readMessage(false);}
    private String readMessage(boolean allowBinary)throws IOException{
        ByteArrayOutputStream message=new ByteArrayOutputStream();int initial=0;
        for(int n=0;n<128;n++){
            int a=in.read(),b=in.read();if(a<0||b<0)throw new EOFException("TV desconectada.");
            boolean fin=(a&128)!=0;int op=a&15;
            if((a&112)!=0||(b&128)!=0)throw new IOException("Quadro inválido.");
            long size=b&127;
            if(size==126){byte[] d=LanHttp.read(in,2);size=((d[0]&255)<<8)|(d[1]&255);}
            else if(size==127){size=0;for(byte d:LanHttp.read(in,8)){if(size>262144)throw new IOException("Quadro longo.");size=(size<<8)|(d&255);}}
            if(size>262144||size<0||(op>=8&&(!fin||size>125)))throw new IOException("Quadro longo/inválido.");
            byte[] bytes=LanHttp.read(in,(int)size);
            if(op==8){close();throw new EOFException("TV encerrou a conexão.");}
            if(op==9){frame(10,bytes);continue;}if(op==10)continue;
            if(op==1||op==2){if(initial!=0)throw new IOException("Quadro inesperado.");initial=op;}
            else if(op!=0||initial==0)throw new IOException("Quadro inesperado.");
            if(message.size()+size>262144)throw new IOException("Mensagem longa.");message.write(bytes);
            if(fin){if(initial!=1&&!allowBinary)throw new IOException("Mensagem não textual.");return new String(message.toByteArray(),StandardCharsets.UTF_8);}
        }
        throw new IOException("Resposta incompleta.");
    }
    void startDrain(){Thread t=new Thread(()->{try{timeout(0);while(!closed)readMessage(true);}catch(Exception e){close();}},"neo-tv-ws");t.setDaemon(true);t.start();}
    public void close(){closed=true;try{socket.close();}catch(Exception ignored){}}
}
