package br.com.neoremote;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
/** Bounded HTTP for local protocols, without redirects. */
final class LanHttp {
    static final class Reply { final int code; final String body; Reply(int c,String b){code=c;body=b;} }
    static Reply post(String ip,int port,String path,Map<String,String> headers,String body)throws IOException{
        return request("POST",ip,port,path,headers,body,new Socket());
    }
    static Reply get(String ip,int port,String path)throws IOException { return get(ip,port,path,new Socket()); }
    static Reply get(String ip,int port,String path,Socket socket)throws IOException{return request("GET",ip,port,path,Collections.emptyMap(),"",socket);}
    private static Reply request(String method,String ip,int port,String path,Map<String,String> headers,String body,Socket socket)throws IOException{
        LocalNetwork.validate(ip);
        if(port<1||port>65535||path==null||!path.startsWith("/")||path.length()>2048||path.matches("(?s).*[\\r\\n ].*"))throw new IOException("Endereço de serviço inválido.");
        byte[] bytes=body.getBytes(StandardCharsets.UTF_8);
        try(Socket s=socket){
            if(!s.isConnected())s.connect(new InetSocketAddress(ip,port),2000);s.setSoTimeout(4500);
            StringBuilder h=new StringBuilder(method+" "+path+" HTTP/1.1\r\nHost: "+ip+":"+port+"\r\nConnection: close\r\nAccept-Encoding: identity\r\nContent-Length: "+bytes.length+"\r\n");
            for(Map.Entry<String,String> e:headers.entrySet()){
                if(!e.getKey().matches("[A-Za-z0-9-]+")||e.getValue().matches("(?s).*[\\r\\n].*"))throw new IOException("Cabeçalho inválido.");
                h.append(e.getKey()).append(": ").append(e.getValue()).append("\r\n");
            }
            h.append("\r\n");s.getOutputStream().write(h.toString().getBytes(StandardCharsets.UTF_8));s.getOutputStream().write(bytes);s.getOutputStream().flush();
            InputStream in=new BufferedInputStream(s.getInputStream());String status=line(in,1024);
            if(!status.matches("HTTP/1\\.[01] [0-9]{3}.*"))throw new IOException("Resposta HTTP inválida.");
            int code=Integer.parseInt(status.substring(9,12));Map<String,String> fields=new HashMap<>();int total=0;
            while(true){String l=line(in,4096);total+=l.length();if(total>16384)throw new IOException("Cabeçalhos longos.");if(l.isEmpty())break;int p=l.indexOf(':');if(p>0)fields.put(l.substring(0,p).toLowerCase(Locale.ROOT),l.substring(p+1).trim());}
            ByteArrayOutputStream out=new ByteArrayOutputStream();final int max=131072;
            if("chunked".equalsIgnoreCase(fields.get("transfer-encoding"))){
                while(true){String l=line(in,128).split(";",2)[0].trim();int n=Integer.parseInt(l,16);if(n==0)break;if(n<0||n>max-out.size())throw new IOException("Resposta longa.");out.write(read(in,n));if(!line(in,8).isEmpty())throw new IOException("Bloco inválido.");}
            }else if(fields.containsKey("content-length")){
                int n=Integer.parseInt(fields.get("content-length"));if(n<0||n>max)throw new IOException("Resposta longa.");out.write(read(in,n));
            }else{byte[] b=new byte[4096];int n;while((n=in.read(b))>=0){if(out.size()+n>max)throw new IOException("Resposta longa.");out.write(b,0,n);}}
            return new Reply(code,new String(out.toByteArray(),StandardCharsets.UTF_8));
        }
    }
    static byte[] read(InputStream in,int n)throws IOException{byte[] b=new byte[n];int i=0;while(i<n){int r=in.read(b,i,n-i);if(r==-1)throw new EOFException("Conexão encerrada.");i+=r;}return b;}
    static String line(InputStream in,int max)throws IOException{ByteArrayOutputStream out=new ByteArrayOutputStream();while(out.size()<max){int b=in.read();if(b==-1)throw new EOFException();if(b==10)return new String(out.toByteArray(),StandardCharsets.US_ASCII).trim();if(b!=13)out.write(b);}throw new IOException("Linha muito longa.");}
}
