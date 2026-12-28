package br.com.neoremote;

import java.net.*;
import java.util.*;
import java.util.concurrent.*;

/** Targeted diagnostic of documented local control/receiver TCP ports only.
 * Matching ports are clues, not proof of a proprietary protocol. */
final class WisdomServices {
    static final int[] CORE={5511,8125,8121,57395,8080,8000,56789,25123,25124,52025,53000,52333,8600,8700,7385,29736,2067,39458};
    static Set<Integer> allPorts(){
        Set<Integer> ports=new TreeSet<>();
        for(int p:CORE)ports.add(p);
        for(int p=51010;p<=51060;p++)ports.add(p);
        for(int p=52020;p<=52030;p++)ports.add(p);
        for(int p=7382;p<=7400;p++)ports.add(p);
        return ports;
    }
    static final class Report {
        final Set<Integer> open=new TreeSet<>();
        int refused, timeout, other;
        boolean cvteSocket;
        String cloudWalker="";
        boolean eshareHint(){return open.contains(8121)||open.contains(57395)||open.contains(56789)||open.contains(53000)||open.stream().anyMatch(x->x>=51010&&x<=51060||x>=52020&&x<=52030);}
        boolean mhHint(){return open.stream().anyMatch(x->x>=7382&&x<=7400)||open.contains(29736)||open.contains(39458)||open.contains(2067);}
        String detail(){
            return "Wisdom Share — "+allPorts().size()+" portas TCP adicionais testadas"
                +"\nAbertas: "+(open.isEmpty()?"nenhuma":open)+" | recusadas: "+refused+" | sem resposta: "+timeout+" | outros: "+other
                +"\nCVTE 8125: "+(cvteSocket?"WebSocket aceito; teclas ainda não verificadas":open.contains(8125)?"TCP aberto, WebSocket não confirmado":"não detectado")
                +"\nCloudWalker 5511: "+(!cloudWalker.isEmpty()?"identidade /tvInfo: "+cloudWalker:open.contains(5511)?"TCP aberto, identidade não confirmada":"não detectado")
                +"\nEShare: "+(eshareHint()?"portas compatíveis (apenas indício)":"nenhum indício TCP")
                +"\nMHShare / MAXHUB: "+(mhHint()?"portas compatíveis (apenas indício)":"nenhum indício TCP")
                +"\nEShare e MHShare: diagnóstico, sem envio de comandos; portas abertas não garantem protocolo. UDP não testado.";
        }
    }
    static int probe(String ip,int p){
        try(Socket s=new Socket()){s.connect(new InetSocketAddress(ip,p),700);return 2;}
        catch(ConnectException e){String msg=String.valueOf(e.getMessage()).toLowerCase(Locale.ROOT);return msg.contains("refused")||msg.contains("econnrefused")?1:-1;}
        catch(SocketTimeoutException e){return 0;}
        catch(Exception e){return -1;}
    }
    static Report inspect(String address){
        String ip=LocalNetwork.validate(address);
        Report report=new Report();
        List<Integer> ports=new ArrayList<>(allPorts());
        ExecutorService pool=Executors.newFixedThreadPool(12);List<Future<Integer>> results=new ArrayList<>();
        try{
            for(int p:ports)results.add(pool.submit(()->probe(ip,p)));
            for(int i=0;i<ports.size();i++){
                try{int status=results.get(i).get();if(status==2)report.open.add(ports.get(i));else if(status==1)report.refused++;else if(status==0)report.timeout++;else report.other++;}
                catch(InterruptedException e){Thread.currentThread().interrupt();return report;}
                catch(Exception e){report.other++;}
            }
        }finally{pool.shutdownNow();}
        if(report.open.contains(5511))try{String name=CloudWalkerRemote.identify(ip,5511);if(name!=null)report.cloudWalker=name;}catch(Exception ignored){}
        if(report.open.contains(8125))report.cvteSocket=CvteRemote.probe(ip);
        return report;
    }
}
