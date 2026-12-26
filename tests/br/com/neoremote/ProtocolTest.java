package br.com.neoremote;

import java.io.*;
import java.security.*;
import java.security.interfaces.RSAPublicKey;
import java.util.Arrays;
import javax.net.ssl.*;

public final class ProtocolTest {
    private static int passed;
    private static void check(boolean ok,String label){if(!ok)throw new AssertionError(label);passed++;System.out.println("OK: "+label);}
    public static void main(String[] args)throws Exception{
        check(Arrays.equals(Wire.key(24),new byte[]{0x52,4,8,24,16,3}),"Volume+ no formato Remote v2");
        Wire.Message n=Wire.parse(Wire.key(23)).m(10);check(n.n(1)==23&&n.n(2)==3,"OK e toque curto");
        byte[] pair=Wire.options();Wire.Message m=Wire.parse(pair);check(m.n(1)==2&&m.n(2)==200&&m.m(20).m(1).n(1)==3&&m.m(20).m(1).n(2)==6,"Negociação de código hexadecimal");
        Wire.Message conf=Wire.parse(Wire.configuration());check(conf.m(30).n(2)==1,"Papel de pareamento de entrada");
        byte[] large=new byte[300];Arrays.fill(large,(byte)7);ByteArrayOutputStream out=new ByteArrayOutputStream();Wire.frame(out,large);check(Arrays.equals(large,Wire.readFrame(new ByteArrayInputStream(out.toByteArray()))),"Mensagem com comprimento varint de vários bytes");
        boolean rejected=false;try{Wire.readFrame(new ByteArrayInputStream(Wire.v(Wire.LIMIT+1)));}catch(IOException e){rejected=true;}check(rejected,"Limite de mensagem");
        rejected=false;try{Wire.parse(new byte[]{10,8,1});}catch(IOException e){rejected=true;}check(rejected,"Mensagem truncada rejeitada");
        check(LocalNetwork.validate("192.168.001.5").equals("192.168.1.5"),"IP local normalizado");
        for(String bad:new String[]{"8.8.8.8","1.1.1.1","localhost","192.168.500.2","127.0.0.1","192.168.1.1:6467"}){rejected=false;try{LocalNetwork.validate(bad);}catch(IllegalArgumentException e){rejected=true;}check(rejected,"IP inválido/não local: "+bad);}
        KeyPairGenerator g=KeyPairGenerator.getInstance("RSA");g.initialize(2048);RSAPublicKey client=(RSAPublicKey)g.generateKeyPair().getPublic(), server=(RSAPublicKey)g.generateKeyPair().getPublic();
        MessageDigest h=MessageDigest.getInstance("SHA-256");h.update(PairingMath.unsigned(client.getModulus()));h.update(PairingMath.unsigned(client.getPublicExponent()));h.update(PairingMath.unsigned(server.getModulus()));h.update(PairingMath.unsigned(server.getPublicExponent()));h.update(new byte[]{0x12,0x34});byte[] expected=h.digest();String code=String.format("%02X1234",expected[0]&255);check(Arrays.equals(expected,PairingMath.secret(client,server,code)),"Prova do código vinculada às chaves RSA");
        rejected=false;try{PairingMath.secret(client,server,String.format("%02X1234",(expected[0]+1)&255));}catch(IllegalArgumentException e){rejected=true;}check(rejected,"Código incorreto não autorizado");
        // Build fake TV stream and verify configure/active/ping responses, start gating and shutdown.
        ByteArrayOutputStream incoming=new ByteArrayOutputStream();
        Wire.frame(incoming,Wire.bytes(1,Wire.join(Wire.num(1,99),Wire.bytes(2,Wire.join(Wire.str(1,"Simulada"),Wire.str(2,"TV"))))));
        Wire.frame(incoming,Wire.bytes(2,Wire.num(1,99)));Wire.frame(incoming,Wire.bytes(8,Wire.num(1,27)));Wire.frame(incoming,Wire.bytes(40,Wire.num(1,1)));
        FakeSocket socket=new FakeSocket(incoming.toByteArray());RemoteProtocol protocol=new RemoteProtocol(socket);
        rejected=false;try{protocol.press(24);}catch(IOException e){rejected=true;}check(rejected,"Comando bloqueado antes da conexão");
        boolean[] ready={false};protocol.listen(new RemoteProtocol.Events(){public void ready(String name){ready[0]=name.equals("TV Simulada");try{protocol.press(24);}catch(IOException e){throw new AssertionError(e);}}public void closed(String detail){}});
        check(ready[0],"Sessão iniciada somente depois do RemoteStart");ByteArrayInputStream response=new ByteArrayInputStream(socket.out.toByteArray());check(Wire.parse(Wire.readFrame(response)).m(1).n(1)==99,"Recursos negociados");check(Wire.parse(Wire.readFrame(response)).m(2).n(1)==99,"Resposta de ativação");check(Wire.parse(Wire.readFrame(response)).m(9).n(1)==27,"Resposta a ping");check(Arrays.equals(Wire.readFrame(response),Wire.key(24)),"Tecla transmitida ao transporte simulado");check(!protocol.isReady(),"Sessão encerra ao desconectar");
        System.out.println("Total: "+passed+" verificações aprovadas (simuladas; não em uma TV real).");
    }
    private static class FakeSocket extends SSLSocket {
        final ByteArrayInputStream in;final ByteArrayOutputStream out=new ByteArrayOutputStream();FakeSocket(byte[] b){in=new ByteArrayInputStream(b);}public InputStream getInputStream(){return in;}public OutputStream getOutputStream(){return out;}public synchronized void close(){}public String[] getSupportedCipherSuites(){return new String[0];}public String[] getEnabledCipherSuites(){return new String[0];}public void setEnabledCipherSuites(String[] s){}public String[] getSupportedProtocols(){return new String[0];}public String[] getEnabledProtocols(){return new String[0];}public void setEnabledProtocols(String[] s){}public SSLSession getSession(){return null;}public void addHandshakeCompletedListener(HandshakeCompletedListener l){}public void removeHandshakeCompletedListener(HandshakeCompletedListener l){}public void startHandshake(){}public void setUseClientMode(boolean b){}public boolean getUseClientMode(){return true;}public void setNeedClientAuth(boolean b){}public boolean getNeedClientAuth(){return false;}public void setWantClientAuth(boolean b){}public boolean getWantClientAuth(){return false;}public void setEnableSessionCreation(boolean b){}public boolean getEnableSessionCreation(){return true;}
    }
}
