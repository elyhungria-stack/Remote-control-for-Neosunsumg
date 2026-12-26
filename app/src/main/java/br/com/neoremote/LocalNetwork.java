package br.com.neoremote;
import java.net.*;
import java.io.*;
final class LocalNetwork {
    static String validate(String ip){String v=ip.trim();String[] a=v.split("\\.",-1);if(a.length!=4)throw new IllegalArgumentException("Informe o IPv4 local da TV, por exemplo 192.168.1.105.");int[] x=new int[4];for(int i=0;i<4;i++){if(!a[i].matches("[0-9]{1,3}"))throw new IllegalArgumentException("IP inválido.");x[i]=Integer.parseInt(a[i]);if(x[i]>255)throw new IllegalArgumentException("IP inválido.");}if(!(x[0]==10||x[0]==192&&x[1]==168||x[0]==172&&x[1]>=16&&x[1]<=31||x[0]==169&&x[1]==254))throw new IllegalArgumentException("Use somente um endereço da rede local privada.");return x[0]+"."+x[1]+"."+x[2]+"."+x[3];}
    static boolean probe(String host,int port){try(Socket s=new Socket()){s.connect(new InetSocketAddress(validate(host),port),1200);return true;}catch(Exception e){return false;}}
}
