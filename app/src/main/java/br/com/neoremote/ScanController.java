package br.com.neoremote;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.net.DhcpInfo;
import android.net.wifi.WifiManager;
import android.view.View;
import android.widget.Button;
import java.net.*;
import java.util.Arrays;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;

final class ScanController implements View.OnClickListener, DialogInterface.OnClickListener, Runnable {
    final MainActivity activity;
    final Button button;
    String prefix;
    int start, end;
    ConcurrentLinkedQueue<String> results;
    AtomicInteger pending;
    String[] rows;

    ScanController(MainActivity activity, Button button) {
        this.activity = activity; this.button = button;
    }
    @Override public void onClick(View v) {
        WifiManager wifi = (WifiManager)activity.getApplicationContext().getSystemService("wifi");
        DhcpInfo dhcp = wifi == null ? null : wifi.getDhcpInfo();
        if (dhcp == null || dhcp.ipAddress == 0) {
            activity.status.setText("Conecte o celular ao Wi-Fi da TV antes de escanear.");
            return;
        }
        int address = dhcp.ipAddress;
        int a = address & 255, b = (address >>> 8) & 255, c = (address >>> 16) & 255;
        if (!(a == 10 || (a == 192 && b == 168) || (a == 172 && b >= 16 && b <= 31) || (a == 169 && b == 254))) {
            activity.status.setText("A busca automática exige uma rede IPv4 privada. Digite o IP manualmente.");
            return;
        }
        prefix = new StringBuilder().append(a).append(".").append(b).append(".").append(c).append(".").toString();
        int mask = (dhcp.netmask >>> 24) & 255;
        int network = (address >>> 24) & mask;
        start = network + 1;
        end = (network | (255 ^ mask)) - 1;
        if (start > end) {
            activity.status.setText("A rede não tem uma faixa IPv4 pesquisável. Use o IP manual.");
            return;
        }
        results = new ConcurrentLinkedQueue<>();
        pending = new AtomicInteger(32);
        button.setEnabled(false);
        activity.status.setText("Escaneando IPs locais. Aguarde até 30 segundos...");
        for (int i=0;i<32;i++) new Thread(new ScanWorker(this,i)).start();
    }

    void done() {
        if (pending.decrementAndGet() == 0) activity.runOnUiThread(this);
    }
    @Override public void run() {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        button.setEnabled(true);
        rows = results.toArray(new String[0]);
        Arrays.sort(rows);
        if (rows.length == 0) {
            activity.status.setText("Nenhum IP respondeu. Confira se a TV está ligada, na mesma rede, e se não há isolamento de clientes. Tente o IP manual.");
            return;
        }
        activity.status.setText("Selecione um IP. Possível TV não significa controle confirmado.");
        new AlertDialog.Builder(activity)
            .setTitle("Aparelhos encontrados")
            .setItems(rows, this)
            .setNegativeButton("Fechar", null)
            .show();
    }
    @Override public void onClick(DialogInterface dialog,int which) {
        String row=rows[which];
        String ip=row.substring(0,row.indexOf('\n'));
        activity.ip.setText(ip);
        activity.status.setText("IP selecionado. Toque em Testar IP e, se compatível, Parear com código.");
    }

    // 2: TCP aberto; 1: host respondeu recusando a conexão; 0: não confirmado.
    static int probe(String ip,int port) {
        Socket socket = new Socket();
        int result=0;
        try {
            socket.connect(new InetSocketAddress(ip,port),180);
            result=2;
        } catch(Exception ex) {
            String message=ex.getMessage();
            if(message!=null && (message.contains("ECONNREFUSED") || message.contains("refused"))) result=1;
        }
        try{socket.close();}catch(Exception ignored){}
        return result;
    }
    static boolean reachable(String ip) {
        try { return InetAddress.getByName(ip).isReachable(220); }
        catch(Exception e) { return false; }
    }
    static int classify(String ip) {
        int control=probe(ip,6466),pair=probe(ip,6467);
        if(control==2 && pair==2)return 3;
        if(control==2 || pair==2)return 2;
        int cast1=probe(ip,8008),cast2=probe(ip,8009);
        if(cast1==2 || cast2==2)return 1;
        if((control|pair|cast1|cast2)!=0)return 0;
        if(reachable(ip))return 0;
        if(probe(ip,80)!=0 || probe(ip,443)!=0 || probe(ip,445)!=0 || probe(ip,22)!=0)return 0;
        return -1;
    }
}
