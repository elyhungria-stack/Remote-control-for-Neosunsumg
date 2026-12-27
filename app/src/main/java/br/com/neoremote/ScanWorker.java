package br.com.neoremote;
final class ScanWorker implements Runnable{
 final ScanController controller; final int offset;
 ScanWorker(ScanController c,int n){controller=c;offset=n;}
 public void run(){
  try{
   for(int n=controller.start+offset;n<=controller.end;n+=32){
    String ip=controller.prefix+n;
    if(!controller.special(ip))try{controller.recordFingerprint(SmartTvFingerprint.inspect(ip));}catch(Exception ignored){}
   }
  }finally{controller.done();}
 }
}
