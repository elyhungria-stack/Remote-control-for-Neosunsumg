package br.com.neoremote;

import android.Manifest;
import android.app.AlertDialog;
import android.bluetooth.*;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;

/** Uses Android's public Bluetooth HID Device profile, with explicit host selection. */
final class BtHidController {
    private static final int PERMISSION=1701, ENABLE=1702, VISIBLE=1703;
    private final MainActivity activity;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Executor callbackExecutor=command->main.post(command);
    private BluetoothAdapter adapter;
    private BluetoothHidDevice hid;
    private BluetoothDevice selected, pendingHost;
    private boolean closed, registered, registering, opening, connected, reportMode=true, awaitingPrompt;
    private AlertDialog picker, approval;
    private final ArrayList<HidReportCodec.Report> queue=new ArrayList<>();
    private boolean sending,typing;
    private java.util.function.Consumer<Boolean> typingResult;
    private boolean automatic,foreground=true,allowPicker,allowSystemPrompts;
    private final android.content.SharedPreferences preferences;
    private final Runnable retry=new Runnable(){public void run(){
        if(closed||!automatic||!foreground)return;
        if(!ready()&&!awaitingPrompt&&(picker==null||!picker.isShowing()))beginInternal();
        scheduleRetry();
    }};
    private void scheduleRetry(){main.removeCallbacks(retry);if(!closed&&automatic&&foreground)main.postDelayed(retry,15000);}
    private void remember(BluetoothDevice device){try{preferences.edit().putString("bt_last_tv",device.getAddress()).apply();}catch(Exception ignored){}}
    private void rememberSelection(){
        if(!automatic||selected!=null||adapter==null)return;
        String address=preferences.getString("bt_last_tv","");
        if(address.isEmpty())return;
        for(BluetoothDevice d:adapter.getBondedDevices())if(address.equals(d.getAddress())){selected=d;return;}
        preferences.edit().remove("bt_last_tv").apply();
    }
    void startAuto(boolean interactive){
        automatic=true;allowPicker=interactive;allowSystemPrompts=interactive;
        beginInternal();scheduleRetry();
    }
    void setForeground(boolean value){
        foreground=value;main.removeCallbacks(retry);
        if(!value&&typing){if(ready()&&activeReport!=null)send(activeReport.id,HidReportCodec.neutral(activeReport.id));clearQueue();}
        if(value&&!closed){if(automatic){if(!ready())main.postDelayed(retry,700);else scheduleRetry();}else if(allowPicker&&!ready())main.postDelayed(()->{if(foreground&&!closed&&allowPicker)beginInternal();},500);}
    }
    private void reconnectSaved(){
        if(closed||!registered||hid==null||selected==null||!foreground)return;
        try{
            if(selected.getBondState()!=BluetoothDevice.BOND_BONDED){preferences.edit().remove("bt_last_tv").apply();selected=null;connected=false;status("Pareamento removido. Toque em Escolher TV para parear novamente.");return;}
            int state=hid.getConnectionState(selected);
            if(state==BluetoothProfile.STATE_CONNECTED){hostConnected(selected);return;}
            if(state==BluetoothProfile.STATE_CONNECTING){status("Conectando à TV…");return;}
            reportMode=true;
            if(hid.connect(selected)){status("Conectando à TV…");}
            else status("Aguardando a TV ligar… conexão automática ativa.");
        }catch(Exception e){status("Aguardando a TV ligar… conexão automática ativa.");}
    }
    BtHidController(MainActivity activity){this.activity=activity;preferences=activity.getSharedPreferences("neo",android.content.Context.MODE_PRIVATE);}
    private void status(String message){if(!closed)activity.onBluetoothStatus(this,message,connected&&registered&&reportMode);}
    private boolean permissions(){
        return Build.VERSION.SDK_INT<31||
            (activity.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)==PackageManager.PERMISSION_GRANTED
            &&activity.checkSelfPermission(Manifest.permission.BLUETOOTH_ADVERTISE)==PackageManager.PERMISSION_GRANTED);
    }
    void begin(){
        automatic=false;allowPicker=true;allowSystemPrompts=true;main.removeCallbacks(retry);beginInternal();
    }
    private void beginInternal(){
        if(closed||!foreground)return;
        if(Build.VERSION.SDK_INT<28){status("Bluetooth HID exige Android 9 ou superior no celular.");return;}
        if(!permissions()){
            if(allowSystemPrompts){allowSystemPrompts=false;activity.requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT,Manifest.permission.BLUETOOTH_ADVERTISE},PERMISSION);}
            else status("Toque em Conectar automaticamente para autorizar dispositivos próximos.");
            return;
        }
        try{
            BluetoothManager manager=activity.getSystemService(BluetoothManager.class);
            adapter=manager==null?null:manager.getAdapter();
            if(adapter==null){status("Este celular não possui Bluetooth disponível.");return;}
            if(!adapter.isEnabled()){
                if(allowSystemPrompts){allowSystemPrompts=false;activity.startActivityForResult(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE),ENABLE);}
                else status("Ative o Bluetooth do celular para reconectar.");
                return;
            }
            allowSystemPrompts=false;rememberSelection();
            if(registered&&hid!=null){
                if(automatic&&selected!=null)reconnectSaved();
                else if(allowPicker)showPicker();
                else status("Toque em Conectar automaticamente e selecione a TV.");
                return;
            }
            if(registering||opening){status("Preparando Bluetooth HID…");return;}
            if(hid!=null){register();return;}
            opening=true;
            if(!adapter.getProfileProxy(activity,service,BluetoothProfile.HID_DEVICE)){opening=false;status("O celular não disponibiliza o perfil Bluetooth HID Device.");return;}
            status("Abrindo perfil Bluetooth HID…");
            main.postDelayed(()->{if(!closed&&opening){opening=false;status("Perfil HID não respondeu. Toque em Conectar automaticamente para tentar novamente.");}},10000);
        }catch(Exception e){opening=false;status("Bluetooth indisponível: "+error(e));}
    }
    void onPermissions(int request){if(request!=PERMISSION||closed)return;if(permissions()){allowSystemPrompts=true;beginInternal();}else status("Autorize os dispositivos próximos para usar Bluetooth.");}
    void onActivityResult(int request,int result){
        if(closed)return;
        if(request==ENABLE){if(result==android.app.Activity.RESULT_OK){allowSystemPrompts=true;beginInternal();}else status("Bluetooth não foi ativado.");}
        else if(request==VISIBLE&&result>0)status("Celular visível. Na TV, abra Rede → Tipo de acessório: Celular → Acessório e selecione este celular.");
        else if(request==VISIBLE)status("Visibilidade cancelada. Você ainda pode selecionar uma TV já pareada.");
    }
    private final BluetoothProfile.ServiceListener service=new BluetoothProfile.ServiceListener(){
        public void onServiceConnected(int profile,BluetoothProfile proxy){
            main.post(()->{
                if(profile!=BluetoothProfile.HID_DEVICE)return;
                if(closed){try{adapter.closeProfileProxy(profile,proxy);}catch(Exception ignored){}return;}
                opening=false;hid=(BluetoothHidDevice)proxy;register();
            });
        }
        public void onServiceDisconnected(int profile){main.post(()->{if(!closed&&profile==BluetoothProfile.HID_DEVICE){hid=null;registered=false;registering=false;connected=false;clearQueue();status("Perfil HID desconectado. Toque em Conectar automaticamente novamente.");}});}
    };
    private void register(){
        if(closed||hid==null||registered||registering)return;
        try{
            BluetoothHidDeviceAppSdpSettings sdp=new BluetoothHidDeviceAppSdpSettings("NeoRemote","Controle de TV: teclado e mouse","NeoRemote",(byte)0xC0,HidReportCodec.DESCRIPTOR.clone());
            registering=true;
            if(!hid.registerApp(sdp,null,null,callbackExecutor,callback)){registering=false;status("Não foi possível registrar o HID. Feche o outro aplicativo de teclado Bluetooth e tente novamente.");return;}
            status("Registrando teclado e mouse Bluetooth…");
            main.postDelayed(()->{if(!closed&&registering){registering=false;status("Registro HID não confirmado. Feche outros controles Bluetooth e tente novamente.");}},10000);
        }catch(Exception e){registering=false;status("Falha no registro HID: "+error(e));}
    }
    private final BluetoothHidDevice.Callback callback=new BluetoothHidDevice.Callback(){
        @Override public void onAppStatusChanged(BluetoothDevice pluggedDevice,boolean ok){
            if(closed)return;registering=false;registered=ok;
            if(!ok){connected=false;clearQueue();status(automatic?"Aguardando reconexão. Mantenha o NeoRemote aberto.":"Perfil HID desativado. Mantenha o NeoRemote aberto e toque em Conectar.");scheduleRetry();return;}
            status("Bluetooth preparado. Selecione a TV já pareada ou torne o celular visível.");
            if(pluggedDevice!=null&&hid!=null){
                try{if(hid.getConnectionState(pluggedDevice)==BluetoothProfile.STATE_CONNECTED){hostConnected(pluggedDevice);return;}}catch(Exception ignored){}
            }
            if(automatic&&selected!=null)reconnectSaved();else if(allowPicker)showPicker();else if(automatic)status("Selecione a TV para ativar a conexão automática.");
        }
        @Override public void onConnectionStateChanged(BluetoothDevice device,int state){
            if(closed)return;
            if(state==BluetoothProfile.STATE_CONNECTED){hostConnected(device);return;}
            if(device!=null&&device.equals(selected)){
                if(state==BluetoothProfile.STATE_CONNECTING)status("Conectando a "+name(device)+"…");
                else if(state==BluetoothProfile.STATE_DISCONNECTED){connected=false;clearQueue();status(automatic?"Aguardando a TV ligar… conexão automática ativa.":"TV desconectada. Toque em Conectar automaticamente.");scheduleRetry();}
            }
            if(state==BluetoothProfile.STATE_DISCONNECTED&&device!=null&&device.equals(pendingHost)){pendingHost=null;awaitingPrompt=false;if(approval!=null)approval.dismiss();}
        }
        @Override public void onSetProtocol(BluetoothDevice device,byte protocol){
            if(closed||device==null||(!device.equals(selected)&&!device.equals(pendingHost)))return;
            reportMode=protocol==1;
            if(!reportMode){clearQueue();status("A TV solicitou o modo HID boot, não compatível com este controle combinado.");}
            else if(connected)status("Conectado a "+name(device)+" por Bluetooth.");
        }
        @Override public void onGetReport(BluetoothDevice device,byte type,byte id,int bufferSize){
            if(closed||hid==null||device==null)return;
            try{byte[] data=HidReportCodec.neutral(id&255);if(type==1&&data!=null)hid.replyReport(device,type,id,data);else hid.reportError(device,(byte)2);}catch(Exception ignored){}
        }
        @Override public void onVirtualCableUnplug(BluetoothDevice device){
            if(closed)return;if(device!=null&&device.equals(selected)){connected=false;selected=null;preferences.edit().remove("bt_last_tv").apply();clearQueue();status("Pareamento HID removido pela TV. Faça o pareamento novamente.");}
        }
    };
    private String name(BluetoothDevice device){
        try{String n=device.getName();return n==null||n.trim().isEmpty()?device.getAddress():n;}
        catch(Exception e){return "dispositivo Bluetooth";}
    }
    private String error(Exception e){return e.getMessage()==null?e.getClass().getSimpleName():e.getMessage();}
    private void showPicker(){
        if(closed||!registered||awaitingPrompt||activity.isFinishing())return;
        try{
            if(picker!=null&&picker.isShowing())return;allowPicker=false;
            List<BluetoothDevice> devices=new ArrayList<>(adapter.getBondedDevices());
            devices.sort((a,b)->name(a).compareToIgnoreCase(name(b)));
            String[] labels=new String[devices.size()+1];
            for(int i=0;i<devices.size();i++){BluetoothDevice d=devices.get(i);labels[i]=name(d)+" · "+d.getAddress();}
            labels[devices.size()]="Tornar meu celular visível (novo pareamento)";
            picker=new AlertDialog.Builder(activity).setTitle("Conectar à sua TV")
                .setItems(labels,(dialog,index)->{if(index==devices.size())makeVisible();else choose(devices.get(index));})
                .setNegativeButton("Cancelar",null).create();picker.show();
        }catch(Exception e){status("Não foi possível listar aparelhos pareados: "+error(e));}
    }
    private void makeVisible(){
        try{preferences.edit().remove("bt_last_tv").apply();if(selected!=null&&hid!=null){BluetoothDevice old=selected;selected=null;connected=false;clearQueue();hid.disconnect(old);}reportMode=true;Intent i=new Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE);i.putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION,120);activity.startActivityForResult(i,VISIBLE);}
        catch(Exception e){status("Não foi possível tornar o celular visível: "+error(e));}
    }
    private void choose(BluetoothDevice device){
        if(closed||hid==null||!registered)return;
        if(connected&&selected!=null&&selected.equals(device)){status("Conectado a "+name(device)+" por Bluetooth.");return;}
        try{
            if(selected!=null&&!selected.equals(device))hid.disconnect(selected);
            clearQueue();connected=false;selected=device;remember(device);reportMode=true;
            if(hid.getConnectionState(device)==BluetoothProfile.STATE_CONNECTED){hostConnected(device);return;}
            if(!hid.connect(device)){status(automatic?"Aguardando a TV ligar… conexão automática ativa.":"A TV não aceitou iniciar a conexão. Abra Acessório na TV ou refaça o pareamento.");return;}
            status("Aguardando conexão Bluetooth com "+name(device)+"…");
            main.postDelayed(()->{if(!closed&&!connected&&device.equals(selected))status(automatic?"Aguardando a TV ligar… conexão automática ativa.":"Conexão não confirmada. Abra Acessório na TV e selecione o celular; se necessário, refaça o pareamento.");},15000);
        }catch(Exception e){status("Falha ao conectar: "+error(e));}
    }
    private void hostConnected(BluetoothDevice device){
        if(closed||!registered||device==null)return;
        if(selected!=null&&selected.equals(device)){
            connected=true;remember(device);pendingHost=null;awaitingPrompt=false;status("Conectado a "+name(device)+" por Bluetooth. Use o touchpad ou o teclado de pesquisa.");return;
        }
        if(selected!=null&&!selected.equals(device)){try{hid.disconnect(device);}catch(Exception ignored){}return;}
        if(awaitingPrompt)return;
        pendingHost=device;awaitingPrompt=true;
        if(picker!=null)picker.dismiss();
        approval=new AlertDialog.Builder(activity).setTitle("Confirmar televisão")
            .setMessage(name(device)+" solicitou conexão HID. É a sua TV?")
            .setPositiveButton("Sim, minha TV",(d,w)->{
                if(closed||pendingHost==null||!pendingHost.equals(device))return;
                selected=device;remember(device);pendingHost=null;awaitingPrompt=false;connected=true;status("Conectado a "+name(device)+" por Bluetooth. Use o touchpad ou o teclado de pesquisa.");
            }).setNegativeButton("Recusar",(d,w)->reject(device))
            .setOnCancelListener(d->reject(device)).create();
        approval.show();
    }
    private void reject(BluetoothDevice device){pendingHost=null;awaitingPrompt=false;try{if(hid!=null)hid.disconnect(device);}catch(Exception ignored){}status("Conexão recusada. Selecione a sua TV novamente.");}
    private boolean ready(){return !closed&&registered&&connected&&reportMode&&hid!=null&&selected!=null;}
    boolean isReady(){return ready();}
    private boolean send(int id,byte[] data){
        if(!ready())return false;
        try{boolean ok=hid.sendReport(selected,id,data);if(!ok)status("O Bluetooth não aceitou o relatório. Verifique a conexão com a TV.");return ok;}
        catch(Exception e){status("Falha ao enviar comando Bluetooth: "+error(e));return false;}
    }
    void press(int key){
        if(!ready()){status("Conecte à TV por Bluetooth antes de usar o controle.");return;}
        HidReportCodec.Report report=HidReportCodec.key(key);
        if(report==null){android.widget.Toast.makeText(activity,"Tecla não mapeada para Bluetooth; use o touchpad.",android.widget.Toast.LENGTH_SHORT).show();return;}
        enqueue(report);
    }
    void pressReport(HidReportCodec.Report report){if(ready()&&report!=null)enqueue(report);}
    void move(int x,int y){if(ready()&&!sending&&(x!=0||y!=0))send(HidReportCodec.MOUSE,HidReportCodec.mouse(0,x,y,0));}
    void click(){if(ready())enqueue(new HidReportCodec.Report(HidReportCodec.MOUSE,HidReportCodec.mouse(1,0,0,0)));}
    private void enqueue(HidReportCodec.Report report){
        if(typing){android.widget.Toast.makeText(activity,"Aguarde o envio do texto.",android.widget.Toast.LENGTH_SHORT).show();return;}
        if(queue.size()>=32)return;queue.add(report);next();
    }
    /** Accept a complete, prevalidated batch, with a release between every character. */
    boolean typeReports(List<HidReportCodec.Report> reports,java.util.function.Consumer<Boolean> completion){
        if(!ready()||!foreground||typing||sending||!queue.isEmpty()||reports==null||reports.isEmpty()||reports.size()>KeyboardText.MAX_CHARS+1)return false;
        for(HidReportCodec.Report r:reports)if(r==null||r.id!=HidReportCodec.KEYBOARD||r.bytes.length!=8)return false;
        typing=true;typingResult=completion;queue.addAll(reports);next();return true;
    }
    private void finishTyping(boolean ok){
        if(!typing)return;
        typing=false;java.util.function.Consumer<Boolean> callback=typingResult;typingResult=null;
        if(callback!=null)callback.accept(ok);
    }
    private HidReportCodec.Report activeReport;
    private final Runnable continueTyping=()->{
        if(!typing)return;
        if(!ready()){clearQueue();return;}
        if(queue.isEmpty()){finishTyping(true);return;}next();
    };
    private final Runnable release=()->{
        boolean released=true;
        if(activeReport!=null){released=send(activeReport.id,HidReportCodec.neutral(activeReport.id));activeReport=null;}
        sending=false;
        if(typing){
            if(!released||!ready()){clearQueue();return;}
            // Short gap makes repeated letters distinct from held keys.
            main.postDelayed(continueTyping,25);
        }else next();
    };
    private void next(){
        if(sending||queue.isEmpty()||!ready())return;
        activeReport=queue.remove(0);sending=true;
        boolean ok=send(activeReport.id,activeReport.bytes);
        if(typing&&!ok){send(activeReport.id,HidReportCodec.neutral(activeReport.id));clearQueue();return;}
        main.postDelayed(release,55);
    }
    private void clearQueue(){
        main.removeCallbacks(release);main.removeCallbacks(continueTyping);queue.clear();activeReport=null;sending=false;finishTyping(false);
    }
    void close(){
        if(closed)return;
        if(ready()&&activeReport!=null)send(activeReport.id,HidReportCodec.neutral(activeReport.id));
        closed=true;main.removeCallbacks(retry);clearQueue();if(picker!=null)picker.dismiss();if(approval!=null)approval.dismiss();
        if(hid!=null){try{if(selected!=null)hid.disconnect(selected);if(pendingHost!=null)hid.disconnect(pendingHost);hid.unregisterApp();}catch(Exception ignored){}try{adapter.closeProfileProxy(BluetoothProfile.HID_DEVICE,hid);}catch(Exception ignored){}hid=null;}
        // Keep service-listener callbacks able to release a proxy received after close.
    }
}
