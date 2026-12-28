package br.com.neoremote;

import java.util.*;
import java.util.regex.*;

/** Local, read-only fingerprints. Open ports are clues, not device identities. */
final class SmartTvFingerprint {
    private static final int[] PORTS={6466,6467,8060,8001,8002,3000,3001,1925,1926,8008,8009,7345,55000,80,443,5555};
    static final class Result {
        final String ip;
        final Set<Integer> open=new LinkedHashSet<>();
        final List<String> signals=new ArrayList<>();
        boolean reachable,androidReady,rokuConfirmed;
        WisdomServices.Report wisdom;
        String adbStatus="não confirmado";
        String name="",kind="Tipo não identificado",protocol="Não identificado";
        int score,nameScore;
        Result(String ip){this.ip=ip;}
        void identify(String n,int ns,String k,String p,int rank,String evidence){
            if(n!=null&&!n.trim().isEmpty()&&ns>=nameScore){name=clean(n);nameScore=ns;}
            if(rank>=score){kind=k;protocol=p;score=rank;}
            if(evidence!=null&&!evidence.isEmpty()&&!signals.contains(evidence))signals.add(clean(evidence));
        }
        String portList(){return open.isEmpty()?"Nenhuma porta de serviço aberta":open.toString();}
        String evidence(){return String.join(" · ",signals);}
        boolean isCandidate(){return score>=40;}
        String diagnostic(){
            return "IP: "+ip+"\nNome: "+(name.isEmpty()?"Não anunciado":name)+"\nTipo: "+kind+
                    "\nProtocolo: "+protocol+"\nPortas abertas: "+portList()+
                    "\nADB 5555: "+adbStatus+"\nAndroid TV 6466/6467: "+(androidReady?"ambas abertas":"não confirmado")+
                    (signals.isEmpty()?"":"\nEvidências: "+evidence())+(wisdom==null?"":"\n\n"+wisdom.detail());
        }
        private static String clean(String s){s=s.replaceAll("[\\p{Cntrl}]"," ").trim();return s.length()>180?s.substring(0,180):s;}
    }
    static Result inspect(String ip){return inspect(ip,false);}
    static Result inspectFocused(String ip){return inspect(ip,true);}
    private static Result inspect(String ip,boolean focused){
        LocalNetwork.validate(ip);
        Result r=new Result(ip);
        if(focused){
            int state=checkAdb(ip,r);if(state>0)r.reachable=true;if(state==2)r.open.add(5555);
        }
        for(int port:PORTS){
            if(focused&&port==5555)continue;
            int state=ScanController.probe(ip,port);
            if(state>0)r.reachable=true;if(state==2)r.open.add(port);
        }
        if(focused){
            r.wisdom=WisdomServices.inspect(ip);
            r.open.addAll(r.wisdom.open);
            if(!r.wisdom.open.isEmpty()||r.wisdom.refused>0)r.reachable=true;
            if(!r.wisdom.cloudWalker.isEmpty())r.identify(r.wisdom.cloudWalker,90,"CloudWalker TV provável","CloudWalker HTTP",95,"5511 /tvInfo retornou identificação");
            if(r.wisdom.cvteSocket)r.identify("",0,"Possível placa CVTE","CVTE/Bytello experimental",75,"8125 aceitou WebSocket (comandos não verificados)");
            if(r.wisdom.eshareHint())r.identify("",0,"Possível receptor EShare","EShare indício",42,"Portas documentadas EShare");
            if(r.wisdom.mhHint())r.identify("",0,"Possível receptor MHShare","MHShare indício",41,"Portas documentadas MAXHUB");
        }
        if(!r.reachable)r.reachable=ScanController.reachable(ip);
        r.androidReady=r.open.contains(6466)&&r.open.contains(6467);
        if(r.androidReady)r.identify("",0,"Android TV provável","Android TV Remote v2",85,"6466 + 6467 abertas");
        else if(r.open.contains(6466)||r.open.contains(6467))r.identify("",0,"Possível Android TV","Android TV Remote parcial",60,"Somente uma porta remota");
        if(r.open.contains(8060)){
            String body=get(ip,8060,"/query/device-info");
            readRoku(r,body);
            if(!r.rokuConfirmed)r.identify("",0,"Candidato Roku / mídia","Roku ECP não confirmado",40,"8060 aberta");
        }
        if(r.open.contains(8001)){
            String body=get(ip,8001,"/api/v2/");
            readSamsung(r,body);
        }
        if(r.open.contains(8001)||r.open.contains(8002)||r.open.contains(55000))
            r.identify("",0,"Candidato Samsung Smart TV","Samsung remoto não confirmado",r.open.contains(8001)&&r.open.contains(8002)?55:40,"Porta Samsung possível");
        if(r.open.contains(3000)&&r.open.contains(3001))
            r.identify("",0,"Candidato LG webOS","webOS SSAP não confirmado",55,"3000 + 3001 abertas");
        else if(r.open.contains(3001))r.identify("",0,"Possível TV / serviço web","webOS não confirmado",40,"3001 aberta");
        if(r.open.contains(1925))readPhilips(r,get(ip,1925,"/system"));
        if(r.open.contains(1925)||r.open.contains(1926))
            r.identify("",0,"Candidato Philips TV","JointSPACE não confirmado",40,"1925/1926 disponível");
        if(r.open.contains(8008)||r.open.contains(8009)){
            if(r.open.contains(8008)){
                String xml=get(ip,8008,"/ssdp/device-desc.xml");
                String n=DeviceDiscovery.tag(xml,"friendlyName"),model=DeviceDiscovery.tag(xml,"modelName"),maker=DeviceDiscovery.tag(xml,"manufacturer"),type=DeviceDiscovery.tag(xml,"deviceType");
                String clues=n+" "+model+" "+maker+" "+type;
                if(!xml.isEmpty()&&!n.isEmpty()){
                    String fam=DeviceDiscovery.guessKind(clues);
                    r.identify(n,90,fam,"DIAL/Cast (identificação)",DeviceDiscovery.kindPriority(fam),("Modelo: "+maker+" "+model).trim());
                }
            }
            r.identify("",0,"Dispositivo Cast / mídia","Cast não é controle remoto",45,"8008/8009 disponível");
        }
        if(!focused)r.adbStatus=r.open.contains(5555)?"porta aberta; protocolo ainda não confirmado":"não confirmado na busca rápida";
        if(r.open.contains(5555))r.identify("",0,"Dispositivo Android/TV possível","ADB não confirmado",40,"5555 aberta: ADB somente com autorização");
        if(r.open.contains(7345))r.identify("",0,"Candidato Vizio SmartCast","SmartCast não confirmado",40,"7345 aberta");
        return r;
    }
    private static int checkAdb(String ip,Result r){
        int attempts=0,refused=0,timeouts=0,other=0;
        for(int wait:new int[]{600,1600,3000}){
            attempts++;
            try(java.net.Socket socket=new java.net.Socket()){
                socket.connect(new java.net.InetSocketAddress(ip,5555),wait);
                r.adbStatus="porta aberta (tentativa "+attempts+"); protocolo ainda não confirmado";
                return 2;
            }catch(java.net.SocketTimeoutException e){timeouts++;}
            catch(java.net.ConnectException e){String m=e.getMessage();if(m!=null&&(m.toLowerCase(Locale.ROOT).contains("refused")||m.contains("ECONNREFUSED")))refused++;else other++;}
            catch(Exception e){other++;}
            try{Thread.sleep(180);}catch(InterruptedException e){Thread.currentThread().interrupt();break;}
        }
        r.adbStatus="não confirmada após "+attempts+" tentativas ("+refused+" recusada(s), "+timeouts+" sem resposta, "+other+" outro(s))";
        return refused>0?1:0;
    }
    private static String get(String ip,int port,String path){return DeviceDiscovery.description(ip,"http://"+ip+":"+port+path);}
    static void readRoku(Result r,String xml){
        if(xml==null||!xml.toLowerCase(Locale.ROOT).contains("<device-info"))return;
        String vendor=DeviceDiscovery.tag(xml,"vendor-name"),model=DeviceDiscovery.tag(xml,"model-name"),
                tv=DeviceDiscovery.tag(xml,"is-tv"),name=DeviceDiscovery.tag(xml,"user-device-name");
        if(name.isEmpty())name=DeviceDiscovery.tag(xml,"friendly-device-name");
        if(name.isEmpty())name=model;
        if(!vendor.toLowerCase(Locale.ROOT).contains("roku")&&tv.isEmpty()&&!xml.contains("<software-version>"))return;
        r.rokuConfirmed=true;r.reachable=true;
        r.identify(name,95,"true".equalsIgnoreCase(tv)?"Roku TV identificada":"Roku / dispositivo de mídia","Roku ECP",100,"Resposta Roku ECP"+(model.isEmpty()?"":" · "+model));
    }
    static void readSamsung(Result r,String body){
        String type=json(body,"type"),model=json(body,"modelName"),name=json(body,"name");
        String clues=(type+" "+model+" "+body).toLowerCase(Locale.ROOT);
        if(!clues.contains("samsung")&&!clues.contains("smarttv")&&!clues.contains("tizen"))return;
        if(model.isEmpty()&&type.isEmpty())return;
        r.identify(name.isEmpty()?model:name,95,"Samsung Smart TV identificada","Samsung API v2",100,"Resposta API Samsung"+(model.isEmpty()?"":" · "+model));
    }
    static void readPhilips(Result r,String body){
        String model=json(body,"model"),name=json(body,"name");
        if(!body.contains("\"api_version\"")&&!body.toLowerCase(Locale.ROOT).contains("jointspace"))return;
        if(name.isEmpty())name=model;
        r.identify(name,90,"Philips TV provável","Philips JointSPACE",90,"Resposta /system"+(model.isEmpty()?"":" · "+model));
    }
    static String json(String body,String key){
        Matcher m=Pattern.compile("\""+Pattern.quote(key)+"\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").matcher(body);
        if(!m.find())return "";String value=m.group(1).replace("\\\"","\"").replace("\\\\","\\");
        return value.length()>140?value.substring(0,140):value;
    }
}
