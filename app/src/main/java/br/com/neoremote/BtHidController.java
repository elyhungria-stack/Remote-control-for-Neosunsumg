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
    private boolean sending;
    BtHidController(MainActivity activity){this.activity=activity;}
    private void status(String message){if(!closed)activity.onBluetoothStatus(this,message,connected&&registered&&reportMode);}
    private boolean permissions(){
        return Build.VERSION.SDK_INT<31||
            (activity.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)==PackageManager.PERMISSION_GRANTED
            &&activity.checkSelfPermission(Manifest.permission.BLUETOOTH_ADVERTISE)==PackageManager.PERMISSION_GRANTED);
    }
    void begin(){
        if(closed)return;
        if(Build.VERSION.SDK_INT<28){status("Bluetooth HID exige Android 9 ou superior no celular.");return;}
        if(!permissions()){
            activity.requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT,Manifest.permission.BLUETOOTH_ADVERTISE},PERMISSION);return;
        }
        try{
            BluetoothManager manager=activity.getSystemService(BluetoothManager.class);
            adapter=manager==null?null:manager.getAdapter();
            if(adapter==null){status("Este celular não possui Bluetooth disponível.");return;}
            if(!adapter.isEnabled()){activity.startActivityForResult(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE),ENABLE);return;}
            if(registered&&hid!=null){showPicker();return;}
            if(registering||opening){status("Preparando Bluetooth HID…");return;}
            if(hid!=null){register();return;}
            opening=true;
            if(!adapter.getProfileProxy(activity,service,BluetoothProfile.HID_DEVICE)){opening=false;status("O celular não disponibiliza o perfil Bluetooth HID Device.");return;}
            status("Abrindo perfil Bluetooth HID…");
            main.postDelayed(()->{if(!closed&&opening){opening=false;status("Perfil HID não respondeu. Toque em Conectar por Bluetooth para tentar novamente.");}},10000);
        }catch(Exception e){opening=false;status("Bluetooth indisponível: "+error(e));}
    }
    void onPermissions(int request){if(request!=PERMISSION||closed)return;if(permissions())begin();else status("Autorize os dispositivos próximos para usar Bluetooth.");}
    void onActivityResult(int request,int result){
        if(closed)return;
        if(request==ENABLE){if(result==android.app.Activity.RESULT_OK)begin();else status("Bluetooth não foi ativado.");}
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
        public void onServiceDisconnected(int profile){main.post(()->{if(!closed&&profile==BluetoothProfile.HID_DEVICE){hid=null;registered=false;registering=false;connected=false;clearQueue();status("Perfil HID desconectado. Toque em Conectar por Bluetooth novamente.");}});}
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
            if(!ok){connected=false;clearQueue();status("Perfil HID desativado. Mantenha o NeoRemote aberto e toque em Conectar por Bluetooth.");return;}
            status("Bluetooth preparado. Selecione a TV já pareada ou torne o celular visível.");
            if(pluggedDevice!=null&&hid!=null){
                try{if(hid.getConnectionState(pluggedDevice)==BluetoothProfile.STATE_CONNECTED){hostConnected(pluggedDevice);return;}}catch(Exception ignored){}
            }
            showPicker();
        }
        @Override public void onConnectionStateChanged(BluetoothDevice device,int state){
            if(closed)return;
            if(state==BluetoothProfile.STATE_CONNECTED){hostConnected(device);return;}
            if(device!=null&&device.equals(selected)){
                if(state==BluetoothProfile.STATE_CONNECTING)status("Conectando a "+name(device)+"…");
                else if(state==BluetoothProfile.STATE_DISCONNECTED){connected=false;clearQueue();status("TV desconectada. Toque em Conectar por Bluetooth para reconectar.");}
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
            if(closed)return;if(device!=null&&device.equals(selected)){connected=false;selected=null;clearQueue();status("Pareamento HID removido pela TV. Faça o pareamento novamente.");}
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
            if(picker!=null&&picker.isShowing())return;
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
        try{if(selected!=null&&hid!=null){BluetoothDevice old=selected;selected=null;connected=false;clearQueue();hid.disconnect(old);}reportMode=true;Intent i=new Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE);i.putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION,120);activity.startActivityForResult(i,VISIBLE);}
        catch(Exception e){status("Não foi possível tornar o celular visível: "+error(e));}
    }
    private void choose(BluetoothDevice device){
        if(closed||hid==null||!registered)return;
        if(connected&&selected!=null&&selected.equals(device)){status("Conectado a "+name(device)+" por Bluetooth.");return;}
        try{
            if(selected!=null&&!selected.equals(device))hid.disconnect(selected);
            clearQueue();connected=false;selected=device;reportMode=true;
            if(hid.getConnectionState(device)==BluetoothProfile.STATE_CONNECTED){hostConnected(device);return;}
            if(!hid.connect(device)){status("A TV não aceitou iniciar a conexão. Abra Acessório na TV ou refaça o pareamento.");return;}
            status("Aguardando conexão Bluetooth com "+name(device)+"…");
            main.postDelayed(()->{if(!closed&&!connected&&device.equals(selected))status("Conexão não confirmada. Abra Acessório na TV e selecione o celular; se necessário, refaça o pareamento.");},15000);
        }catch(Exception e){status("Falha ao conectar: "+error(e));}
    }
    private void hostConnected(BluetoothDevice device){
        if(closed||!registered||device==null)return;
        if(selected!=null&&selected.equals(device)){
            connected=true;pendingHost=null;awaitingPrompt=false;status("Conectado a "+name(device)+" por Bluetooth. Teste o touchpad e as setas.");return;
        }
        if(selected!=null&&!selected.equals(device)){try{hid.disconnect(device);}catch(Exception ignored){}return;}
        if(awaitingPrompt)return;
        pendingHost=device;awaitingPrompt=true;
        if(picker!=null)picker.dismiss();
        approval=new AlertDialog.Builder(activity).setTitle("Confirmar televisão")
            .setMessage(name(device)+" solicitou conexão HID. É a sua TV?")
            .setPositiveButton("Sim, minha TV",(d,w)->{
                if(closed||pendingHost==null||!pendingHost.equals(device))return;
                selected=device;pendingHost=null;awaitingPrompt=false;connected=true;status("Conectado a "+name(device)+" por Bluetooth. Teste o touchpad e as setas.");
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
    void move(int x,int y){if(ready()&&!sending&&(x!=0||y!=0))send(HidReportCodec.MOUSE,HidReportCodec.mouse(0,x,y,0));}
    void click(){if(ready())enqueue(new HidReportCodec.Report(HidReportCodec.MOUSE,HidReportCodec.mouse(1,0,0,0)));}
    private void enqueue(HidReportCodec.Report report){if(queue.size()>=32)return;queue.add(report);next();}
    private HidReportCodec.Report activeReport;
    private final Runnable release=()->{
        if(activeReport!=null){send(activeReport.id,HidReportCodec.neutral(activeReport.id));activeReport=null;}
        sending=false;next();
    };
    private void next(){
        if(sending||queue.isEmpty()||!ready())return;
        activeReport=queue.remove(0);sending=true;
        send(activeReport.id,activeReport.bytes);
        main.postDelayed(release,55);
    }
    private void clearQueue(){main.removeCallbacks(release);queue.clear();activeReport=null;sending=false;}
    void close(){
        if(closed)return;
        if(ready()&&activeReport!=null)send(activeReport.id,HidReportCodec.neutral(activeReport.id));
        closed=true;clearQueue();if(picker!=null)picker.dismiss();if(approval!=null)approval.dismiss();
        if(hid!=null){try{if(selected!=null)hid.disconnect(selected);if(pendingHost!=null)hid.disconnect(pendingHost);hid.unregisterApp();}catch(Exception ignored){}try{adapter.closeProfileProxy(BluetoothProfile.HID_DEVICE,hid);}catch(Exception ignored){}hid=null;}
        // Keep service-listener callbacks able to release a proxy received after close.
    }
}
