package br.com.neoremote;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.net.DhcpInfo;
import android.net.wifi.WifiManager;
import android.view.View;
import android.widget.Button;
import android.widget.Toast;
import java.net.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/** Combines IP reachability, announced network services and device descriptions. */
final class ScanController implements View.OnClickListener, DialogInterface.OnClickListener, Runnable {
    final MainActivity activity;
    final Button button;
    String prefix, ownIp, gateway;
    int start, end;
    ConcurrentHashMap<String,Device> results;
    AtomicInteger pending;
    List<Device> rows = Collections.emptyList();
    Set<String> previous = null;

    static final class Device {
        final String ip;
        String name = "", kind = "Tipo não identificado", evidence = "";
        int nameScore=0, kindScore=0, portType=-1;
        Device(String ip){this.ip=ip;}
        synchronized void merge(String n,int ns,String k,int ks,String e){
            if(n!=null&&!n.trim().isEmpty()&&ns>=nameScore){name=clean(n);nameScore=ns;}
            if(k!=null&&!k.isEmpty()&&ks>=kindScore){kind=k;kindScore=ks;}
            if(e!=null&&!e.isEmpty()&&!evidence.contains(e)){evidence=clean(evidence.isEmpty()?e:evidence+" · "+e);}
        }
        synchronized String title(boolean isNew){
            String p=portType==3?" • 6466 + 6467 abertas":portType==2?" • controle parcial":portType==1?" • Cast detectado":"";
            return (name.isEmpty()?ip:name+" · "+ip)+"\n"+kind+p+
                (isNew?" • NOVO IP":"")+(evidence.isEmpty()?"":"\n"+evidence);
        }
        synchronized int rank(){return kind.contains("TV")?0:kind.contains("mídia")||kind.contains("Cast")?1:kind.contains("não identificado")?3:2;}
        private static String clean(String s){s=s.replaceAll("[\\p{Cntrl}]"," ").trim();return s.length()>180?s.substring(0,180):s;}
    }
    ScanController(MainActivity activity, Button button) {this.activity=activity;this.button=button;}
    static String formatIp(int n){return (n&255)+"."+((n>>>8)&255)+"."+((n>>>16)&255)+"."+((n>>>24)&255);}
    boolean accepts(String ip){
        try {
            String normalized=LocalNetwork.validate(ip);
            if(!normalized.startsWith(prefix))return false;
            int last=Integer.parseInt(normalized.substring(prefix.length()));
            return last>=start&&last<=end;
        }catch(Exception e){return false;}
    }
    void advertise(String ip,String name,int nameScore,String kind,int kindScore,String evidence){
        if(!accepts(ip))return;
        results.computeIfAbsent(ip,Device::new).merge(name,nameScore,kind,kindScore,evidence);
    }
    void recordPorts(String ip,int type){
        if(type<0||!accepts(ip))return;
        Device d=results.computeIfAbsent(ip,Device::new);
        synchronized(d){d.portType=type;}
        if(type==3)d.merge("",0,"Possível Android TV",80,"Android TV Remote v2");
        else if(type==2)d.merge("",0,"Possível Android TV",65,"Serviço remoto parcial");
        else if(type==1)d.merge("",0,"Dispositivo Cast / mídia",45,"Serviço Cast");
    }
    @Override public void onClick(View v) {
        WifiManager wifi=(WifiManager)activity.getApplicationContext().getSystemService("wifi");
        DhcpInfo dhcp=wifi==null?null:wifi.getDhcpInfo();
        if(dhcp==null||dhcp.ipAddress==0){activity.status.setText("Conecte o celular ao Wi-Fi da TV antes de escanear.");return;}
        int address=dhcp.ipAddress;
        ownIp=formatIp(address);gateway=formatIp(dhcp.gateway);
        try{LocalNetwork.validate(ownIp);}catch(Exception e){activity.status.setText("A busca exige rede IPv4 privada. Use o IP manual.");return;}
        prefix=ownIp.substring(0,ownIp.lastIndexOf('.')+1);
        int mask=(dhcp.netmask>>>24)&255,network=(address>>>24)&mask;
        start=network+1;end=(network|(255^mask))-1;
        if(start>end){activity.status.setText("Rede sem faixa IPv4 pesquisável. Use o IP manual.");return;}
        results=new ConcurrentHashMap<>();
        advertise(ownIp,"Este celular",100,"Celular Android",100,"Endereço local");
        advertise(gateway,"Roteador / gateway",100,"Roteador",100,"Gateway da rede");
        pending=new AtomicInteger(34);button.setEnabled(false);
        activity.status.setText("Escaneando IPs, nomes e serviços de rede (mDNS / UPnP). Aguarde até 40 segundos…");
        for(int i=0;i<32;i++)new Thread(new ScanWorker(this,i),"neo-ip-"+i).start();
        new Thread(()->{try{DeviceDiscovery.mdns(this);}catch(Exception ignored){}finally{done();}},"neo-mdns").start();
        new Thread(()->{try{DeviceDiscovery.ssdp(this,wifi);}catch(Exception ignored){}finally{done();}},"neo-upnp").start();
    }
    void done(){if(pending.decrementAndGet()==0)activity.runOnUiThread(this);}
    @Override public void run(){
        if(activity.isFinishing()||activity.isDestroyed())return;
        button.setEnabled(true);
        rows=new ArrayList<>(results.values());
        rows.sort(Comparator.comparingInt(Device::rank).thenComparingInt(d->Integer.parseInt(d.ip.substring(prefix.length()))));
        Set<String> old=previous;previous=new HashSet<>(results.keySet());
        if(rows.isEmpty()){activity.status.setText("Nenhum IP respondeu. Confira a rede e se a TV está ligada.");return;}
        String[] labels=new String[rows.size()];
        for(int i=0;i<rows.size();i++){Device d=rows.get(i);labels[i]=d.title(old!=null&&!old.contains(d.ip));}
        activity.status.setText("Selecione sua TV. Se o nome não aparecer, escaneie com ela desligada e novamente ligada; candidatos novos terão a marca NOVO IP.");
        new AlertDialog.Builder(activity).setTitle("Aparelhos encontrados ("+rows.size()+")")
            .setItems(labels,this).setNegativeButton("Fechar",null).show();
    }
    @Override public void onClick(DialogInterface dialog,int which){
        Device d=rows.get(which);
        if(d.ip.equals(ownIp)||d.ip.equals(gateway)){
            Toast.makeText(activity,"Este endereço é do celular ou do roteador; selecione a TV.",Toast.LENGTH_LONG).show();return;
        }
        activity.ip.setText(d.ip);
        activity.status.setText("IP "+d.ip+" selecionado. Testando serviço de controle…");
        activity.testIp();
    }
    // 2: TCP aberto, 1: TCP recusado (host respondeu), 0: sem evidência.
    static int probe(String ip,int port){
        try(Socket socket=new Socket()){
            socket.connect(new InetSocketAddress(ip,port),180);return 2;
        }catch(Exception ex){
            String m=ex.getMessage();return m!=null&&(m.contains("ECONNREFUSED")||m.contains("refused"))?1:0;
        }
    }
    static boolean reachable(String ip){
        try{return InetAddress.getByName(ip).isReachable(220);}catch(Exception e){return false;}
    }
    static int classify(String ip){
        int c=probe(ip,6466),p=probe(ip,6467);
        if(c==2&&p==2)return 3;if(c==2||p==2)return 2;
        int cast1=probe(ip,8008),cast2=probe(ip,8009);
        if(cast1==2||cast2==2)return 1;
        if((c|p|cast1|cast2)!=0||reachable(ip))return 0;
        if(probe(ip,80)!=0||probe(ip,443)!=0||probe(ip,445)!=0||probe(ip,22)!=0)return 0;
        return -1;
    }
}
