package br.com.neoremote;
final class ScanWorker implements Runnable {
    final ScanController controller;
    final int offset;
    ScanWorker(ScanController controller,int offset) { this.controller=controller;this.offset=offset; }
    public void run() {
        try { for(int n=controller.start+offset;n<=controller.end;n+=32) {
            String ip=new StringBuilder().append(controller.prefix).append(n).toString();
            int type=ScanController.classify(ip);
            if(type<0)continue;
            String label=type==3?"Possível Android TV • controle e pareamento":type==2?"Possível Android TV • serviço parcial":type==1?"Possível TV / Cast • controle não confirmado":"Dispositivo de rede • IP respondeu";
            controller.results.add(new StringBuilder().append(ip).append("\n").append(label).toString());
        } } catch(Exception ignored) { } finally { controller.done(); }
    }
}
