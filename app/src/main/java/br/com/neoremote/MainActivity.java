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
    private Button adbDirect, btConnect, btDisconnect;
    private BtHidController bluetooth;
    private TextView btStatus, touchpad, inputGuide, navLabel;
    private static final int NAV_CURSOR=0,NAV_CONSUMER=1,NAV_KEYBOARD=2;
    private static final String[] PROTOCOLS={"Automático (recomendado)","Android TV / Google TV","Roku","Samsung Tizen","LG webOS","Sony BRAVIA","Wisdom Share / Android ADB","DLNA (volume e mudo)","CVTE / Bytello (experimental)","CloudWalker (experimental)"};
    private static final int AUTO=0,ANDROID=1,ROKU=2,SAMSUNG=3,LG=4,SONY=5,ADB=6,DLNA=7,CVTE=8,CLOUD=9;
    private SmartTvFingerprint.Result lastFingerprint;
    private String discoveredIp="",discoveredText="";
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
    private Button remoteAction(String label,int color,int size,int minHeight,Runnable action){
        Button b=new Button(this);b.setAllCaps(false);b.setText(label);b.setTextSize(size);b.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        b.setTextColor(color==0xffEAB308?0xff111827:WHITE);b.setGravity(Gravity.CENTER);b.setMinHeight(dp(minHeight));
        b.setPadding(dp(4),dp(8),dp(4),dp(8));b.setBackgroundTintList(null);
        b.setBackground(new android.graphics.drawable.RippleDrawable(ColorStateList.valueOf(0x33FFFFFF),bg(color,16),null));
        b.setOnClickListener(v->{v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);action.run();});keyButtons.add(b);return b;
    }
    private Button remoteKey(String label,int code,int color,int size,int height){
        Button b=remoteAction(label,color,size,height,()->sendKey(code));
        if(code==25)b.setContentDescription("Diminuir volume");else if(code==24)b.setContentDescription("Aumentar volume");
        else if(code==19)b.setContentDescription("Cima");else if(code==20)b.setContentDescription("Baixo");else if(code==21)b.setContentDescription("Esquerda");else if(code==22)b.setContentDescription("Direita");
        else if(code>=183&&code<=186)b.setContentDescription(new String[]{"A vermelho","B verde","C amarelo","D azul"}[code-183]);
        return b;
    }
    private void remoteWeight(LinearLayout r,View v){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.setMargins(dp(3),dp(3),dp(3),dp(3));r.addView(v,p);}
    private void pointerClick(){if(bluetooth!=null&&bluetooth.isReady())bluetooth.click();else Toast.makeText(this,"Conecte por Bluetooth para clicar.",Toast.LENGTH_SHORT).show();}
    private void updateNavLabel(){
        int mode=prefs.getInt("nav_mode",NAV_CURSOR);
        navLabel.setText(mode==NAV_CURSOR?"Setas: mover cursor · OK: clicar":mode==NAV_CONSUMER?"Setas: navegação de menu (teste)":"Setas: teclado (modo 1.7)");
    }
    private void navigationOptions(){
        String[] modes={"Mover cursor e clicar (recomendado)","Navegação de menu (teste Bluetooth HID)","Setas e Enter do teclado (modo 1.7)"};
        new AlertDialog.Builder(this).setTitle("Modo de navegação").setSingleChoiceItems(modes,prefs.getInt("nav_mode",NAV_CURSOR),(d,w)->{prefs.edit().putInt("nav_mode",w).apply();updateNavLabel();d.dismiss();}).setNegativeButton("Cancelar",null).show();
    }
    private void homeOptions(){
        String[] modes={"Atalho de teclado Meta + Enter (teste)","HOME HID do modo 1.7"};
        new AlertDialog.Builder(this).setTitle("Escolher comando HOME").setSingleChoiceItems(modes,prefs.getInt("home_mode",0),(d,w)->{prefs.edit().putInt("home_mode",w).apply();d.dismiss();}).setNegativeButton("Cancelar",null).show();
    }
    private void backOptions(){
        String[] modes={"Clique direito do mouse (teste)","Escape do teclado (teste)","Sair de menu HID (teste)","Voltar do modo 1.7"};
        new AlertDialog.Builder(this).setTitle("Escolher comando Voltar").setSingleChoiceItems(modes,prefs.getInt("back_mode",0),(d,w)->{prefs.edit().putInt("back_mode",w).apply();d.dismiss();}).setNegativeButton("Cancelar",null).show();
    }
    private void showInputs(){
        final LinearLayout choices=vertical();choices.setPadding(dp(14),dp(6),dp(14),dp(6));
        final AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Escolher entrada").setView(choices).setNegativeButton("Cancelar",null).create();
        String[] sources={"HOME — Smart TV","HDMI 1","HDMI 2","AV"};
        for(String source:sources){
            Button b=button(source,true,()->{});b.setTextSize(22);b.setTypeface(Typeface.DEFAULT,Typeface.BOLD);b.setMinHeight(dp(62));b.setOnClickListener(v->{dialog.dismiss();guideInput(source);});add(choices,b);gap(choices,5);
        }
        TextView note=text("A seleção de HDMI e AV é assistida: confirme a fonte na tela da TV com o touchpad.",15,WHITE,false);add(choices,note);
        dialog.show();
    }
    private void guideInput(String source){
        if(source.startsWith("HOME")){sendKey(3);return;}
        if(bluetooth==null||!bluetooth.isReady()){
            if(bluetooth==null&&(session!=null||extra!=null||rokuHost!=null))sendKey(178);
            else Toast.makeText(this,"Conecte por Bluetooth para selecionar a entrada.",Toast.LENGTH_SHORT).show();
        }
        inputGuide.setText("ENTRADA: "+source+"\nNa TV, abra o ícone de entradas (quadrado com seta). Use o touchpad para selecionar "+source+". Se não estiver visível, tente HOME ou MENU. Toque neste aviso para fechar.");
        inputGuide.setVisibility(View.VISIBLE);inputGuide.post(()->inputGuide.requestRectangleOnScreen(new android.graphics.Rect(0,0,inputGuide.getWidth(),inputGuide.getHeight()),false));
    }
    private void build(){ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(BG);root=vertical();root.setPadding(dp(10),dp(12),dp(10),dp(20));scroll.addView(root);setContentView(scroll);
        scroll.setOnApplyWindowInsetsListener((v,in)->{if(Build.VERSION.SDK_INT>=30){android.graphics.Insets bars=in.getInsets(android.view.WindowInsets.Type.systemBars());scroll.setPadding(0,bars.top,0,bars.bottom);}return in;});
        LinearLayout header=row();LinearLayout titles=vertical();titles.addView(text("NeoRemote 1.8",30,WHITE,true));titles.addView(text("Controle acessível · Bluetooth",14,MUTED,false));header.addView(titles,new LinearLayout.LayoutParams(0,-2,1));indicator=text("● Offline",14,MUTED,true);header.addView(indicator);add(root,header);gap(root,18);
        LinearLayout bt=panel();add(bt,text("Bluetooth",19,WHITE,true));gap(bt,6);
        btStatus=text("Conecte uma vez. O controle lembrará sua TV e tentará reconectar quando ela ligar.",17,WHITE,false);add(bt,btStatus);gap(bt,10);
        btConnect=button("Conectar automaticamente",true,this::startBluetooth);btConnect.setTextSize(20);btConnect.setTypeface(Typeface.DEFAULT,Typeface.BOLD);btConnect.setMinHeight(dp(58));add(bt,btConnect);
        btDisconnect=button("Desconectar",false,this::disconnect);btDisconnect.setTextSize(17);btDisconnect.setVisibility(View.GONE);add(bt,btDisconnect);gap(root,10);
        LinearLayout mainRoot=root;LinearLayout wifi=vertical();
        Button wifiToggle=button("Mostrar opções Wi-Fi",false,()->{});wifiToggle.setOnClickListener(v->{boolean show=wifi.getVisibility()!=View.VISIBLE;wifi.setVisibility(show?View.VISIBLE:View.GONE);wifiToggle.setText(show?"Ocultar opções Wi-Fi":"Mostrar opções Wi-Fi");});wifi.setVisibility(View.GONE);root=wifi;
        Button networkScan=button("Escanear aparelhos da rede",true,()->{});ScanController scanner=new ScanController(this,networkScan);networkScan.setOnClickListener(scanner);add(root,networkScan);gap(root,6);add(root,button("Identificar minha TV (modo guiado)",false,scanner::startGuided));gap(root,12);
        LinearLayout net=panel();add(net,text("Conexão com a TV",19,WHITE,true));gap(net,5);status=text("Conecte o celular e a televisão à mesma rede Wi-Fi. Escaneie a rede ou informe o IP.",14,MUTED,false);add(net,status);gap(net,12);
        ip=new EditText(this);ip.setSingleLine(true);ip.setHint("IP da TV (ex.: 192.168.1.105)");ip.setTextColor(WHITE);ip.setHintTextColor(MUTED);ip.setInputType(android.text.InputType.TYPE_CLASS_PHONE);ip.setText(prefs.getString("last_ip",""));ip.setPadding(dp(12),dp(10),dp(12),dp(10));ip.setBackground(bg(BG,10));add(net,ip);gap(net,9);
        add(net,text("Tipo de conexão",13,MUTED,true));
        protocolPicker=new Spinner(this);ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,PROTOCOLS);adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);protocolPicker.setAdapter(adapter);protocolPicker.setBackground(bg(KEY,10));protocolPicker.setPadding(dp(10),dp(8),dp(10),dp(8));add(net,protocolPicker);gap(net,7);
        adbDirect=button("Testar Wisdom Share (novo)",true,()->{if(busy)return;protocolPicker.setSelection(AUTO);testIp();});add(net,adbDirect);gap(net,9);
        LinearLayout a=row();find=button("Buscar TV",false,()->scanner.onClick(null));probe=button("Testar IP",false,this::testIp);weighted(a,find);weighted(a,probe);add(net,a);devices=vertical();add(net,devices);LinearLayout b=row();pair=button("Autorizar / parear",true,this::startPair);connect=button("Conectar",false,this::startConnect);weighted(b,pair);weighted(b,connect);add(net,b);disconnect=button("Desconectar",false,this::disconnect);add(net,disconnect);diagnostics=text("",13,MUTED,false);gap(net,8);add(net,diagnostics);gap(net,6);add(net,button("Copiar diagnóstico",false,()->{android.content.ClipboardManager cm=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);cm.setPrimaryClip(ClipData.newPlainText("Diagnóstico NeoRemote",status.getText()+"\n"+diagnostics.getText()));Toast.makeText(this,"Diagnóstico copiado",Toast.LENGTH_SHORT).show();}));gap(root,16);root=mainRoot;
        LinearLayout remote=panel();
        add(remote,text("Controle remoto",23,WHITE,true));gap(remote,8);
        LinearLayout powerRow=row();
        remoteWeight(powerRow,remoteKey("⏻\nDESLIGAR",26,0xffB91C1C,21,78));
        remoteWeight(powerRow,remoteAction("ENTRADAS",0xff1D60A5,21,78,this::showInputs));
        add(remote,powerRow);
        LinearLayout mainKeys=row();
        remoteWeight(mainKeys,remoteKey("HOME\nSmart TV",3,0xff146B46,21,76));
        remoteWeight(mainKeys,remoteKey("MENU",82,0xff34475A,23,76));
        add(remote,mainKeys);gap(remote,8);
        add(remote,text("VOLUME",18,WHITE,true));
        LinearLayout sound=row();
        remoteWeight(sound,remoteKey("−",25,0xff34475A,38,72));
        remoteWeight(sound,remoteKey("MUDO",164,0xff34475A,20,72));
        remoteWeight(sound,remoteKey("+",24,0xff34475A,38,72));
        add(remote,sound);gap(remote,12);
        inputGuide=text("",18,WHITE,true);inputGuide.setPadding(dp(10),dp(10),dp(10),dp(10));
        inputGuide.setBackground(bg(0xff244B6D,12));inputGuide.setOnClickListener(v->v.setVisibility(View.GONE));inputGuide.setVisibility(View.GONE);add(remote,inputGuide);
        touchpad=text("TOUCHPAD\nDeslize para mover\nToque para clicar",22,WHITE,true);touchpad.setGravity(Gravity.CENTER);touchpad.setBackground(bg(0xff263A50,18));touchpad.setContentDescription("Touchpad Bluetooth. Deslize para mover o cursor ou toque para clicar.");remote.addView(touchpad,new LinearLayout.LayoutParams(-1,dp(176)));touchpad.setVisibility(View.VISIBLE);touchpad.setOnTouchListener(new View.OnTouchListener(){
            float lastX,lastY,startX,startY,restX,restY;boolean moved;
            public boolean onTouch(View v,MotionEvent e){
                BtHidController c=bluetooth;if(c==null||!c.isReady()){
                    if(e.getActionMasked()==MotionEvent.ACTION_DOWN)Toast.makeText(MainActivity.this,"Conecte por Bluetooth para usar o touchpad.",Toast.LENGTH_SHORT).show();
                    return true;
                }
                switch(e.getActionMasked()){
                    case MotionEvent.ACTION_DOWN: lastX=startX=e.getX();lastY=startY=e.getY();restX=restY=0;moved=false;v.getParent().requestDisallowInterceptTouchEvent(true);return true;
                    case MotionEvent.ACTION_MOVE:
                        float x=e.getX(),y=e.getY();if(Math.abs(x-startX)>dp(5)||Math.abs(y-startY)>dp(5))moved=true;
                        if(moved){restX+=(x-lastX)*0.9f;restY+=(y-lastY)*0.9f;int dx=(int)restX,dy=(int)restY;restX-=dx;restY-=dy;c.move(dx,dy);}
                        lastX=x;lastY=y;return true;
                    case MotionEvent.ACTION_UP: if(!moved){c.click();v.performClick();}v.getParent().requestDisallowInterceptTouchEvent(false);return true;
                    case MotionEvent.ACTION_CANCEL: v.getParent().requestDisallowInterceptTouchEvent(false);return true;
                    default:return true;
                }
            }
        });gap(remote,8);
        LinearLayout clicks=row();
        remoteWeight(clicks,remoteAction("CLICAR",0xff146B46,21,62,this::pointerClick));
        remoteWeight(clicks,remoteKey("VOLTAR",4,0xff34475A,21,62));add(remote,clicks);gap(remote,8);
        navLabel=text("",17,MUTED,true);add(remote,navLabel);updateNavLabel();
        LinearLayout up=row();remoteWeight(up,new View(this));remoteWeight(up,remoteKey("▲",19,0xff34475A,33,65));remoteWeight(up,new View(this));add(remote,up);
        LinearLayout mid=row();remoteWeight(mid,remoteKey("◀",21,0xff34475A,33,65));remoteWeight(mid,remoteKey("OK",23,0xff146B46,26,65));remoteWeight(mid,remoteKey("▶",22,0xff34475A,33,65));add(remote,mid);
        LinearLayout down=row();remoteWeight(down,new View(this));remoteWeight(down,remoteKey("▼",20,0xff34475A,33,65));remoteWeight(down,new View(this));add(remote,down);gap(remote,12);
        add(remote,text("Reprodução",20,WHITE,true));
        LinearLayout media1=row();remoteWeight(media1,remoteKey("⏪\nRetroceder",89,0xff34475A,16,76));remoteWeight(media1,remoteKey("▶ / Ⅱ\nPlay/Pausa",85,0xff146B46,16,76));remoteWeight(media1,remoteKey("⏩\nAvançar",90,0xff34475A,16,76));add(remote,media1);
        LinearLayout media2=row();remoteWeight(media2,remoteKey("⏮\nAnterior",88,0xff34475A,18,70));remoteWeight(media2,remoteKey("⏹\nParar",86,0xff34475A,18,70));remoteWeight(media2,remoteKey("⏭\nPróximo",87,0xff34475A,18,70));add(remote,media2);gap(remote,12);
        LinearLayout colors=row();remoteWeight(colors,remoteKey("A",183,0xffB91C1C,22,60));remoteWeight(colors,remoteKey("B",184,0xff146B46,22,60));remoteWeight(colors,remoteKey("C",185,0xffEAB308,22,60));remoteWeight(colors,remoteKey("D",186,0xff1D60A5,22,60));add(remote,colors);
        gap(remote,10);
        LinearLayout numbers=vertical();numbers.setVisibility(View.GONE);
        Button numberToggle=button("123  ·  Teclado numérico",false,()->{});numberToggle.setTextSize(19);
        numberToggle.setOnClickListener(v->{boolean show=numbers.getVisibility()!=View.VISIBLE;numbers.setVisibility(show?View.VISIBLE:View.GONE);numberToggle.setText(show?"Ocultar teclado numérico":"123  ·  Teclado numérico");});
        add(remote,numberToggle);add(remote,numbers);
        for(int i=0;i<3;i++){LinearLayout nr=row();for(int j=0;j<3;j++){int digit=i*3+j+1;remoteWeight(nr,remoteKey(""+digit,7+digit,0xff34475A,24,58));}add(numbers,nr);}
        LinearLayout zero=row();remoteWeight(zero,new View(this));remoteWeight(zero,remoteKey("0",7,0xff34475A,24,58));remoteWeight(zero,remoteKey("INFO",165,0xff34475A,19,58));add(numbers,zero);
        gap(root,12);
        LinearLayout settings=panel();add(settings,text("Configurações",20,WHITE,true));gap(settings,6);
        Button chooseTv=button("Escolher TV / parear",false,this::startBluetoothManual);chooseTv.setTextSize(17);add(settings,chooseTv);
        Button homeModeButton=button("Testar alternativas de HOME",false,this::homeOptions);homeModeButton.setTextSize(17);add(settings,homeModeButton);
        Button navModeButton=button("Modo das setas e botão OK",false,this::navigationOptions);navModeButton.setTextSize(17);add(settings,navModeButton);
        Button backModeButton=button("Testar alternativas de Voltar",false,this::backOptions);backModeButton.setTextSize(17);add(settings,backModeButton);
        Button btHelp=button("Ajuda nas entradas / HOME",false,()->new AlertDialog.Builder(this).setTitle("Entradas na TV").setMessage("AV e HDMI usam seleção assistida. Na tela da TV, abra o ícone de entradas (quadrado com seta) e selecione a fonte com o touchpad. Se não estiver visível, tente HOME, ou o MENU da TV. A troca direta de entrada por Bluetooth ainda não está confirmada.").setPositiveButton("Entendi",null).show());btHelp.setTextSize(17);add(settings,btHelp);
        add(settings,wifiToggle);add(settings,wifi);
        gap(root,8);add(root,text("Touchpad, volume, desligar e menu confirmados na 1.7. Mantenha o app aberto para reconectar. As demais teclas dependem da TV.",14,MUTED,false));
    }
    private void setControls(boolean enabled){for(Button b:keyButtons){b.setEnabled(true);b.setAlpha(1f);}indicator.setText(enabled?"● Conectado":"● Offline");indicator.setTextColor(enabled?TEAL:MUTED);}
    private void setBusy(boolean value){busy=value;btConnect.setEnabled(!value);btDisconnect.setEnabled(!value&&bluetooth!=null);btDisconnect.setVisibility(bluetooth!=null?View.VISIBLE:View.GONE);pair.setEnabled(!value);connect.setEnabled(!value);probe.setEnabled(!value);find.setEnabled(!value&&!scanning);disconnect.setEnabled(!value&&(session!=null||rokuHost!=null||extra!=null||bluetooth!=null));protocolPicker.setEnabled(!value);adbDirect.setEnabled(!value);}
    private void say(String message){status.setText(message);}
    private void ui(Runnable r){runOnUiThread(()->{if(!destroyed)r.run();});}
    private String getIp(){try{String value=LocalNetwork.validate(ip.getText().toString());
        android.net.wifi.WifiManager wifi=(android.net.wifi.WifiManager)getApplicationContext().getSystemService(WIFI_SERVICE);
        android.net.DhcpInfo info=wifi==null?null:wifi.getDhcpInfo();
        if(info!=null){if(value.equals(ScanController.formatIp(info.ipAddress))){say("Esse IP pertence ao próprio celular. Use Identificar minha TV.");return null;}if(value.equals(ScanController.formatIp(info.gateway))){say("Esse IP é o roteador, não a televisão.");return null;}}
        prefs.edit().putString("last_ip",value).apply();((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(ip.getWindowToken(),0);return value;
        }catch(Exception e){say(e.getMessage()==null?"IP inválido.":e.getMessage());return null;}}
    void selectDiscovered(String host,String details,DlnaRemote.Endpoint dlna,boolean adbSeen){discoveredIp=host;discoveredText=details;discoveredDlna=dlna;discoveredAdb=adbSeen;protocolPicker.setSelection(AUTO);ip.setText(host);testIp();}

    private String error(Exception e){String m=e.getMessage();return m==null?e.getClass().getSimpleName():m;}
    void testIp(){
        if(busy){Toast.makeText(this,"Aguarde a operação atual.",Toast.LENGTH_SHORT).show();return;}
        String host=getIp();if(host==null)return;closeSession();setControls(false);setBusy(true);
        say("Testando protocolos locais e portas Wisdom Share em "+host+"… Aguarde.");
        final String announced=host.equals(discoveredIp)?discoveredText:"";
        worker.execute(()->{try{
            SmartTvFingerprint.Result f=SmartTvFingerprint.inspectFocused(host);
            ui(()->{lastFingerprint=f;
                diagnostics.setText((announced.isEmpty()?"":"Observação da busca anterior:\n"+announced+"\n\n")+ "Teste atual:\n"+f.diagnostic()+(dlnaFor(host)!=null?"\nDLNA RenderingControl anunciado (volume/mudo)":""));
                pair.setText("Autorizar / parear");
                int suggested=autoProtocol(host,f);
                String message;
                if(suggested==CVTE||suggested==CLOUD){
                    if(protocolPicker.getSelectedItemPosition()==AUTO)protocolPicker.setSelection(suggested);
                    message="Alternativa detectada: "+PROTOCOLS[suggested]+". Toque em Conectar e teste VOL +. Ainda não sabemos se a TV executa os comandos.";
                }else if(suggested==ADB){
                    if(protocolPicker.getSelectedItemPosition()==AUTO)protocolPicker.setSelection(ADB);
                    message="Porta 5555 aberta agora; ADB ainda precisa responder e autorizar. Toque em Conectar.";
                }else if(suggested>0)message="Protocolo sugerido: "+PROTOCOLS[suggested]+". Toque em Autorizar / parear ou Conectar.";
                else if(f.wisdom!=null&&(f.wisdom.eshareHint()||f.wisdom.mhHint()))message="Indícios de EShare/MHShare. Consulte o diagnóstico; não há controle implementado para esses receptores.";
                else message=f.reachable?"IP respondeu, mas não foi identificado um serviço de controle compatível. Veja as portas no diagnóstico.":"IP não respondeu às sondagens. Confira se a TV está ligada e na rede.";
                say(message);setBusy(false);
            });
        }catch(Exception e){ui(()->{say("Não foi possível testar este IP: "+error(e));setBusy(false);});}});
    }
    private SmartTvFingerprint.Result fingerprintFor(String host){return lastFingerprint!=null&&host.equals(lastFingerprint.ip)?lastFingerprint:null;}

    private void discover(){if(scanning)return;scanning=true;setBusy(false);find.setEnabled(false);discovered.clear();devices.removeAllViews();resolving.clear();say("Buscando o serviço Android TV Remote v2 na sua rede…");discovery=new NsdManager.DiscoveryListener(){public void onDiscoveryStarted(String t){}public void onDiscoveryStopped(String t){ui(()->finishDiscovery());}public void onStartDiscoveryFailed(String t,int e){ui(()->{say("A busca falhou ("+e+"). Digite o IP manualmente.");finishDiscovery();});}public void onStopDiscoveryFailed(String t,int e){ui(()->finishDiscovery());}public void onServiceLost(NsdServiceInfo n){}public void onServiceFound(NsdServiceInfo n){ui(()->{resolving.add(n);resolveNext();});}};try{nsd.discoverServices("_androidtvremote2._tcp.",NsdManager.PROTOCOL_DNS_SD,discovery);handler.postDelayed(()->{if(scanning&&discovery!=null){try{nsd.stopServiceDiscovery(discovery);}catch(Exception ignored){finishDiscovery();}}},10000);}catch(Exception e){say("Busca indisponível. Informe o IP manualmente.");finishDiscovery();}}
    private void finishDiscovery(){scanning=false;find.setEnabled(!busy);if(discovered.isEmpty())say("Nenhuma TV anunciou o serviço. Tente informar o IP manualmente.");else say("Selecione sua TV e toque em Parear com código.");}
    private void resolveNext(){if(resolveBusy||resolving.isEmpty()||destroyed)return;resolveBusy=true;try{nsd.resolveService(resolving.remove(),new NsdManager.ResolveListener(){public void onResolveFailed(NsdServiceInfo s,int code){ui(()->{resolveBusy=false;resolveNext();});}public void onServiceResolved(NsdServiceInfo s){ui(()->{resolveBusy=false;try{String value=LocalNetwork.validate(s.getHost().getHostAddress());if(!discovered.contains(value)){discovered.add(value);add(devices,button(s.getServiceName()+" · "+value,false,()->{ip.setText(value);say("TV selecionada. Toque em Parear com código.");}));say("Selecione a sua televisão.");}}catch(Exception ignored){}resolveNext();});}});}catch(Exception e){resolveBusy=false;resolveNext();}}
    private void startBluetooth(){startBluetoothAuto(true);}
    private void startBluetoothAuto(boolean interactive){
        if(busy)return;
        prefs.edit().putBoolean("bt_auto",true).apply();
        if(bluetooth==null){closeSession();setControls(false);bluetooth=new BtHidController(this);setBusy(false);}
        bluetooth.startAuto(interactive);
    }
    private void startBluetoothManual(){
        if(busy)return;
        prefs.edit().putBoolean("bt_auto",false).apply();
        if(bluetooth==null){closeSession();setControls(false);bluetooth=new BtHidController(this);setBusy(false);}
        bluetooth.begin();
    }
    @Override protected void onResume(){
        super.onResume();if(prefs==null)return;
        if(bluetooth!=null)bluetooth.setForeground(true);
        else if(prefs.getBoolean("bt_auto",false)&&!prefs.getString("bt_last_tv","").isEmpty()&&!busy&&session==null&&extra==null&&rokuHost==null)startBluetoothAuto(false);
    }
    @Override protected void onPause(){if(bluetooth!=null)bluetooth.setForeground(false);super.onPause();}

    void onBluetoothStatus(BtHidController source,String message,boolean ready){
        if(destroyed||bluetooth!=source)return;
        btStatus.setText(message);setControls(ready);if(ready)indicator.setText("● Bluetooth");
        touchpad.setVisibility(View.VISIBLE);
        setBusy(false);
    }
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] results){super.onRequestPermissionsResult(request,permissions,results);if(bluetooth!=null)bluetooth.onPermissions(request);}
    @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(bluetooth!=null)bluetooth.onActivityResult(request,result);}
    private void closeSession(){
        BtHidController bt=bluetooth;bluetooth=null;if(bt!=null){if(!destroyed)prefs.edit().putBoolean("bt_auto",false).apply();bt.close();btStatus.setText("Bluetooth desconectado. Toque em Conectar por Bluetooth para iniciar.");touchpad.setVisibility(View.VISIBLE);inputGuide.setVisibility(View.GONE);}
        rokuHost=null;ExtraRemote e=extra;extra=null;if(e!=null)e.close();RemoteProtocol old=session;session=null;if(old!=null)old.close();}
    private void startPair(){String host=getIp();if(host==null||busy)return;SmartTvFingerprint.Result f=fingerprintFor(host);
        int selected=protocolPicker.getSelectedItemPosition();if(selected==ADB||selected==CVTE||selected==CLOUD){routeExtra(host,f,selected);return;}if(f==null){testIp();return;}int protocol=chosenProtocol(host,f);
        if(protocol!=ANDROID){routeExtra(host,f,protocol);return;}
        if(!f.androidReady){say("Serviço Android TV Remote v2 não confirmado neste IP. Se for Wisdom Share, verifique o modo ADB ou DLNA.");return;}closeSession();setControls(false);setBusy(true);say("Solicitando o código de pareamento à TV…");worker.execute(()->{RemoteProtocol p=null;try{TlsIdentity identity=new TlsIdentity();SSLSocket socket=identity.connect(host,6467,null);socket.setSoTimeout(60000);X509Certificate server=(X509Certificate)socket.getSession().getPeerCertificates()[0];p=new RemoteProtocol(socket);pairing=p;p.startPair();if(destroyed){p.close();return;}RemoteProtocol current=p;ui(()->codeDialog(host,identity,server,current));}catch(Exception e){if(p!=null)p.close();pairing=null;ui(()->{say("Não foi possível iniciar o pareamento. A TV recusou ou não respondeu ao serviço Android TV. Verifique o IP e o diagnóstico.");setBusy(false);});}});}
    private void codeDialog(String host,TlsIdentity identity,X509Certificate server,RemoteProtocol p){say("Confira o código mostrado na tela da televisão.");EditText code=new EditText(this);code.setSingleLine(true);code.setTextSize(22);code.setHint("Ex.: A1B2C3");code.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(6),new android.text.InputFilter.AllCaps()});new AlertDialog.Builder(this).setTitle("Parear com a sua TV").setMessage("Digite os 6 caracteres da tela da TV. Confirme que o aviso apareceu no aparelho correto.").setView(code).setNegativeButton("Cancelar",(d,w)->cancelPair(p)).setOnCancelListener(d->cancelPair(p)).setPositiveButton("Confirmar",(d,w)->{String pinCode=code.getText().toString().trim();worker.execute(()->{try{p.finishPair(identity.cert,server,pinCode);prefs.edit().putString("pin:"+host,TlsIdentity.fingerprint(server)).apply();p.close();pairing=null;ui(()->connectHost(host));}catch(Exception e){p.close();pairing=null;ui(()->{say("Pareamento não concluído: "+error(e)+". Tente novamente.");setBusy(false);});}});}).show();}
    private void cancelPair(RemoteProtocol p){p.close();pairing=null;setBusy(false);say("Pareamento cancelado.");}
    private DlnaRemote.Endpoint dlnaFor(String host){return host.equals(discoveredIp)?discoveredDlna:null;}
    private int autoProtocol(String host,SmartTvFingerprint.Result f){
        if(f.wisdom!=null){if(!f.wisdom.cloudWalker.isEmpty())return CLOUD;if(f.wisdom.cvteSocket)return CVTE;}
        if(f.rokuConfirmed)return ROKU;if(f.androidReady)return ANDROID;
        String clue=(f.kind+" "+(host.equals(discoveredIp)?discoveredText:"")).toLowerCase(Locale.ROOT);
        if(clue.contains("samsung")&&(f.open.contains(8001)||f.open.contains(8002)))return SAMSUNG;
        if(clue.contains("webos")&&(f.open.contains(3000)||f.open.contains(3001)))return LG;
        if(clue.contains("bravia")&&f.open.contains(80))return SONY;
        if(dlnaFor(host)!=null)return DLNA;
        if(f.open.contains(5555))return ADB;
        return AUTO;
    }
    private int chosenProtocol(String host,SmartTvFingerprint.Result f){int selected=protocolPicker.getSelectedItemPosition();return selected==AUTO?autoProtocol(host,f):selected;}
    private void startConnect(){String host=getIp();if(host==null||busy)return;SmartTvFingerprint.Result f=fingerprintFor(host);
        int selected=protocolPicker.getSelectedItemPosition();if(selected==ADB||selected==CVTE||selected==CLOUD){routeExtra(host,f,selected);return;}if(f==null){testIp();return;}int protocol=chosenProtocol(host,f);
        if(protocol==ANDROID){if(!f.androidReady){say("Serviço Android TV não confirmado.");return;}connectHost(host);}
        else routeExtra(host,f,protocol);
    }
    private void routeExtra(String host,SmartTvFingerprint.Result f,int protocol){
        if(protocol==ROKU){if(f.rokuConfirmed){connectRoku(host);}else say("Roku ECP não confirmado neste endereço.");return;}
        if(protocol==AUTO){say("Nenhum protocolo de controle confirmado. Teste Wisdom Share e copie o diagnóstico.");return;}
        if(protocol==CVTE||protocol==CLOUD){
            new AlertDialog.Builder(this).setTitle(PROTOCOLS[protocol]).setMessage("Confirme que "+host+" é sua televisão. Esta conexão é local e experimental; não contorna pareamento ou senha. Após conectar, teste VOL + na TV.").setNegativeButton("Cancelar",null).setPositiveButton("Conectar à minha TV",(d,w)->openExtra(host,f,protocol,"")).show();return;
        }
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
                else if(protocol==CVTE)r=new CvteRemote(host);
                else if(protocol==CLOUD)r=new CloudWalkerRemote(host);
                else if(protocol==SONY)r=new SonyRemote(host,secret);
                else if(protocol==SAMSUNG){SamsungRemote v=new SamsungRemote(host,f.open.contains(8002),pin,token);r=v;prefs.edit().putString(pref+":token",v.token).apply();}
                else if(protocol==LG){LgRemote v=new LgRemote(host,f.open.contains(3001),pin,token);r=v;prefs.edit().putString(pref+":token",v.token).apply();}
                else throw new IllegalArgumentException("Protocolo não disponível.");
                if(destroyed){r.close();return;}
                ui(()->{extra=r;if(r instanceof AdbRemote){AdbRemote a=(AdbRemote)r;diagnostics.append("\n\nADB confirmado: "+a.deviceLabel());}setControls(true);setBusy(false);if(protocol==CVTE||protocol==CLOUD){indicator.setText("● Sessão teste");diagnostics.append("\n\nSessão "+r.label()+" aberta; confirme fisicamente se VOL + altera o volume.");say("Sessão "+r.label()+" aberta. Teste VOL + na tela da TV; controle ainda não confirmado.");return;}say("Conectado via "+r.label()+". "+(protocol==DLNA?"Apenas volume e mudo estão disponíveis.":"Experimente os botões; nem todas as teclas são aceitas pelo modelo."));});
            }catch(LanWebSocket.CertificateApproval e){
                ui(()->{setBusy(false);new AlertDialog.Builder(this).setTitle("Confirmar certificado da TV").setMessage("O IP "+host+" apresentou um certificado local"+(pin.isEmpty()?"":" diferente do anterior")+". Confirme que este é o endereço da sua TV. Somente então os comandos e dados de pareamento serão enviados.\nSHA-256: "+e.fingerprint).setNegativeButton("Cancelar",null).setPositiveButton("Confiar nesta TV",(d,w)->{prefs.edit().putString(pref+":cert",e.fingerprint).remove(pref+":token").apply();openExtra(host,f,protocol,secret);}).show();});
            }catch(Exception e){ui(()->{setBusy(false);setControls(false);String failure="Não foi possível conectar via "+PROTOCOLS[protocol]+": "+error(e);say(failure);diagnostics.append("\n\nTentativa "+PROTOCOLS[protocol]+" em "+host+": "+error(e));});}
        });
    }
    private void connectRoku(String host){closeSession();setControls(false);setBusy(true);say("Verificando Roku ECP…");worker.execute(()->{try{String name=RokuRemote.readName(host);ui(()->{rokuHost=host;setControls(true);setBusy(false);say("Roku encontrado: "+name+". Teste os botões; a TV precisa permitir controle por dispositivos móveis.");});}catch(Exception e){ui(()->{setBusy(false);say("Falha Roku: "+error(e));});}});}
    private void connectHost(String host){String pin=prefs.getString("pin:"+host,null);if(pin==null){say("Este IP ainda não foi pareado. Toque em Parear com código.");setBusy(false);return;}closeSession();setControls(false);setBusy(true);say("Conectando ao serviço de controle…");worker.execute(()->{try{TlsIdentity id=new TlsIdentity();SSLSocket s=id.connect(host,6466,pin);s.setSoTimeout(60000);RemoteProtocol p=new RemoteProtocol(s);if(destroyed){p.close();return;}session=p;Thread listener=new Thread(()->p.listen(new RemoteProtocol.Events(){public void ready(String model){ui(()->{if(session!=p)return;setControls(true);setBusy(false);say("Conectado a "+model+". Experimente os botões.");});}public void closed(String problem){ui(()->{if(session!=p)return;session=null;setBusy(false);setControls(false);say("Conexão encerrada: "+problem+". Reconecte com a TV ligada.");});}}),"neo-remote-listener");listener.setDaemon(true);listener.start();}catch(Exception e){ui(()->{say("Falha na conexão: "+error(e));setControls(false);setBusy(false);});}});}
    private void sendKey(int code){if(bluetooth!=null){
        if(!bluetooth.isReady()){bluetooth.press(code);Toast.makeText(this,"Conecte à TV primeiro.",Toast.LENGTH_SHORT).show();return;}
        if(code>=19&&code<=23){
            int mode=prefs.getInt("nav_mode",NAV_CURSOR);
            if(mode==NAV_CURSOR){switch(code){case 19:bluetooth.move(0,-45);break;case 20:bluetooth.move(0,45);break;case 21:bluetooth.move(-45,0);break;case 22:bluetooth.move(45,0);break;case 23:bluetooth.click();break;}return;}
            if(mode==NAV_CONSUMER){bluetooth.pressReport(HidReportCodec.menuNavigation(code));return;}
        }
        if(code==4){int mode=prefs.getInt("back_mode",0);if(mode==0){bluetooth.pressReport(HidReportCodec.rightClick());return;}if(mode==1){bluetooth.pressReport(HidReportCodec.escape());return;}if(mode==2){bluetooth.pressReport(HidReportCodec.menuEscape());return;}}
        if(code==3){if(prefs.getInt("home_mode",0)==0)bluetooth.pressReport(HidReportCodec.homeShortcut());else bluetooth.press(code);inputGuide.setText("HOME: se a TV não mudar de tela, toque na casinha na tela da TV usando o touchpad. Toque neste aviso para fechar.");inputGuide.setVisibility(View.VISIBLE);return;}
        bluetooth.press(code);return;}ExtraRemote adapter=extra;
        if(adapter!=null){if(!adapter.supports(code)){Toast.makeText(this,"Tecla não disponível neste protocolo.",Toast.LENGTH_SHORT).show();return;}worker.execute(()->{if(extra!=adapter)return;try{adapter.press(code);ui(()->say(adapter.label()+": comando transmitido."));}catch(Exception e){ui(()->{if(extra==adapter)say("Comando não concluído: "+error(e));});}});return;}
        String host=rokuHost;if(host!=null){if(RokuRemote.key(code)==null){Toast.makeText(this,"Tecla indisponível para Roku.",Toast.LENGTH_SHORT).show();return;}worker.execute(()->{if(!host.equals(rokuHost))return;try{RokuRemote.press(host,code);ui(()->say("Roku: comando enviado."));}catch(Exception e){ui(()->say("Roku: "+error(e)));}});return;}RemoteProtocol r=session;if(r==null||!r.isReady()){say("Controle aguardando conexão. Use Bluetooth ou selecione a TV por Wi-Fi.");Toast.makeText(this,"Conecte e pareie a TV antes de enviar comandos.",Toast.LENGTH_LONG).show();return;}worker.execute(()->{try{r.press(code);}catch(Exception e){ui(()->{if(session==r){disconnect();say("Não foi possível enviar o comando: "+error(e));}});}});}
    private void disconnect(){prefs.edit().putBoolean("bt_auto",false).apply();closeSession();setControls(false);setBusy(false);say("Desconectado. Você pode reconectar quando a TV estiver ligada.");}
    @Override protected void onDestroy(){destroyed=true;if(scanning&&discovery!=null){try{nsd.stopServiceDiscovery(discovery);}catch(Exception ignored){}}handler.removeCallbacksAndMessages(null);closeSession();if(pairing!=null)pairing.close();worker.shutdownNow();super.onDestroy();}
}

