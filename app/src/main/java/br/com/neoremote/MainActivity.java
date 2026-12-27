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
    private volatile String rokuHost;
    private volatile ExtraRemote extra;
    private Spinner protocolPicker;
    private DlnaRemote.Endpoint discoveredDlna;
    private boolean discoveredAdb;
    private Button adbDirect;
    private static final String[] PROTOCOLS={"Automático (recomendado)","Android TV / Google TV","Roku","Samsung Tizen","LG webOS","Sony BRAVIA","Wisdom Share / Android ADB","DLNA (volume e mudo)"};
    private static final int AUTO=0,ANDROID=1,ROKU=2,SAMSUNG=3,LG=4,SONY=5,ADB=6,DLNA=7;
    private SmartTvFingerprint.Result lastFingerprint;
    private String discoveredIp="",discoveredText="";
    private Set<String> discoveredIds=new LinkedHashSet<>();
    private TextView savedSummary;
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
        LinearLayout header=row();LinearLayout titles=vertical();titles.addView(text("NeoRemote 1.5",30,WHITE,true));titles.addView(text("Smart TVs · Identificação por rede",14,MUTED,false));header.addView(titles,new LinearLayout.LayoutParams(0,-2,1));indicator=text("● Offline",12,MUTED,true);header.addView(indicator);add(root,header);gap(root,18);Button networkScan=button("Escanear aparelhos da rede",true,()->{});ScanController scanner=new ScanController(this,networkScan);networkScan.setOnClickListener(scanner);add(root,networkScan);gap(root,6);add(root,button("Identificar minha TV (modo guiado)",false,scanner::startGuided));gap(root,12);
        LinearLayout remembered=panel();add(remembered,text("Minha TV cadastrada",19,WHITE,true));gap(remembered,5);savedSummary=text("",14,MUTED,false);add(remembered,savedSummary);refreshSaved();gap(remembered,8);add(remembered,button("Cadastrar IP selecionado",false,this::saveTv));gap(remembered,5);add(remembered,button("Localizar TV cadastrada",true,scanner::findSaved));gap(remembered,5);LinearLayout tools=row();weighted(tools,button("Histórico",false,this::showHistory));weighted(tools,button("Abrir roteador",false,this::openRouter));add(remembered,tools);gap(root,12);
        LinearLayout net=panel();add(net,text("Conexão com a TV",19,WHITE,true));gap(net,5);status=text("Conecte o celular e a televisão à mesma rede Wi-Fi. Escaneie a rede ou informe o IP.",14,MUTED,false);add(net,status);gap(net,12);
        ip=new EditText(this);ip.setSingleLine(true);ip.setHint("IP da TV (ex.: 192.168.1.105)");ip.setTextColor(WHITE);ip.setHintTextColor(MUTED);ip.setInputType(android.text.InputType.TYPE_CLASS_PHONE);ip.setText(prefs.getString("last_ip",""));ip.setPadding(dp(12),dp(10),dp(12),dp(10));ip.setBackground(bg(BG,10));add(net,ip);gap(net,9);
        add(net,text("Tipo de conexão",13,MUTED,true));
        protocolPicker=new Spinner(this);ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,PROTOCOLS);adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);protocolPicker.setAdapter(adapter);protocolPicker.setBackground(bg(KEY,10));protocolPicker.setPadding(dp(10),dp(8),dp(10),dp(8));add(net,protocolPicker);gap(net,7);
        adbDirect=button("Conectar Wisdom Share (ADB)",true,()->{String host=getIp();if(host==null||busy)return;protocolPicker.setSelection(ADB);routeExtra(host,fingerprintFor(host),ADB);});add(net,adbDirect);gap(net,9);
        LinearLayout a=row();find=button("Buscar TV",false,()->scanner.onClick(null));probe=button("Testar IP",false,this::testIp);weighted(a,find);weighted(a,probe);add(net,a);devices=vertical();add(net,devices);LinearLayout b=row();pair=button("Autorizar / parear",true,this::startPair);connect=button("Conectar",false,this::startConnect);weighted(b,pair);weighted(b,connect);add(net,b);disconnect=button("Desconectar",false,this::disconnect);add(net,disconnect);diagnostics=text("",13,MUTED,false);gap(net,8);add(net,diagnostics);gap(net,6);add(net,button("Copiar diagnóstico",false,()->{android.content.ClipboardManager cm=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);cm.setPrimaryClip(ClipData.newPlainText("Diagnóstico NeoRemote",status.getText()+"\n"+diagnostics.getText()));Toast.makeText(this,"Diagnóstico copiado",Toast.LENGTH_SHORT).show();}));gap(root,16);
        LinearLayout remote=panel();LinearLayout head=row();TextView ttl=text("Controle",19,WHITE,true);head.addView(ttl,new LinearLayout.LayoutParams(0,-2,1));Button power=key("⏻ Energia",26);head.addView(power,new LinearLayout.LayoutParams(dp(115),dp(48)));add(remote,head);gap(remote,8);keyRow(remote,new String[]{"Entrada","Início","Voltar"},new int[]{178,3,4});gap(remote,8);
        keyRow(remote,new String[]{"","▲",""},new int[]{-1,19,-1});keyRow(remote,new String[]{"◀","OK","▶"},new int[]{21,23,22});keyRow(remote,new String[]{"","▼",""},new int[]{-1,20,-1});gap(remote,9);
        keyRow(remote,new String[]{"VOL +","Mudo","CH +"},new int[]{24,164,166});keyRow(remote,new String[]{"VOL −","Menu","CH −"},new int[]{25,82,167});keyRow(remote,new String[]{"⏪","Reprod./Pausa","⏩"},new int[]{89,85,90});gap(remote,13);add(remote,text("Teclado numérico",15,MUTED,true));keyRow(remote,new String[]{"1","2","3"},new int[]{8,9,10});keyRow(remote,new String[]{"4","5","6"},new int[]{11,12,13});keyRow(remote,new String[]{"7","8","9"},new int[]{14,15,16});keyRow(remote,new String[]{"","0","Info"},new int[]{-1,7,165});gap(root,12);TextView note=text("O serviço da TV pode não aceitar todos os botões. Ligar a TV em standby depende do fabricante.",12,MUTED,false);add(root,note);
    }
    private void setControls(boolean enabled){for(Button b:keyButtons){b.setEnabled(true);b.setAlpha(enabled?1f:.78f);}indicator.setText(enabled?"● Conectado":"● Offline");indicator.setTextColor(enabled?TEAL:MUTED);}
    private void setBusy(boolean value){busy=value;pair.setEnabled(!value);connect.setEnabled(!value);probe.setEnabled(!value);find.setEnabled(!value&&!scanning);disconnect.setEnabled(!value&&(session!=null||rokuHost!=null||extra!=null));protocolPicker.setEnabled(!value);adbDirect.setEnabled(!value);}
    private void say(String message){status.setText(message);}
    private void ui(Runnable r){runOnUiThread(()->{if(!destroyed)r.run();});}
    private String getIp(){try{String value=LocalNetwork.validate(ip.getText().toString());
        android.net.wifi.WifiManager wifi=(android.net.wifi.WifiManager)getApplicationContext().getSystemService(WIFI_SERVICE);
        android.net.DhcpInfo info=wifi==null?null:wifi.getDhcpInfo();
        if(info!=null){if(value.equals(ScanController.formatIp(info.ipAddress))){say("Esse IP pertence ao próprio celular. Use Identificar minha TV.");return null;}if(value.equals(ScanController.formatIp(info.gateway))){say("Esse IP é o roteador, não a televisão.");return null;}}
        prefs.edit().putString("last_ip",value).apply();((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(ip.getWindowToken(),0);return value;
        }catch(Exception e){say(e.getMessage()==null?"IP inválido.":e.getMessage());return null;}}
    void selectDiscovered(String host,String details,DlnaRemote.Endpoint dlna,boolean adbSeen,Set<String> ids){discoveredIds=DeviceIdentity.clean(ids);discoveredIp=host;discoveredText=details;discoveredDlna=dlna;discoveredAdb=adbSeen;protocolPicker.setSelection(adbSeen?ADB:AUTO);ip.setText(host);testIp();}

    String savedIp(){return prefs.getString("saved_ip","");}
    Set<String> savedIds(){return DeviceIdentity.clean(Arrays.asList(prefs.getString("saved_ids","").split("\\n")));}
    private void refreshSaved(){if(savedSummary==null)return;String address=savedIp();Set<String> ids=savedIds();
        savedSummary.setText(address.isEmpty()?"Nenhuma TV cadastrada. Identifique sua TV e selecione o aparelho na lista.":prefs.getString("saved_name","Minha TV")+" · "+address+"\n"+(ids.isEmpty()?"IP lembrado; identidade não confirmada.":"Identificador guardado. Confira antes de conectar.\n"+DeviceIdentity.display(ids)));
    }
    void updateSavedIp(String address){if(!savedIp().isEmpty()&&!savedIds().isEmpty()){prefs.edit().putString("saved_ip",address).apply();refreshSaved();}}
    private void saveTv(){
        String host=getIp();if(host==null||busy)return;
        Set<String> ids=new LinkedHashSet<>();if(host.equals(discoveredIp))ids.addAll(discoveredIds);
        SmartTvFingerprint.Result f=fingerprintFor(host);if(f!=null)ids.addAll(f.ids);
        LinearLayout fields=vertical();fields.setPadding(dp(20),dp(8),dp(20),dp(4));
        EditText name=new EditText(this);name.setSingleLine(true);name.setHint("Apelido da TV");name.setText(prefs.getString("saved_name","Minha NeoSanSung"));add(fields,name);
        EditText mac=new EditText(this);mac.setSingleLine(true);mac.setHint("MAC do roteador (opcional)");add(fields,mac);
        new AlertDialog.Builder(this).setTitle("Cadastrar minha TV").setMessage("Confirme que "+host+" é a sua televisão, não outro aparelho. "+(ids.isEmpty()?"Nenhum identificador foi anunciado. Se souber, digite o MAC da TV mostrado pelo roteador; sem ele, só poderemos lembrar o IP.":"Identificadores encontrados:\n"+DeviceIdentity.display(ids))).setView(fields)
            .setNegativeButton("Cancelar",null).setPositiveButton("Cadastrar",(d,w)->{
                String raw=mac.getText().toString().trim(),key=DeviceIdentity.macId(raw);if(!raw.isEmpty()&&key.isEmpty()){say("MAC inválido. Confira o endereço de 12 dígitos hexadecimais e tente cadastrar novamente.");return;}
                if(!key.isEmpty())ids.add(key);
                String n=name.getText().toString().replaceAll("[\\p{Cntrl}]"," ").trim();if(n.isEmpty())n="Minha TV";if(n.length()>80)n=n.substring(0,80);
                prefs.edit().putString("saved_name",n).putString("saved_ip",host).putString("saved_ids",String.join("\n",DeviceIdentity.clean(ids))).apply();refreshSaved();
                say(ids.isEmpty()?"IP salvo. Sem identificador anunciado, a TV não poderá ser reconhecida automaticamente se o IP mudar.":"TV cadastrada. Use Localizar TV cadastrada para procurar o mesmo identificador.");
            }).show();
    }
    void recordHistory(List<ScanController.Device> rows){
        String now=new java.text.SimpleDateFormat("dd/MM HH:mm:ss",Locale.getDefault()).format(new Date());
        List<String> entries=new ArrayList<>();
        for(ScanController.Device d:rows){String id=DeviceIdentity.display(d.ids).replace("\n"," · ");String n=d.name.isEmpty()?d.kind:d.name+" · "+d.kind;entries.add(now+" | "+d.ip+" | "+n.replaceAll("[\\p{Cntrl}]"," ")+(id.isEmpty()?"":" | "+id));}
        String existing=prefs.getString("scan_history","");if(!existing.isEmpty())entries.addAll(Arrays.asList(existing.split("\\n")));
        prefs.edit().putString("scan_history",String.join("\n",entries.subList(0,Math.min(120,entries.size())))).apply();
    }
    private void showHistory(){
        String h=prefs.getString("scan_history","");new AlertDialog.Builder(this).setTitle("Histórico das buscas")
            .setMessage(h.isEmpty()?"Nenhuma busca registrada.":h.replace(" | "," · ")).setNegativeButton("Fechar",null)
            .setNeutralButton("Limpar",(d,w)->prefs.edit().remove("scan_history").apply()).show();
    }
    private void openRouter(){
        android.net.wifi.WifiManager wifi=(android.net.wifi.WifiManager)getApplicationContext().getSystemService(WIFI_SERVICE);android.net.DhcpInfo info=wifi==null?null:wifi.getDhcpInfo();
        try{String host=LocalNetwork.validate(info==null?"":ScanController.formatIp(info.gateway));
            new AlertDialog.Builder(this).setTitle("Painel do roteador").setMessage("Abra "+host+" e procure Dispositivos conectados ou Clientes DHCP. Compare os aparelhos com a TV desligada e ligada. Se encontrar o MAC da TV, cadastre-o. Uma reserva DHCP pode manter o IP fixo. O app não solicita nem guarda a senha do roteador.")
                .setNegativeButton("Cancelar",null).setPositiveButton("Abrir painel",(d,w)->{try{startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse("http://"+host)));}catch(Exception e){say("Abra http://"+host+" no navegador.");}}).show();
        }catch(Exception e){say("Roteador não encontrado. Conecte-se ao Wi-Fi.");}
    }

    private String error(Exception e){String m=e.getMessage();return m==null?e.getClass().getSimpleName():m;}
    void testIp(){
        if(busy){Toast.makeText(this,"Aguarde a operação atual.",Toast.LENGTH_SHORT).show();return;}
        String host=getIp();if(host==null)return;closeSession();setControls(false);setBusy(true);
        say("Identificando os serviços de "+host+"…");
        final String announced=host.equals(discoveredIp)?discoveredText:"";
        worker.execute(()->{try{
            SmartTvFingerprint.Result f=SmartTvFingerprint.inspectFocused(host);
            ui(()->{lastFingerprint=f;
                diagnostics.setText((announced.isEmpty()?"":"Observação da busca anterior:\n"+announced+"\n\n")+ "Teste atual:\n"+f.diagnostic()+(dlnaFor(host)!=null?"\nDLNA RenderingControl anunciado (volume/mudo)":""));
                pair.setText("Autorizar / parear");
                int suggested=autoProtocol(host,f);
                boolean adbHint=f.open.contains(5555)||(host.equals(discoveredIp)&&discoveredAdb);
                String message;
                if(adbHint&&(suggested==AUTO||suggested==ADB)){
                    if(protocolPicker.getSelectedItemPosition()==AUTO)protocolPicker.setSelection(ADB);
                    message=f.open.contains(5555)?"Porta 5555 encontrada. Toque em Conectar Wisdom Share (ADB) para confirmar o protocolo.":"A busca anterior viu a porta 5555, mas o teste atual não confirmou. Você ainda pode tentar Conectar Wisdom Share (ADB).";
                }else if(suggested>0)message="Protocolo sugerido: "+PROTOCOLS[suggested]+". Toque em Autorizar / parear ou Conectar.";
                else message=f.reachable?"Aparelho localizado, sem protocolo confirmado. Se for sua Wisdom Share, teste a conexão ADB direta.":"IP não respondeu. Confira a TV ligada e no mesmo Wi-Fi. Se este for o endereço correto, ainda pode testar ADB diretamente.";
                say(message);setBusy(false);
            });
        }catch(Exception e){ui(()->{say("Não foi possível testar este IP: "+error(e));setBusy(false);});}});
    }
    private SmartTvFingerprint.Result fingerprintFor(String host){return lastFingerprint!=null&&host.equals(lastFingerprint.ip)?lastFingerprint:null;}

    private void discover(){if(scanning)return;scanning=true;setBusy(false);find.setEnabled(false);discovered.clear();devices.removeAllViews();resolving.clear();say("Buscando o serviço Android TV Remote v2 na sua rede…");discovery=new NsdManager.DiscoveryListener(){public void onDiscoveryStarted(String t){}public void onDiscoveryStopped(String t){ui(()->finishDiscovery());}public void onStartDiscoveryFailed(String t,int e){ui(()->{say("A busca falhou ("+e+"). Digite o IP manualmente.");finishDiscovery();});}public void onStopDiscoveryFailed(String t,int e){ui(()->finishDiscovery());}public void onServiceLost(NsdServiceInfo n){}public void onServiceFound(NsdServiceInfo n){ui(()->{resolving.add(n);resolveNext();});}};try{nsd.discoverServices("_androidtvremote2._tcp.",NsdManager.PROTOCOL_DNS_SD,discovery);handler.postDelayed(()->{if(scanning&&discovery!=null){try{nsd.stopServiceDiscovery(discovery);}catch(Exception ignored){finishDiscovery();}}},10000);}catch(Exception e){say("Busca indisponível. Informe o IP manualmente.");finishDiscovery();}}
    private void finishDiscovery(){scanning=false;find.setEnabled(!busy);if(discovered.isEmpty())say("Nenhuma TV anunciou o serviço. Tente informar o IP manualmente.");else say("Selecione sua TV e toque em Parear com código.");}
    private void resolveNext(){if(resolveBusy||resolving.isEmpty()||destroyed)return;resolveBusy=true;try{nsd.resolveService(resolving.remove(),new NsdManager.ResolveListener(){public void onResolveFailed(NsdServiceInfo s,int code){ui(()->{resolveBusy=false;resolveNext();});}public void onServiceResolved(NsdServiceInfo s){ui(()->{resolveBusy=false;try{String value=LocalNetwork.validate(s.getHost().getHostAddress());if(!discovered.contains(value)){discovered.add(value);add(devices,button(s.getServiceName()+" · "+value,false,()->{ip.setText(value);say("TV selecionada. Toque em Parear com código.");}));say("Selecione a sua televisão.");}}catch(Exception ignored){}resolveNext();});}});}catch(Exception e){resolveBusy=false;resolveNext();}}
    private void closeSession(){rokuHost=null;ExtraRemote e=extra;extra=null;if(e!=null)e.close();RemoteProtocol old=session;session=null;if(old!=null)old.close();}
    private void startPair(){String host=getIp();if(host==null||busy)return;SmartTvFingerprint.Result f=fingerprintFor(host);
        if(protocolPicker.getSelectedItemPosition()==ADB){routeExtra(host,f,ADB);return;}if(f==null){testIp();return;}int protocol=chosenProtocol(host,f);
        if(protocol!=ANDROID){routeExtra(host,f,protocol);return;}
        if(!f.androidReady){say("Serviço Android TV Remote v2 não confirmado neste IP. Se for Wisdom Share, verifique o modo ADB ou DLNA.");return;}closeSession();setControls(false);setBusy(true);say("Solicitando o código de pareamento à TV…");worker.execute(()->{RemoteProtocol p=null;try{TlsIdentity identity=new TlsIdentity();SSLSocket socket=identity.connect(host,6467,null);socket.setSoTimeout(60000);X509Certificate server=(X509Certificate)socket.getSession().getPeerCertificates()[0];p=new RemoteProtocol(socket);pairing=p;p.startPair();if(destroyed){p.close();return;}RemoteProtocol current=p;ui(()->codeDialog(host,identity,server,current));}catch(Exception e){if(p!=null)p.close();pairing=null;ui(()->{say("Não foi possível iniciar o pareamento. A TV recusou ou não respondeu ao serviço Android TV. Verifique o IP e o diagnóstico.");setBusy(false);});}});}
    private void codeDialog(String host,TlsIdentity identity,X509Certificate server,RemoteProtocol p){say("Confira o código mostrado na tela da televisão.");EditText code=new EditText(this);code.setSingleLine(true);code.setTextSize(22);code.setHint("Ex.: A1B2C3");code.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(6),new android.text.InputFilter.AllCaps()});new AlertDialog.Builder(this).setTitle("Parear com a sua TV").setMessage("Digite os 6 caracteres da tela da TV. Confirme que o aviso apareceu no aparelho correto.").setView(code).setNegativeButton("Cancelar",(d,w)->cancelPair(p)).setOnCancelListener(d->cancelPair(p)).setPositiveButton("Confirmar",(d,w)->{String pinCode=code.getText().toString().trim();worker.execute(()->{try{p.finishPair(identity.cert,server,pinCode);prefs.edit().putString("pin:"+host,TlsIdentity.fingerprint(server)).apply();p.close();pairing=null;ui(()->connectHost(host));}catch(Exception e){p.close();pairing=null;ui(()->{say("Pareamento não concluído: "+error(e)+". Tente novamente.");setBusy(false);});}});}).show();}
    private void cancelPair(RemoteProtocol p){p.close();pairing=null;setBusy(false);say("Pareamento cancelado.");}
    private DlnaRemote.Endpoint dlnaFor(String host){return host.equals(discoveredIp)?discoveredDlna:null;}
    private int autoProtocol(String host,SmartTvFingerprint.Result f){
        if(f.rokuConfirmed)return ROKU;if(f.androidReady)return ANDROID;
        String clue=(f.kind+" "+(host.equals(discoveredIp)?discoveredText:"")).toLowerCase(Locale.ROOT);
        if(clue.contains("samsung")&&(f.open.contains(8001)||f.open.contains(8002)))return SAMSUNG;
        if(clue.contains("webos")&&(f.open.contains(3000)||f.open.contains(3001)))return LG;
        if(clue.contains("bravia")&&f.open.contains(80))return SONY;
        if(dlnaFor(host)!=null)return DLNA;
        if(f.open.contains(5555)||(host.equals(discoveredIp)&&discoveredAdb))return ADB;
        return AUTO;
    }
    private int chosenProtocol(String host,SmartTvFingerprint.Result f){int selected=protocolPicker.getSelectedItemPosition();return selected==AUTO?autoProtocol(host,f):selected;}
    private void startConnect(){String host=getIp();if(host==null||busy)return;SmartTvFingerprint.Result f=fingerprintFor(host);
        if(protocolPicker.getSelectedItemPosition()==ADB){routeExtra(host,f,ADB);return;}if(f==null){testIp();return;}int protocol=chosenProtocol(host,f);
        if(protocol==ANDROID){if(!f.androidReady){say("Serviço Android TV não confirmado.");return;}connectHost(host);}
        else routeExtra(host,f,protocol);
    }
    private void routeExtra(String host,SmartTvFingerprint.Result f,int protocol){
        if(protocol==ROKU){if(f!=null&&f.rokuConfirmed){connectRoku(host);}else say("Roku ECP não confirmado neste endereço.");return;}
        if(protocol==AUTO){say("Nenhum protocolo conhecido confirmado. Selecione manualmente o sistema da TV. Wisdom Share: confira ADB e DLNA no diagnóstico.");return;}
        if(protocol==ADB){
            new AlertDialog.Builder(this).setTitle("Wisdom Share / Android ADB").setMessage("Confirme que "+host+" pertence à sua televisão. O app tentará chegar ao serviço ADB já existente mesmo quando o teste de porta não confirmar. Se a TV pedir autorização, aceite nela. Não ativamos depuração nem contornamos a autorização.").setNegativeButton("Cancelar",null).setPositiveButton("Autorizar e conectar",(d,w)->openExtra(host,f,ADB,"")).show();return;
        }
        if(protocol==SONY){
            EditText psk=new EditText(this);psk.setSingleLine(true);psk.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);psk.setHint("Chave PSK definida na TV (se houver)");
            new AlertDialog.Builder(this).setTitle("Sony BRAVIA · Controle IP").setMessage("Ative Controle IP nas configurações da TV e informe a chave pré-compartilhada (PSK), se configurada. A chave permanece apenas nesta sessão.").setView(psk).setNegativeButton("Cancelar",null).setPositiveButton("Conectar",(d,w)->openExtra(host,f,SONY,psk.getText().toString())).show();return;
        }
        if(protocol==DLNA&&dlnaFor(host)==null){say("Nenhum serviço DLNA de volume anunciado. Escaneie a rede e selecione o aparelho.");return;}
        if(protocol==LG&&!f.open.contains(3000)&&!f.open.contains(3001)){say("Portas webOS não responderam.");return;}
        if(protocol==SAMSUNG&&!f.open.contains(8001)&&!f.open.contains(8002)){say("Portas Samsung não responderam.");return;}
        openExtra(host,f,protocol,"");
    }
    private java.security.KeyPair adbIdentity()throws Exception{
        String privateKey=prefs.getString("adb_private",""),publicKey=prefs.getString("adb_public","");
        if(!privateKey.isEmpty()&&!publicKey.isEmpty()){
            java.security.KeyFactory factory=java.security.KeyFactory.getInstance("RSA");
            return new java.security.KeyPair(factory.generatePublic(new java.security.spec.X509EncodedKeySpec(java.util.Base64.getDecoder().decode(publicKey))),factory.generatePrivate(new java.security.spec.PKCS8EncodedKeySpec(java.util.Base64.getDecoder().decode(privateKey))));
        }
        java.security.KeyPairGenerator generator=java.security.KeyPairGenerator.getInstance("RSA");generator.initialize(2048);java.security.KeyPair pair=generator.generateKeyPair();
        prefs.edit().putString("adb_private",java.util.Base64.getEncoder().encodeToString(pair.getPrivate().getEncoded())).putString("adb_public",java.util.Base64.getEncoder().encodeToString(pair.getPublic().getEncoded())).apply();return pair;
    }
    private void openExtra(String host,SmartTvFingerprint.Result f,int protocol,String secret){
        closeSession();setControls(false);setBusy(true);say(protocol==ADB?"Tentando conexão direta na porta 5555. Aguardando resposta da TV e eventual autorização…":"Conectando via "+PROTOCOLS[protocol]+". Confirme a autorização na TV se solicitada (até 40 segundos).");
        final String pref="tv:"+protocol+":"+host,token=prefs.getString(pref+":token",""),pin=prefs.getString(pref+":cert","");
        final DlnaRemote.Endpoint dlna=dlnaFor(host);
        worker.execute(()->{
            try{
                ExtraRemote r;
                if(protocol==ADB)r=new AdbRemote(host,adbIdentity(),msg->ui(()->say(msg)));
                else if(protocol==DLNA)r=new DlnaRemote(dlna);
                else if(protocol==SONY)r=new SonyRemote(host,secret);
                else if(protocol==SAMSUNG){SamsungRemote v=new SamsungRemote(host,f.open.contains(8002),pin,token);r=v;prefs.edit().putString(pref+":token",v.token).apply();}
                else if(protocol==LG){LgRemote v=new LgRemote(host,f.open.contains(3001),pin,token);r=v;prefs.edit().putString(pref+":token",v.token).apply();}
                else throw new IllegalArgumentException("Protocolo não disponível.");
                if(destroyed){r.close();return;}
                ui(()->{extra=r;if(r instanceof AdbRemote){AdbRemote a=(AdbRemote)r;diagnostics.append("\n\nADB confirmado: "+a.deviceLabel());}setControls(true);setBusy(false);say("Conectado via "+r.label()+". "+(protocol==DLNA?"Apenas volume e mudo estão disponíveis.":"Experimente os botões; nem todas as teclas são aceitas pelo modelo."));});
            }catch(LanWebSocket.CertificateApproval e){
                ui(()->{setBusy(false);new AlertDialog.Builder(this).setTitle("Confirmar certificado da TV").setMessage("O IP "+host+" apresentou um certificado local"+(pin.isEmpty()?"":" diferente do anterior")+". Confirme que este é o endereço da sua TV. Somente então os comandos e dados de pareamento serão enviados.\nSHA-256: "+e.fingerprint).setNegativeButton("Cancelar",null).setPositiveButton("Confiar nesta TV",(d,w)->{prefs.edit().putString(pref+":cert",e.fingerprint).remove(pref+":token").apply();openExtra(host,f,protocol,secret);}).show();});
            }catch(Exception e){ui(()->{setBusy(false);setControls(false);String failure="Não foi possível conectar via "+PROTOCOLS[protocol]+": "+error(e);say(failure);if(protocol==ADB)diagnostics.append("\n\nTentativa direta ADB em "+host+": "+error(e));});}
        });
    }
    private void connectRoku(String host){closeSession();setControls(false);setBusy(true);say("Verificando Roku ECP…");worker.execute(()->{try{String name=RokuRemote.readName(host);ui(()->{rokuHost=host;setControls(true);setBusy(false);say("Roku encontrado: "+name+". Teste os botões; a TV precisa permitir controle por dispositivos móveis.");});}catch(Exception e){ui(()->{setBusy(false);say("Falha Roku: "+error(e));});}});}
    private void connectHost(String host){String pin=prefs.getString("pin:"+host,null);if(pin==null){say("Este IP ainda não foi pareado. Toque em Parear com código.");setBusy(false);return;}closeSession();setControls(false);setBusy(true);say("Conectando ao serviço de controle…");worker.execute(()->{try{TlsIdentity id=new TlsIdentity();SSLSocket s=id.connect(host,6466,pin);s.setSoTimeout(60000);RemoteProtocol p=new RemoteProtocol(s);if(destroyed){p.close();return;}session=p;Thread listener=new Thread(()->p.listen(new RemoteProtocol.Events(){public void ready(String model){ui(()->{if(session!=p)return;setControls(true);setBusy(false);say("Conectado a "+model+". Experimente os botões.");});}public void closed(String problem){ui(()->{if(session!=p)return;session=null;setBusy(false);setControls(false);say("Conexão encerrada: "+problem+". Reconecte com a TV ligada.");});}}),"neo-remote-listener");listener.setDaemon(true);listener.start();}catch(Exception e){ui(()->{say("Falha na conexão: "+error(e));setControls(false);setBusy(false);});}});}
    private void sendKey(int code){ExtraRemote adapter=extra;
        if(adapter!=null){if(!adapter.supports(code)){Toast.makeText(this,"Tecla não disponível neste protocolo.",Toast.LENGTH_SHORT).show();return;}worker.execute(()->{if(extra!=adapter)return;try{adapter.press(code);ui(()->say(adapter.label()+": comando transmitido."));}catch(Exception e){ui(()->{if(extra==adapter)say("Comando não concluído: "+error(e));});}});return;}
        String host=rokuHost;if(host!=null){if(RokuRemote.key(code)==null){Toast.makeText(this,"Tecla indisponível para Roku.",Toast.LENGTH_SHORT).show();return;}worker.execute(()->{if(!host.equals(rokuHost))return;try{RokuRemote.press(host,code);ui(()->say("Roku: comando enviado."));}catch(Exception e){ui(()->say("Roku: "+error(e)));}});return;}RemoteProtocol r=session;if(r==null||!r.isReady()){say("Controle aguardando conexão. Selecione a TV, teste o IP e faça o pareamento.");Toast.makeText(this,"Conecte e pareie a TV antes de enviar comandos.",Toast.LENGTH_LONG).show();return;}worker.execute(()->{try{r.press(code);}catch(Exception e){ui(()->{if(session==r){disconnect();say("Não foi possível enviar o comando: "+error(e));}});}});}
    private void disconnect(){closeSession();setControls(false);setBusy(false);say("Desconectado. Você pode reconectar quando a TV estiver ligada.");}
    @Override protected void onDestroy(){destroyed=true;if(scanning&&discovery!=null){try{nsd.stopServiceDiscovery(discovery);}catch(Exception ignored){}}handler.removeCallbacksAndMessages(null);closeSession();if(pairing!=null)pairing.close();worker.shutdownNow();super.onDestroy();}
}


