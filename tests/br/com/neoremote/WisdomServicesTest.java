package br.com.neoremote;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;

public final class WisdomServicesTest {
    static int total;
    static void check(boolean b,String name){if(!b)throw new AssertionError(name);total++;System.out.println("OK: "+name);}
    static String request(Socket s)throws Exception{
        InputStream in=s.getInputStream(); String first=LanHttp.line(in,2048);
        while(!LanHttp.line(in,2048).isEmpty()){}
        return first;
    }
    static void reply(Socket socket,String value)throws IOException{
        byte[] data=value.getBytes(StandardCharsets.UTF_8);
        OutputStream o=socket.getOutputStream();
        o.write(("HTTP/1.1 200 OK\r\nContent-Length: "+data.length+"\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
        o.write(data);o.flush();
    }
    public static void main(String[] args)throws Exception{
        String tv="{\"modelName\":\"TV simulada\",\"boardType\":\"CVTE-test\"}";
        check(CloudWalkerRemote.identityFrom(tv).equals("TV simulada"),"identidade CloudWalker plausível");
        check(CloudWalkerRemote.identityFrom("{\"modelName\":\"router\"}")==null,"identidade insuficiente rejeitada");
        check(CloudWalkerRemote.identityFrom("<html>router</html>")==null,"página HTTP genérica rejeitada");
        byte[] key=CvteRemote.encodeKey(24);
        check(Arrays.equals(key,new byte[]{8,1,18,2,50,52}),"CVTE VOL+ protobuf binário esperado");
        Wire.Message msg=Wire.parse(CvteRemote.encodeKey(178));
        check(msg.n(1)==1&&msg.s(2).equals("178"),"CVTE Entrada (keycode 178)");
        try{CvteRemote.encodeKey(999);throw new AssertionError();}catch(IllegalArgumentException e){check(true,"tecla fora da lista rejeitada");}
        Set<Integer> ports=WisdomServices.allPorts();
        check(ports.containsAll(Arrays.asList(5511,8125,8121,57395,7382,7400,51010,51060,52020,52030)),"portas das famílias de protocolo");
        WisdomServices.Report report=new WisdomServices.Report();report.open.add(8121);report.open.add(7385);
        check(report.eshareHint()&&report.mhHint()&&!report.cvteSocket,"portas são indícios, não confirmação");
        String ip="192.168.1.50";InetAddress addr=InetAddress.getLoopbackAddress();
        ExecutorService worker=Executors.newSingleThreadExecutor();
        try(ServerSocket server=new ServerSocket(0,5,addr)){
            server.setSoTimeout(5000);
            Future<?> f=worker.submit(()->{try{
                try(Socket s=server.accept()){check(request(s).equals("GET /tvInfo HTTP/1.1"),"identificação HTTP somente leitura");reply(s,tv);}
                try(Socket s=server.accept()){check(request(s).equals("GET /input/?keycode=24 HTTP/1.1"),"CloudWalker tecla VOL+");reply(s,"OK");}
            }catch(Exception e){throw new RuntimeException(e);}});
            try(CloudWalkerRemote remote=new CloudWalkerRemote(ip,server.getLocalPort(),(host,port,path)->LanHttp.get(host,port,path,new Socket(addr,port)))){remote.press(24);}
            f.get(8,TimeUnit.SECONDS);
        }
        try(ServerSocket server=new ServerSocket(0,5,addr)){
            server.setSoTimeout(5000);
            Future<?> f=worker.submit(()->{try(Socket s=server.accept()){
                s.setSoTimeout(5000);
                InputStream in=s.getInputStream(); OutputStream out=s.getOutputStream();
                check(LanHttp.line(in,2048).equals("GET / HTTP/1.1"),"CVTE abertura WebSocket");
                String keyHeader="";
                while(true){String line=LanHttp.line(in,2048);if(line.isEmpty())break;if(line.toLowerCase(Locale.ROOT).startsWith("sec-websocket-key:"))keyHeader=line.substring(line.indexOf(':')+1).trim();}
                String accept=Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-1").digest((keyHeader+"258EAFA5-E914-47DA-95CA-C5AB0DC85B11").getBytes(StandardCharsets.US_ASCII)));
                out.write(("HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: "+accept+"\r\n\r\n").getBytes(StandardCharsets.US_ASCII));out.flush();
                int op=in.read(),len=in.read();check(op==130&&(len&128)!=0&&(len&127)==key.length,"WebSocket binário mascarado");
                byte[] mask=LanHttp.read(in,4),payload=LanHttp.read(in,len&127);for(int i=0;i<payload.length;i++)payload[i]^=mask[i&3];
                check(Arrays.equals(payload,key),"payload CVTE recebido pelo servidor simulado");
            }catch(Exception e){throw new RuntimeException(e);}});
            try(CvteRemote remote=new CvteRemote(new LanWebSocket(ip,server.getLocalPort(),"/",false,"",3500,new Socket(addr,server.getLocalPort())))){remote.press(24);f.get(8,TimeUnit.SECONDS);}
        }finally{worker.shutdownNow();}
        System.out.println("Total Wisdom Share: "+total+" verificações aprovadas (simulação).");
    }
}
