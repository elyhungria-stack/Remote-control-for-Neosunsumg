package br.com.neoremote;
import java.io.*;
import java.net.*;
import java.security.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
public class AdbSessionTest {
  static void check(boolean value){if(!value)throw new AssertionError();}
  static int cmd(String code){return AdbRemote.cmd(code);}
  static void send(OutputStream out,String type,int a,int b,byte[] d)throws Exception{out.write(AdbRemote.frame(cmd(type),a,b,d));out.flush();}
  static byte[] str(String x){return(x+"\0").getBytes(StandardCharsets.UTF_8);}
  static void testSession(boolean auth,KeyPair pair)throws Exception{
    // In-process simulated socket; no network access is needed.
    PipedInputStream serverIn=new PipedInputStream(8192),clientIn=new PipedInputStream(8192);
    PipedOutputStream clientOut=new PipedOutputStream(serverIn),serverOut=new PipedOutputStream(clientIn);
    Socket mock=new Socket(){
      @Override public InputStream getInputStream(){return clientIn;}
      @Override public OutputStream getOutputStream(){return clientOut;}
      @Override public void setSoTimeout(int ignored){}
      @Override public synchronized void close() throws IOException {clientIn.close();clientOut.close();}
    };
    ExecutorService worker=Executors.newSingleThreadExecutor();
    Future<?> response=worker.submit(()->{try{
        AdbRemote.Packet p=AdbRemote.parse(serverIn);check(p.code==cmd("CNXN"));
        if(auth){
          byte[] token=new byte[20];Arrays.fill(token,(byte)5);
          send(serverOut,"AUTH",1,0,token);
          p=AdbRemote.parse(serverIn);check(p.code==cmd("AUTH")&&p.a==2&&p.data.length==256);
          send(serverOut,"AUTH",1,0,token);
          p=AdbRemote.parse(serverIn);check(p.code==cmd("AUTH")&&p.a==3&&new String(p.data,StandardCharsets.UTF_8).contains("NeoRemote@Android"));
        }
        send(serverOut,"CNXN",0x01000000,4096,str("device::ro.product.name=test;ro.product.model=Wisdom TV test;"));
        p=AdbRemote.parse(serverIn);check(p.code==cmd("OPEN")&&new String(p.data,StandardCharsets.UTF_8).equals("shell:input keyevent 24\0"));
        int id=p.a;
        send(serverOut,"OKAY",7,id,new byte[0]);send(serverOut,"CLSE",7,id,new byte[0]);
        p=AdbRemote.parse(serverIn);check(p.code==cmd("CLSE"));
      }catch(Exception e){throw new RuntimeException(e);}return null;});
    List<String> statuses=new ArrayList<>();try(AdbRemote r=new AdbRemote(mock,pair,statuses::add)){
      check(r.deviceLabel().contains("Wisdom TV test"));
      check(r.supports(24)&&!r.supports(1000));
      r.press(24);
      response.get(3,TimeUnit.SECONDS);
      if(auth)check(statuses.stream().anyMatch(s->s.contains("autorize NeoRemote")));
    }finally{worker.shutdownNow();serverOut.close();serverIn.close();}
  }
  public static void main(String[] args)throws Exception{
    KeyPairGenerator g=KeyPairGenerator.getInstance("RSA");g.initialize(2048);KeyPair pair=g.generateKeyPair();
    testSession(false,pair);testSession(true,pair);
    check(AdbRemote.labelFromBanner("device::ro.product.model=Neo TV;").equals("Neo TV"));
    System.out.println("Simulated ADB handshake, authorization exchange and volume-key command passed.");
  }
}
