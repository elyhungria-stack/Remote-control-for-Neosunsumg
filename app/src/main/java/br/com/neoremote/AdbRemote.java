package br.com.neoremote;
import java.io.*;
import java.net.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.interfaces.RSAPublicKey;
import java.math.BigInteger;
import java.util.*;
import javax.crypto.Cipher;
/** Opt-in ADB transport: only explicit TV key events, no general-purpose shell. */
final class AdbRemote implements ExtraRemote {
    private final Socket socket;
    private final InputStream in;
    private final OutputStream out;
    private int stream=1;
    private static final int CNXN=cmd("CNXN"),AUTH=cmd("AUTH"),OPEN=cmd("OPEN"),OKAY=cmd("OKAY"),WRTE=cmd("WRTE"),CLSE=cmd("CLSE");
    static int cmd(String s){return ByteBuffer.wrap(s.getBytes(StandardCharsets.US_ASCII)).order(ByteOrder.LITTLE_ENDIAN).getInt();}
    static final class Packet {
        int code,a,b; byte[] data;
        Packet(int c,int a,int b,byte[] d){code=c;this.a=a;this.b=b;data=d;}
    }
    static byte[] frame(int c,int a,int b,byte[] data){
        int sum=0;for(byte v:data)sum+=(v&255);
        return ByteBuffer.allocate(24+data.length).order(ByteOrder.LITTLE_ENDIAN).putInt(c).putInt(a).putInt(b).putInt(data.length).putInt(sum).putInt(c^(-1)).put(data).array();
    }
    static Packet parse(InputStream in)throws IOException{
        ByteBuffer b=ByteBuffer.wrap(LanHttp.read(in,24)).order(ByteOrder.LITTLE_ENDIAN);
        int c=b.getInt(),a=b.getInt(),d=b.getInt(),n=b.getInt(),sum=b.getInt(),magic=b.getInt();
        if(magic!=(c^(-1))||n<0||n>262144)throw new IOException("Pacote ADB inválido.");
        byte[] data=LanHttp.read(in,n);int actual=0;for(byte v:data)actual+=v&255;
        if(sum!=actual)throw new IOException("Checksum ADB inválido.");
        return new Packet(c,a,d,data);
    }
    private void send(int c,int a,int b,byte[] bytes)throws IOException{out.write(frame(c,a,b,bytes));out.flush();}
    private static byte[] nul(String s){return (s+"\0").getBytes(StandardCharsets.UTF_8);}
    private static void le(ByteBuffer b,BigInteger n,int length){for(int i=0;i<length;i++)b.put(n.shiftRight(i*8).byteValue());}
    static byte[] publicKey(RSAPublicKey pub){
        BigInteger n=pub.getModulus(),word=BigInteger.ONE.shiftLeft(32);
        ByteBuffer b=ByteBuffer.allocate(524).order(ByteOrder.LITTLE_ENDIAN);
        b.putInt(64);b.putInt(n.mod(word).modInverse(word).negate().intValue());
        le(b,n,256);le(b,BigInteger.ONE.shiftLeft(4096).mod(n),256);b.putInt(pub.getPublicExponent().intValue());
        return nul(Base64.getEncoder().encodeToString(b.array())+" NeoRemote@Android");
    }
    static byte[] sign(PrivateKey privateKey,byte[] token)throws Exception{
        if(token.length!=20)throw new IOException("Token ADB inválido.");
        byte[] header={0x30,0x21,0x30,0x09,0x06,0x05,0x2b,0x0e,0x03,0x02,0x1a,0x05,0x00,0x04,0x14};
        Cipher cipher=Cipher.getInstance("RSA/ECB/PKCS1Padding");cipher.init(Cipher.ENCRYPT_MODE,privateKey);
        byte[] block=new byte[35];System.arraycopy(header,0,block,0,15);System.arraycopy(token,0,block,15,20);return cipher.doFinal(block);
    }
    AdbRemote(String ip,KeyPair pair)throws Exception{
        LocalNetwork.validate(ip);socket=new Socket();
        try{
            socket.connect(new InetSocketAddress(ip,5555),2500);socket.setSoTimeout(40000);
            in=new BufferedInputStream(socket.getInputStream());out=socket.getOutputStream();
            send(CNXN,0x01000000,4096,nul("host::"));
            boolean signed=false,shared=false;
            for(int i=0;i<5;i++){
                Packet p=parse(in);
                if(p.code==CNXN){socket.setSoTimeout(5000);return;}
                if(p.code!=AUTH||p.a!=1||p.data.length!=20)throw new IOException("O aparelho não confirmou o protocolo ADB.");
                if(!signed){send(AUTH,2,0,sign(pair.getPrivate(),p.data));signed=true;}
                else if(!shared){send(AUTH,3,0,publicKey((RSAPublicKey)pair.getPublic()));shared=true;}
                else throw new IOException("Autorização ADB recusada. Confira a TV.");
            }
            throw new IOException("ADB não autorizado.");
        }catch(Exception e){close();throw e;}
    }
    public boolean supports(int k){return k==3||k==4||(k>=7&&k<=26)||k==82||k==85||k==89||k==90||k==164||k==165||k==166||k==167||k==178;}
    public String label(){return "Android ADB (autorizado)";}
    public synchronized void press(int k)throws Exception{
        if(!supports(k))throw new IOException("Tecla não disponível para ADB.");
        int current=stream++;send(OPEN,current,0,nul("shell:input keyevent "+k));
        int remote=0;boolean ok=false;
        ByteArrayOutputStream result=new ByteArrayOutputStream();
        for(int i=0;i<64;i++){
            Packet p=parse(in);if(p.b!=current)throw new IOException("Canal ADB inesperado.");
            if(p.code==OKAY){remote=p.a;ok=true;}
            else if(p.code==WRTE&&ok&&p.a==remote){if(result.size()+p.data.length>4096)throw new IOException("Resposta ADB longa.");result.write(p.data);send(OKAY,current,remote,new byte[0]);}
            else if(p.code==CLSE){if(p.a!=0)send(CLSE,current,p.a,new byte[0]);if(!ok)throw new IOException("TV recusou o comando de tecla.");String r=new String(result.toByteArray(),StandardCharsets.UTF_8);if(r.toLowerCase(Locale.ROOT).contains("error")||r.toLowerCase(Locale.ROOT).contains("exception")||r.toLowerCase(Locale.ROOT).contains("not found"))throw new IOException("A TV não aceitou esta tecla.");return;}
            else throw new IOException("Resposta ADB inesperada.");
        }
        throw new IOException("Comando sem confirmação.");
    }
    public void close(){try{socket.close();}catch(Exception ignored){}}
}
