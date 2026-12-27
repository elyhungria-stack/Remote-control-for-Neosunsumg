package br.com.neoremote;
final class ScanWorker implements Runnable {
    final ScanController controller; final int offset;
    ScanWorker(ScanController controller,int offset){this.controller=controller;this.offset=offset;}
    public void run(){
        try{
            for(int n=controller.start+offset;n<=controller.end;n+=32){
                String ip=controller.prefix+n;
                if(ip.equals(controller.ownIp))continue;
                controller.recordPorts(ip,ScanController.classify(ip));
            }
        }catch(Exception ignored){}finally{controller.done();}
    }
}
