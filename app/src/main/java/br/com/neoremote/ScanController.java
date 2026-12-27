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
    String prefix,ownIp,gateway,baselinePrefix,baselineGateway;
    int start,end,guided;
    boolean running,locating;
    ConcurrentHashMap<String,Device> results;
    AtomicInteger pending;
    List<Device> rows=Collections.emptyList();
    Set<String> previous;
    List<DeviceIdentity.Sample> offFirst,offSecond,onFirst;
    static final class Device {
        final String ip;
        String name="",kind="Tipo não identificado",evidence="",protocol="";
        int nameScore,kindScore,onCount,offCount; boolean appeared,adbSeen,savedMatch,compared; String manufacturer="",model="",changedFrom=""; final Set<String> ids=new LinkedHashSet<>(); DlnaRemote.Endpoint dlna;
        Device(String ip){this.ip=ip;}
        synchronized void merge(String n,int ns,String k,int ks,String e){
            if(n!=null&&!n.trim().isEmpty()&&ns>=nameScore){name=clean(n);nameScore=ns;}
            if(k!=null&&!k.isEmpty()&&ks>=kindScore){kind=k;kindScore=ks;}
            if(e!=null&&!e.isEmpty()&&!evidence.contains(e))evidence=clean(evidence.isEmpty()?e:evidence+" · "+e);
        }
        synchronized String title(boolean isNew){
            String id=name.isEmpty()?ip:name+" · "+ip;
            return id+"\n"+kind+(savedMatch?" • Identificador cadastrado encontrado":"")+(manufacturer.isEmpty()?"":"\nFabricante: "+manufacturer)+(model.isEmpty()?"":" • Modelo: "+model)+(ids.isEmpty()?"":"\n"+DeviceIdentity.display(ids))+
                (compared?"\nLigada: "+onCount+"/2 · Desligada: "+offCount+"/2"+(appeared&&onCount==2?" • Candidato recorrente (não confirmado)":appeared?" • Candidato":""):"")+
                (changedFrom.isEmpty()?"":"\nMesmo identificador, IP anterior: "+changedFrom)+(protocol.isEmpty()?"":"\n"+protocol)+(evidence.isEmpty()?"":"\n"+evidence);
        }
        synchronized boolean tvCandidate(){return savedMatch||appeared||kind.contains("TV")||kind.contains("Cast")||kind.contains("Roku")||kind.contains("mídia")||kind.contains("webOS");}
        synchronized int rank(){return savedMatch?0:appeared&&onCount==2?1:appeared?2:tvCandidate()?3:kind.equals("Tipo não identificado")?5:4;}
        synchronized DeviceIdentity.Sample sample(){return new DeviceIdentity.Sample(ip,ids);}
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
    void identity(String host,String maker,String model,String... keys){
        if(!accepts(host)||special(host))return;Device d=results.computeIfAbsent(host,Device::new);
        synchronized(d){if(maker!=null&&!maker.isEmpty())d.manufacturer=Device.clean(maker);if(model!=null&&!model.isEmpty())d.model=Device.clean(model);for(String k:DeviceIdentity.clean(Arrays.asList(keys)))if(d.ids.size()<12)d.ids.add(k);}
    }
    void recordFingerprint(SmartTvFingerprint.Result f){
        if(!f.reachable||!accepts(f.ip)||special(f.ip))return;
        Device d=results.computeIfAbsent(f.ip,Device::new);
        d.merge(f.name,f.nameScore,f.kind,f.score,f.evidence());
        identity(f.ip,f.manufacturer,f.model,f.ids.toArray(new String[0]));
        synchronized(d){if(f.score>=40)d.protocol=f.protocol;d.adbSeen=f.open.contains(5555);}
    }
    @Override public void onClick(View v){if(!running&&guided==0){locating=false;beginScan();}}
    void startGuided(){
        if(running||guided!=0){Toast.makeText(activity,"Aguarde o fim da busca atual.",Toast.LENGTH_SHORT).show();return;}
        new AlertDialog.Builder(activity).setTitle("Identificar minha TV")
            .setMessage("Desligue a TV da tomada. O app fará duas buscas com ela desligada e duas com ela ligada. Mantenha os outros aparelhos e o celular na mesma rede.")
            .setNegativeButton("Cancelar",null).setPositiveButton("TV desligada",(d,w)->{locating=false;guided=1;beginScan();}).show();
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
        if(guided>1&&(!prefix.equals(baselinePrefix)||!gateway.equals(baselineGateway))){activity.status.setText("A rede mudou. Repita a identificação guiada.");guided=0;return;}
        if(guided==1){baselinePrefix=prefix;baselineGateway=gateway;}
        results=new ConcurrentHashMap<>();
        advertise(ownIp,"Este celular",100,"Celular Android",100,"Endereço local");
        advertise(gateway,"Roteador / gateway",100,"Roteador",100,"Gateway da rede");
        pending=new AtomicInteger(34);running=true;button.setEnabled(false);
        activity.status.setText((guided>0?"Busca "+guided+"/4 · TV "+(guided<=2?"desligada":"ligada")+". ":locating?"Buscando TV cadastrada. ":"")+"Analisando serviços locais. Aguarde até 60 segundos por busca…");
        for(int i=0;i<32;i++)new Thread(new ScanWorker(this,i),"neo-ip-"+i).start();
        new Thread(()->{try{DeviceDiscovery.mdns(this);}catch(Exception ignored){}finally{done();}},"neo-mdns").start();
        new Thread(()->{try{DeviceDiscovery.ssdp(this,wifi);}catch(Exception ignored){}finally{done();}},"neo-upnp").start();
    }
    void done(){if(pending.decrementAndGet()==0)activity.runOnUiThread(this);}
    void findSaved(){
        if(running||guided!=0){Toast.makeText(activity,"Aguarde a busca atual.",Toast.LENGTH_SHORT).show();return;}
        if(activity.savedIp().isEmpty()){activity.status.setText("Cadastre sua TV primeiro, após identificá-la.");return;}
        locating=true;beginScan();
    }
    private List<DeviceIdentity.Sample> samples(List<Device> list){List<DeviceIdentity.Sample> out=new ArrayList<>();for(Device d:list)if(!special(d.ip))out.add(d.sample());return out;}
    @Override public void run(){
        if(activity.isFinishing()||activity.isDestroyed())return;
        running=false;button.setEnabled(true);
        rows=new ArrayList<>(results.values());
        Set<String> old=previous;previous=new HashSet<>(results.keySet());
        activity.recordHistory(rows);
        if(guided==1){offFirst=samples(rows);guided=2;beginScan();return;}
        if(guided==2){
            offSecond=samples(rows);guided=3;
            activity.status.setText("Duas buscas concluídas. Ligue a TV e aguarde a conexão.");
            new AlertDialog.Builder(activity).setTitle("Agora ligue sua TV")
                .setMessage("Ligue a TV e aguarde a tela inicial e o Wi-Fi (cerca de 1 minuto). Serão realizadas mais duas buscas.")
                .setNegativeButton("Cancelar",(d,w)->guided=0).setOnCancelListener(d->guided=0)
                .setPositiveButton("TV ligada",(d,w)->beginScan()).show();return;
        }
        if(guided==3){onFirst=samples(rows);guided=4;beginScan();return;}
        boolean comparison=guided==4;guided=0;
        if(comparison){
            for(Device d:rows)if(!special(d.ip)){
                DeviceIdentity.Sample sample=d.sample();d.compared=true;d.onCount=DeviceIdentity.seen(sample,onFirst,false)?2:1;
                d.offCount=(DeviceIdentity.seen(sample,offFirst,true)?1:0)+(DeviceIdentity.seen(sample,offSecond,true)?1:0);
                d.appeared=d.offCount==0;d.changedFrom=DeviceIdentity.previousAddress(sample,onFirst);
            }
        }
        Set<String> saved=activity.savedIds();List<Device> matches=new ArrayList<>();
        for(Device d:rows)if(!special(d.ip)&&DeviceIdentity.stableMatch(saved,d.ids))matches.add(d);
        if(matches.size()==1){Device d=matches.get(0);d.savedMatch=true;String prior=activity.savedIp();if(!prior.equals(d.ip))d.changedFrom=prior;activity.updateSavedIp(d.ip);}
        rows.sort(Comparator.comparingInt(Device::rank).thenComparingInt(d->Integer.parseInt(d.ip.substring(prefix.length()))));
        List<Device> candidates=new ArrayList<>();
        for(Device d:rows)if(!special(d.ip)&&d.tvCandidate())candidates.add(d);
        if(locating){
            locating=false;
            if(matches.size()==1){activity.status.setText("Identificador da TV cadastrada encontrado. Confira o aparelho antes de conectar.");show(matches,old,false);return;}
            activity.status.setText(matches.size()>1?"Identificador repetido em mais de um IP. Confira manualmente, sem atualizar o cadastro.":saved.isEmpty()?"O cadastro lembra apenas o IP; não há identidade estável. Confira a lista ou o roteador.":"Identificador cadastrado não anunciado. Confira a TV ligada e o Wi-Fi; nenhum novo IP foi assumido.");
            show(rows,old,true);return;
        }
        if(comparison){
            long count=candidates.stream().filter(d->d.appeared&&d.onCount==2).count();
            activity.status.setText(count==0?"Nenhum candidato recorrente apareceu nas duas buscas com a TV ligada. Veja todos ou consulte o roteador.":count+" candidato(s) recorrentes: presentes nas duas buscas ligada, ausentes nas duas desligada. Selecione para testar.");
        }else activity.status.setText(candidates.isEmpty()?"Nenhuma TV reconhecida pelos anúncios. Use Identificar minha TV ou consulte o roteador.":"Selecione a TV provável para testar os protocolos.");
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
        activity.selectDiscovered(d.ip,d.title(false),d.dlna,d.adbSeen,new LinkedHashSet<>(d.ids));
    }
    // TCP: 2 open, 1 connection refused (host answered), 0 no evidence.
    static int probe(String ip,int port){
        try(Socket s=new Socket()){s.connect(new InetSocketAddress(ip,port),160);return 2;}
        catch(Exception e){String m=e.getMessage();return m!=null&&(m.contains("ECONNREFUSED")||m.contains("refused"))?1:0;}
    }
    static boolean reachable(String ip){try{return InetAddress.getByName(ip).isReachable(220);}catch(Exception e){return false;}}
}

