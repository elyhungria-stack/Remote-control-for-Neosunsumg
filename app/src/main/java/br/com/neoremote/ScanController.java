package br.com.neoremote;

import android.app.AlertDialog;
import android.net.DhcpInfo;
import android.net.wifi.WifiManager;
import android.view.View;
import android.widget.Button;
import android.widget.Toast;
import java.net.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/** Multi-protocol, read-only local discovery with a guided TV-power comparison. */
final class ScanController implements View.OnClickListener,Runnable {
    final MainActivity activity; final Button button;
    String prefix,ownIp,gateway,baselinePrefix;
    int start,end,guided;
    boolean running;
    ConcurrentHashMap<String,Device> results;
    AtomicInteger pending;
    List<Device> rows=Collections.emptyList();
    Set<String> previous,baseline;
    static final class Device {
        final String ip;
        String name="",kind="Tipo não identificado",evidence="",protocol="";
        int nameScore,kindScore; boolean appeared,adbSeen; DlnaRemote.Endpoint dlna;
        Device(String ip){this.ip=ip;}
        synchronized void merge(String n,int ns,String k,int ks,String e){
            if(n!=null&&!n.trim().isEmpty()&&ns>=nameScore){name=clean(n);nameScore=ns;}
            if(k!=null&&!k.isEmpty()&&ks>=kindScore){kind=k;kindScore=ks;}
            if(e!=null&&!e.isEmpty()&&!evidence.contains(e))evidence=clean(evidence.isEmpty()?e:evidence+" · "+e);
        }
        synchronized String title(boolean isNew){
            String id=name.isEmpty()?ip:name+" · "+ip;
            String confidence=appeared?"Apareceu após ligar a TV":kindScore>=95&&!kind.equals("Celular Android")&&!kind.equals("Roteador")?"Identificação por resposta do aparelho":kindScore>=75&&kindScore<100?"Provável (anúncio ou serviço)":kindScore>=40&&kindScore<100?"Candidato; não confirmado":"";
            return id+"\n"+kind+(isNew?" • NOVO IP":"")+(confidence.isEmpty()?"":"\n"+confidence)+
                (protocol.isEmpty()?"":" • "+protocol)+(evidence.isEmpty()?"":"\n"+evidence);
        }
        synchronized boolean tvCandidate(){
            return appeared||kind.contains("TV")||kind.contains("Cast")||kind.contains("Roku")||kind.contains("mídia")||kind.contains("webOS");
        }
        synchronized int rank(){return appeared?0:tvCandidate()?1:kind.equals("Tipo não identificado")?4:3;}
        private static String clean(String s){s=s.replaceAll("[\\p{Cntrl}]"," ").trim();return s.length()>220?s.substring(0,220):s;}
    }
    ScanController(MainActivity a,Button b){activity=a;button=b;}
    static String formatIp(int n){return (n&255)+"."+((n>>>8)&255)+"."+((n>>>16)&255)+"."+((n>>>24)&255);}
    boolean accepts(String ip){
        try{String normal=LocalNetwork.validate(ip);if(!normal.startsWith(prefix))return false;int last=Integer.parseInt(normal.substring(prefix.length()));return last>=start&&last<=end;}catch(Exception e){return false;}
    }
    boolean special(String ip){return ip!=null&&(ip.equals(ownIp)||ip.equals(gateway));}
    void advertise(String ip,String name,int nameScore,String kind,int kindScore,String evidence){
        if(!accepts(ip))return;
        if(special(ip)&&results.containsKey(ip))return;
        results.computeIfAbsent(ip,Device::new).merge(name,nameScore,kind,kindScore,evidence);
    }
    void recordDlna(String ip,DlnaRemote.Endpoint endpoint){if(!accepts(ip)||special(ip))return;Device d=results.computeIfAbsent(ip,Device::new);synchronized(d){d.dlna=endpoint;d.merge("",0,"Dispositivo de mídia / possível TV",45,"DLNA: volume/mudo");}}
    void recordFingerprint(SmartTvFingerprint.Result f){
        if(!f.reachable||!accepts(f.ip)||special(f.ip))return;
        Device d=results.computeIfAbsent(f.ip,Device::new);
        d.merge(f.name,f.nameScore,f.kind,f.score,f.evidence());
        synchronized(d){if(f.score>=40)d.protocol=f.protocol;d.adbSeen=f.open.contains(5555);}
    }
    @Override public void onClick(View v){if(!running){guided=0;beginScan();}}
    void startGuided(){
        if(running){Toast.makeText(activity,"Aguarde o fim da busca atual.",Toast.LENGTH_SHORT).show();return;}
        new AlertDialog.Builder(activity).setTitle("Identificar minha TV")
            .setMessage("Passo 1 de 2: desligue a TV da tomada ou desligue completamente a conexão dela. Mantenha o celular no mesmo Wi-Fi. Depois toque em TV desligada.")
            .setNegativeButton("Cancelar",null).setPositiveButton("TV desligada",(d,w)->{guided=1;beginScan();}).show();
    }
    private void beginScan(){
        if(running)return;
        WifiManager wifi=(WifiManager)activity.getApplicationContext().getSystemService("wifi");
        DhcpInfo dhcp=wifi==null?null:wifi.getDhcpInfo();
        if(dhcp==null||dhcp.ipAddress==0){activity.status.setText("Conecte o celular ao Wi-Fi da TV.");guided=0;return;}
        int a=dhcp.ipAddress;ownIp=formatIp(a);gateway=formatIp(dhcp.gateway);
        try{LocalNetwork.validate(ownIp);}catch(Exception e){activity.status.setText("A busca exige uma rede IPv4 privada.");guided=0;return;}
        prefix=ownIp.substring(0,ownIp.lastIndexOf('.')+1);
        int mask=(dhcp.netmask>>>24)&255,net=(a>>>24)&mask;
        start=net+1;end=(net|(255^mask))-1;
        if(start>end){activity.status.setText("Rede sem faixa IPv4 pesquisável. Use IP manual.");guided=0;return;}
        if(guided==2&&!prefix.equals(baselinePrefix)){activity.status.setText("A rede mudou. Repita a identificação guiada.");guided=0;return;}
        results=new ConcurrentHashMap<>();
        advertise(ownIp,"Este celular",100,"Celular Android",100,"Endereço local");
        advertise(gateway,"Roteador / gateway",100,"Roteador",100,"Gateway da rede");
        pending=new AtomicInteger(34);running=true;button.setEnabled(false);
        activity.status.setText((guided==1?"Passo 1: ":guided==2?"Passo 2: ":"")+"Analisando Smart TVs, nomes e serviços locais. Aguarde até 60 segundos…");
        for(int i=0;i<32;i++)new Thread(new ScanWorker(this,i),"neo-ip-"+i).start();
        new Thread(()->{try{DeviceDiscovery.mdns(this);}catch(Exception ignored){}finally{done();}},"neo-mdns").start();
        new Thread(()->{try{DeviceDiscovery.ssdp(this,wifi);}catch(Exception ignored){}finally{done();}},"neo-upnp").start();
    }
    void done(){if(pending.decrementAndGet()==0)activity.runOnUiThread(this);}
    @Override public void run(){
        if(activity.isFinishing()||activity.isDestroyed())return;
        running=false;button.setEnabled(true);
        rows=new ArrayList<>(results.values());
        Set<String> old=previous;previous=new HashSet<>(results.keySet());
        if(guided==1){
            baseline=new HashSet<>(results.keySet());baselinePrefix=prefix;guided=2;
            activity.status.setText("Primeira busca concluída. Ligue a TV e aguarde o Wi-Fi.");
            new AlertDialog.Builder(activity).setTitle("Passo 2 de 2")
                .setMessage("Ligue a TV. Aguarde a tela inicial e a conexão Wi-Fi. Toque em TV ligada para comparar as duas buscas.")
                .setNegativeButton("Cancelar",(d,w)->guided=0).setOnCancelListener(d->guided=0)
                .setPositiveButton("TV ligada",(d,w)->beginScan()).show();return;
        }
        boolean comparison=guided==2;guided=0;
        if(comparison&&baseline!=null){
            for(Device d:rows)if(!special(d.ip)&&!baseline.contains(d.ip))d.appeared=true;
        }
        rows.sort(Comparator.comparingInt(Device::rank).thenComparingInt(d->Integer.parseInt(d.ip.substring(prefix.length()))));
        List<Device> candidates=new ArrayList<>();
        for(Device d:rows)if(!special(d.ip)&&d.tvCandidate())candidates.add(d);
        if(comparison){
            long count=candidates.stream().filter(d->d.appeared).count();
            activity.status.setText(count==0?"Nenhum novo IP apareceu. Confira a conexão da TV ou veja todos os dispositivos.":count+" candidato(s) apareceram depois de ligar a TV. Selecione para testar.");
        }else activity.status.setText(candidates.isEmpty()?"Nenhuma TV reconhecida pelos anúncios. Use Identificar minha TV para comparar desligada/ligada.":"Selecione a TV provável para testar os protocolos.");
        show(candidates.isEmpty()?rows:candidates,old,candidates.isEmpty());
    }
    private void show(List<Device> list,Set<String> old,boolean all){
        String[] labels=new String[list.size()];
        for(int i=0;i<list.size();i++){Device d=list.get(i);labels[i]=d.title(old!=null&&!old.contains(d.ip));}
        AlertDialog.Builder dialog=new AlertDialog.Builder(activity).setTitle(all?"Todos os aparelhos ("+list.size()+")":"Possíveis Smart TVs ("+list.size()+")")
            .setItems(labels,(d,which)->select(list.get(which))).setNegativeButton("Fechar",null);
        if(!all)dialog.setNeutralButton("Ver todos",(d,w)->show(rows,old,true));
        else dialog.setNeutralButton("Identificar TV",(d,w)->startGuided());
        dialog.show();
    }
    private void select(Device d){
        if(special(d.ip)){Toast.makeText(activity,"Este IP é do celular ou roteador. Selecione a TV.",Toast.LENGTH_LONG).show();return;}
        activity.selectDiscovered(d.ip,d.title(false),d.dlna,d.adbSeen);
    }
    // TCP: 2 open, 1 connection refused (host answered), 0 no evidence.
    static int probe(String ip,int port){
        try(Socket s=new Socket()){s.connect(new InetSocketAddress(ip,port),160);return 2;}
        catch(Exception e){String m=e.getMessage();return m!=null&&(m.contains("ECONNREFUSED")||m.contains("refused"))?1:0;}
    }
    static boolean reachable(String ip){try{return InetAddress.getByName(ip).isReachable(220);}catch(Exception e){return false;}}
}
