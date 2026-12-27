package br.com.neoremote;

import android.app.*;
import android.os.*;
import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.nsd.*;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.net.*;
import java.security.cert.X509Certificate;
import java.util.*;
import java.util.concurrent.*;
import javax.net.ssl.SSLSocket;

public final class MainActivity extends Activity {
    private static final int BG=Color.rgb(16,25,35), PANEL=Color.rgb(25,39,52), KEY=Color.rgb(38,55,70), WHITE=Color.rgb(237,247,250), TEAL=Color.rgb(87,221,208), MUTED=Color.rgb(166,186,201);
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final ArrayList<Button> keyButtons=new ArrayList<>();
    private final List<String> discovered=new ArrayList<>();
    private final ArrayDeque<NsdServiceInfo> resolving=new ArrayDeque<>();
    private boolean resolveBusy, scanning, busy;
    private volatile boolean destroyed;
    private volatile RemoteProtocol session, pairing;
    private NsdManager nsd; private NsdManager.DiscoveryListener discovery;
    EditText ip; TextView status; private TextView diagnostics, indicator;private LinearLayout root,devices;
    private Button find, pair, connect, probe, disconnect;
    private android.content.SharedPreferences prefs;
    @Override public void onCreate(Bundle saved){super.onCreate(saved);prefs=getSharedPreferences("neo",MODE_PRIVATE);nsd=(NsdManager)getSystemService(NSD_SERVICE);build();setControls(false);setBusy(false);}
    private int dp(float p){return Math.round(p*getResources().getDisplayMetrics().density);}
    private GradientDrawable bg(int c,float radius){GradientDrawable d=new GradientDrawable();d.setColor(c);d.setCornerRadius(dp(radius));return d;}
    private TextView text(String s,int sp,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(sp);t.setTextColor(color);if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;}
    private LinearLayout vertical(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    private void gap(LinearLayout l,int h){View v=new View(this);l.addView(v,new LinearLayout.LayoutParams(1,dp(h)));}
    private void add(LinearLayout p,View child){p.addView(child,new LinearLayout.LayoutParams(-1,-2));}
    private LinearLayout panel(){LinearLayout l=vertical();l.setPadding(dp(16),dp(15),dp(16),dp(16));l.setBackground(bg(PANEL,20));add(root,l);return l;}
    private Button button(String s,boolean accent,Runnable action){Button b=new Button(this);b.setText(s);b.setTextSize(14);b.setAllCaps(false);b.setTextColor(accent?BG:WHITE);b.setBackgroundTintList(new ColorStateList(new int[][]{new int[]{-android.R.attr.state_enabled},new int[]{}},new int[]{Color.rgb(49,59,68),accent?TEAL:KEY}));b.setBackground(bg(accent?TEAL:KEY,13));b.setMinHeight(dp(48));b.setPadding(dp(8),dp(6),dp(8),dp(6));b.setOnClickListener(v->action.run());return b;}
    private void weighted(LinearLayout r,View v){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(52),1);p.setMargins(dp(3),dp(3),dp(3),dp(3));r.addView(v,p);}
    private Button key(String label,int code){Button b=button(label,false,()->sendKey(code));keyButtons.add(b);return b;}
    private void keyRow(LinearLayout p,String[] labels,int[] codes){LinearLayout r=row();for(int i=0;i<labels.length;i++){if(codes[i]<0){weighted(r,new View(this));}else weighted(r,key(labels[i],codes[i]));}add(p,r);}
    private void build(){ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(BG);root=vertical();root.setPadding(dp(16),dp(18),dp(16),dp(24));scroll.addView(root);setContentView(scroll);
        scroll.setOnApplyWindowInsetsListener((v,in)->{if(Build.VERSION.SDK_INT>=30){android.graphics.Insets bars=in.getInsets(android.view.WindowInsets.Type.systemBars());scroll.setPadding(0,bars.top,0,bars.bottom);}return in;});
        LinearLayout header=row();LinearLayout titles=vertical();titles.addView(text("Neo Remote",30,WHITE,true));titles.addView(text("Controle Wi‑Fi · NeoSanSung 43″",14,MUTED,false));header.addView(titles,new LinearLayout.LayoutParams(0,-2,1));indicator=text("● Offline",12,MUTED,true);header.addView(indicator);add(root,header);gap(root,18);Button networkScan=button("Escanear aparelhos da rede",true,()->{});networkScan.setOnClickListener(new ScanController(this,networkScan));add(root,networkScan);gap(root,12);
        LinearLayout net=panel();add(net,text("Conexão com a TV",19,WHITE,true));gap(net,5);status=text("Conecte o celular e a televisão à mesma rede Wi-Fi. Escaneie a rede ou informe o IP.",14,MUTED,false);add(net,status);gap(net,12);
        ip=new EditText(this);ip.setSingleLine(true);ip.setHint("IP da TV (ex.: 192.168.1.105)");ip.setTextColor(WHITE);ip.setHintTextColor(MUTED);ip.setInputType(android.text.InputType.TYPE_CLASS_PHONE);ip.setText(prefs.getString("last_ip",""));ip.setPadding(dp(12),dp(10),dp(12),dp(10));ip.setBackground(bg(BG,10));add(net,ip);gap(net,9);
        LinearLayout a=row();find=button("Buscar TV",false,this::discover);probe=button("Testar IP",false,this::testIp);weighted(a,find);weighted(a,probe);add(net,a);devices=vertical();add(net,devices);LinearLayout b=row();pair=button("Parear com código",true,this::startPair);connect=button("Conectar",false,this::startConnect);weighted(b,pair);weighted(b,connect);add(net,b);disconnect=button("Desconectar",false,this::disconnect);add(net,disconnect);diagnostics=text("",13,MUTED,false);gap(net,8);add(net,diagnostics);gap(root,16);
        LinearLayout remote=panel();LinearLayout head=row();TextView ttl=text("Controle",19,WHITE,true);head.addView(ttl,new LinearLayout.LayoutParams(0,-2,1));Button power=key("⏻ Energia",26);head.addView(power,new LinearLayout.LayoutParams(dp(115),dp(48)));add(remote,head);gap(remote,8);keyRow(remote,new String[]{"Entrada","Início","Voltar"},new int[]{178,3,4});gap(remote,8);
        keyRow(remote,new String[]{"","▲",""},new int[]{-1,19,-1});keyRow(remote,new String[]{"◀","OK","▶"},new int[]{21,23,22});keyRow(remote,new String[]{"","▼",""},new int[]{-1,20,-1});gap(remote,9);
        keyRow(remote,new String[]{"VOL +","Mudo","CH +"},new int[]{24,164,166});keyRow(remote,new String[]{"VOL −","Menu","CH −"},new int[]{25,82,167});keyRow(remote,new String[]{"⏪","Reprod./Pausa","⏩"},new int[]{89,85,90});gap(remote,13);add(remote,text("Teclado numérico",15,MUTED,true));keyRow(remote,new String[]{"1","2","3"},new int[]{8,9,10});keyRow(remote,new String[]{"4","5","6"},new int[]{11,12,13});keyRow(remote,new String[]{"7","8","9"},new int[]{14,15,16});keyRow(remote,new String[]{"","0","Info"},new int[]{-1,7,165});gap(root,12);TextView note=text("O serviço da TV pode não aceitar todos os botões. Ligar a TV em standby depende do fabricante.",12,MUTED,false);add(root,note);
    }
    private void setControls(boolean enabled){for(Button b:keyButtons)b.setEnabled(enabled);indicator.setText(enabled?"● Conectado":"● Offline");indicator.setTextColor(enabled?TEAL:MUTED);}
    private void setBusy(boolean value){busy=value;pair.setEnabled(!value);connect.setEnabled(!value);probe.setEnabled(!value);find.setEnabled(!value&&!scanning);disconnect.setEnabled(!value&&session!=null);}
    private void say(String message){status.setText(message);}
    private void ui(Runnable r){runOnUiThread(()->{if(!destroyed)r.run();});}
    private String getIp(){try{String value=LocalNetwork.validate(ip.getText().toString());prefs.edit().putString("last_ip",value).apply();((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(ip.getWindowToken(),0);return value;}catch(IllegalArgumentException e){say(e.getMessage());return null;}}
    private String error(Exception e){String m=e.getMessage();return m==null?e.getClass().getSimpleName():m;}
    private void testIp(){String host=getIp();if(host==null)return;setBusy(true);say("Testando os serviços da TV…");worker.execute(()->{boolean remote=LocalNetwork.probe(host,6466), pairPort=LocalNetwork.probe(host,6467), adb=LocalNetwork.probe(host,5555);ui(()->{diagnostics.setText("Controle 6466: "+(remote?"porta aberta":"não respondeu")+"\nPareamento 6467: "+(pairPort?"porta aberta":"não respondeu")+"\nADB clássico 5555: "+(adb?"porta aberta (apenas diagnóstico)":"não respondeu"));say(pairPort&&remote?"Portas compatíveis encontradas. Tente parear.":"Não foi possível confirmar o serviço de controle. Confira o IP, a rede e se a TV está ligada.");setBusy(false);});});}
    private void discover(){if(scanning)return;scanning=true;setBusy(false);find.setEnabled(false);discovered.clear();devices.removeAllViews();resolving.clear();say("Buscando o serviço Android TV Remote v2 na sua rede…");discovery=new NsdManager.DiscoveryListener(){public void onDiscoveryStarted(String t){}public void onDiscoveryStopped(String t){ui(()->finishDiscovery());}public void onStartDiscoveryFailed(String t,int e){ui(()->{say("A busca falhou ("+e+"). Digite o IP manualmente.");finishDiscovery();});}public void onStopDiscoveryFailed(String t,int e){ui(()->finishDiscovery());}public void onServiceLost(NsdServiceInfo n){}public void onServiceFound(NsdServiceInfo n){ui(()->{resolving.add(n);resolveNext();});}};try{nsd.discoverServices("_androidtvremote2._tcp.",NsdManager.PROTOCOL_DNS_SD,discovery);handler.postDelayed(()->{if(scanning&&discovery!=null){try{nsd.stopServiceDiscovery(discovery);}catch(Exception ignored){finishDiscovery();}}},10000);}catch(Exception e){say("Busca indisponível. Informe o IP manualmente.");finishDiscovery();}}
    private void finishDiscovery(){scanning=false;find.setEnabled(!busy);if(discovered.isEmpty())say("Nenhuma TV anunciou o serviço. Tente informar o IP manualmente.");else say("Selecione sua TV e toque em Parear com código.");}
    private void resolveNext(){if(resolveBusy||resolving.isEmpty()||destroyed)return;resolveBusy=true;try{nsd.resolveService(resolving.remove(),new NsdManager.ResolveListener(){public void onResolveFailed(NsdServiceInfo s,int code){ui(()->{resolveBusy=false;resolveNext();});}public void onServiceResolved(NsdServiceInfo s){ui(()->{resolveBusy=false;try{String value=LocalNetwork.validate(s.getHost().getHostAddress());if(!discovered.contains(value)){discovered.add(value);add(devices,button(s.getServiceName()+" · "+value,false,()->{ip.setText(value);say("TV selecionada. Toque em Parear com código.");}));say("Selecione a sua televisão.");}}catch(Exception ignored){}resolveNext();});}});}catch(Exception e){resolveBusy=false;resolveNext();}}
    private void closeSession(){RemoteProtocol old=session;session=null;if(old!=null)old.close();}
    private void startPair(){String host=getIp();if(host==null)return;closeSession();setControls(false);setBusy(true);say("Solicitando o código de pareamento à TV…");worker.execute(()->{RemoteProtocol p=null;try{TlsIdentity identity=new TlsIdentity();SSLSocket socket=identity.connect(host,6467,null);socket.setSoTimeout(60000);X509Certificate server=(X509Certificate)socket.getSession().getPeerCertificates()[0];p=new RemoteProtocol(socket);pairing=p;p.startPair();if(destroyed){p.close();return;}RemoteProtocol current=p;ui(()->codeDialog(host,identity,server,current));}catch(Exception e){if(p!=null)p.close();pairing=null;ui(()->{say("Não foi possível iniciar o pareamento: "+error(e));setBusy(false);});}});}
    private void codeDialog(String host,TlsIdentity identity,X509Certificate server,RemoteProtocol p){say("Confira o código mostrado na tela da televisão.");EditText code=new EditText(this);code.setSingleLine(true);code.setTextSize(22);code.setHint("Ex.: A1B2C3");code.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(6),new android.text.InputFilter.AllCaps()});new AlertDialog.Builder(this).setTitle("Parear com a sua TV").setMessage("Digite os 6 caracteres da tela da TV. Confirme que o aviso apareceu no aparelho correto.").setView(code).setNegativeButton("Cancelar",(d,w)->cancelPair(p)).setOnCancelListener(d->cancelPair(p)).setPositiveButton("Confirmar",(d,w)->{String pinCode=code.getText().toString().trim();worker.execute(()->{try{p.finishPair(identity.cert,server,pinCode);prefs.edit().putString("pin:"+host,TlsIdentity.fingerprint(server)).apply();p.close();pairing=null;ui(()->connectHost(host));}catch(Exception e){p.close();pairing=null;ui(()->{say("Pareamento não concluído: "+error(e)+". Tente novamente.");setBusy(false);});}});}).show();}
    private void cancelPair(RemoteProtocol p){p.close();pairing=null;setBusy(false);say("Pareamento cancelado.");}
    private void startConnect(){String host=getIp();if(host!=null)connectHost(host);}
    private void connectHost(String host){String pin=prefs.getString("pin:"+host,null);if(pin==null){say("Este IP ainda não foi pareado. Toque em Parear com código.");setBusy(false);return;}closeSession();setControls(false);setBusy(true);say("Conectando ao serviço de controle…");worker.execute(()->{try{TlsIdentity id=new TlsIdentity();SSLSocket s=id.connect(host,6466,pin);s.setSoTimeout(60000);RemoteProtocol p=new RemoteProtocol(s);if(destroyed){p.close();return;}session=p;Thread listener=new Thread(()->p.listen(new RemoteProtocol.Events(){public void ready(String model){ui(()->{if(session!=p)return;setControls(true);setBusy(false);say("Conectado a "+model+". Experimente os botões.");});}public void closed(String problem){ui(()->{if(session!=p)return;session=null;setBusy(false);setControls(false);say("Conexão encerrada: "+problem+". Reconecte com a TV ligada.");});}}),"neo-remote-listener");listener.setDaemon(true);listener.start();}catch(Exception e){ui(()->{say("Falha na conexão: "+error(e));setControls(false);setBusy(false);});}});}
    private void sendKey(int code){RemoteProtocol r=session;if(r==null||!r.isReady()){say("Conecte à TV primeiro.");return;}worker.execute(()->{try{r.press(code);}catch(Exception e){ui(()->{if(session==r){disconnect();say("Não foi possível enviar o comando: "+error(e));}});}});}
    private void disconnect(){closeSession();setControls(false);setBusy(false);say("Desconectado. Você pode reconectar quando a TV estiver ligada.");}
    @Override protected void onDestroy(){destroyed=true;if(scanning&&discovery!=null){try{nsd.stopServiceDiscovery(discovery);}catch(Exception ignored){}}handler.removeCallbacksAndMessages(null);closeSession();if(pairing!=null)pairing.close();worker.shutdownNow();super.onDestroy();}
}
