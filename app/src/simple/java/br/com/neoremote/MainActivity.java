package br.com.neoremote;

import android.Manifest;
import android.content.pm.PackageManager;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.view.inputmethod.EditorInfo;
import android.text.InputFilter;
import android.text.InputType;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** Accessible Bluetooth remote with a touchpad keyboard gesture. */
public final class MainActivity extends Activity {
    private static final int BG=0xff101923, PANEL=0xff1A2837, WHITE=0xffF7FAFC, MUTED=0xffD1DDE6;
    private static final int RED=0xffB91C1C, GREEN=0xff146B46, BLUE=0xff24598F, TEAL=0xff57DDD0;
    private static final long KEYBOARD_HOLD_MS=550;
    private static final int VOICE_PERMISSION=1704;
    private VoiceInput voice;
    private SharedPreferences prefs;
    private BtHidController bluetooth;
    private boolean destroyed, ready;
    private TextView status, touchpad;
    private Button connect,mic;
    private String detail="Toque em Conectar automaticamente e escolha a sua TV.";

    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);prefs=getSharedPreferences("neo",MODE_PRIVATE);build();
    }
    private int dp(float value){return Math.round(value*getResources().getDisplayMetrics().density);}
    private GradientDrawable rounded(int color,float radius){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;
    }
    private TextView label(String value,int size,int color,boolean bold){
        TextView v=new TextView(this);v.setText(value);v.setTextSize(size);v.setTextColor(color);
        if(bold)v.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return v;
    }
    private LinearLayout vertical(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    private void add(LinearLayout parent,View v){parent.addView(v,new LinearLayout.LayoutParams(-1,-2));}
    private void gap(LinearLayout parent,int amount){View v=new View(this);parent.addView(v,new LinearLayout.LayoutParams(1,dp(amount)));}
    private void weight(LinearLayout parent,View child){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.setMargins(dp(4),dp(4),dp(4),dp(4));parent.addView(child,p);
    }
    private Button button(String text,int color,int fg,int sp,int minHeight,Runnable action){
        Button b=new Button(this);b.setText(text);b.setTextSize(sp);b.setTextColor(fg);b.setAllCaps(false);
        b.setTypeface(Typeface.DEFAULT,Typeface.BOLD);b.setGravity(Gravity.CENTER);
        b.setMinHeight(dp(minHeight));b.setPadding(dp(8),dp(10),dp(8),dp(10));
        b.setBackgroundTintList(null);b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x40FFFFFF),rounded(color,17),null));
        b.setOnClickListener(v->{if(v!=mic&&voice!=null&&voice.isActive())voice.close();v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);action.run();});return b;
    }
    private void build(){
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(BG);
        LinearLayout root=vertical();root.setPadding(dp(14),dp(12),dp(14),dp(18));
        scroll.addView(root);setContentView(scroll);
        scroll.setOnApplyWindowInsetsListener((v,in)->{
            if(Build.VERSION.SDK_INT>=30){android.graphics.Insets b=in.getInsets(WindowInsets.Type.systemBars());scroll.setPadding(0,b.top,0,b.bottom);}
            return in;
        });
        TextView title=label("NeoRemote",30,WHITE,true);title.setGravity(Gravity.CENTER);add(root,title);gap(root,4);
        status=label("● Desconectado",19,MUTED,true);status.setGravity(Gravity.CENTER);add(root,status);gap(root,8);
        connect=button("Conectar automaticamente",TEAL,BG,20,58,()->startAuto(true));add(root,connect);gap(root,10);

        LinearLayout remote=vertical();remote.setPadding(dp(7),dp(7),dp(7),dp(10));remote.setBackground(rounded(PANEL,24));add(root,remote);
        LinearLayout top=row();
        Button power=button("LIGAR /\nDESLIGAR",RED,WHITE,21,80,()->press(26));power.setContentDescription("Ligar ou desligar a TV");weight(top,power);
        Button home=button("HOME\nVOLTAR",GREEN,WHITE,24,80,this::homeBack);home.setContentDescription("Home ou voltar para a área Smart da TV");weight(top,home);add(remote,top);
        gap(remote,4);
        LinearLayout volume=row();
        Button minus=button("VOLUME\n−",BLUE,WHITE,23,83,()->press(25));minus.setContentDescription("Diminuir volume");weight(volume,minus);
        Button plus=button("VOLUME\n+",BLUE,WHITE,23,83,()->press(24));plus.setContentDescription("Aumentar volume");weight(volume,plus);add(remote,volume);
        gap(remote,10);
        mic=button(VoiceInput.IDLE,GREEN,WHITE,23,68,this::startVoice);
        mic.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        mic.setContentDescription("Comando de voz. Toque e fale um comando.");
        mic.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_mic,0,0,0);
        mic.setCompoundDrawablePadding(dp(8));
        add(remote,mic);gap(remote,10);
        touchpad=label("TOUCHPAD\nDeslize para mover\nToque para clicar\nSegure para digitar",22,WHITE,true);touchpad.setGravity(Gravity.CENTER);
        touchpad.setBackground(rounded(0xff263A50,18));touchpad.setContentDescription("Touchpad. Deslize para mover o cursor da televisão. Toque para clicar. Segure para selecionar e abrir o teclado.");
        touchpad.setOnClickListener(v->pointerClick());
        touchpad.setOnLongClickListener(v->{
            if(available())pointerClick(); // One normal mouse click, just as with a short tap.
            v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            searchDialog();
            return true;
        });
        remote.addView(touchpad,new LinearLayout.LayoutParams(-1,dp(230)));
        touchpad.setOnTouchListener(new View.OnTouchListener(){
            float lastX,lastY,startX,startY,restX,restY;
            boolean moved,cancelled;
            public boolean onTouch(View v,MotionEvent e){
                BtHidController c=bluetooth;
                switch(e.getActionMasked()){
                    case MotionEvent.ACTION_DOWN:
                        if(voice!=null&&voice.isActive())voice.close();
                        lastX=startX=e.getX();lastY=startY=e.getY();restX=restY=0;moved=false;cancelled=false;
                        v.getParent().requestDisallowInterceptTouchEvent(true);return true;
                    case MotionEvent.ACTION_POINTER_DOWN:cancelled=true;return true;
                    case MotionEvent.ACTION_MOVE:
                        if(cancelled)return true;
                        float x=e.getX(),y=e.getY();if(Math.abs(x-startX)>dp(5)||Math.abs(y-startY)>dp(5))moved=true;
                        if(moved){restX+=(x-lastX)*0.9f;restY+=(y-lastY)*0.9f;int dx=(int)restX,dy=(int)restY;restX-=dx;restY-=dy;if(c!=null&&c.isReady())c.move(dx,dy);}
                        lastX=x;lastY=y;return true;
                    case MotionEvent.ACTION_UP:
                        v.getParent().requestDisallowInterceptTouchEvent(false);
                        if(!cancelled&&!moved&&Math.abs(e.getX()-startX)<=dp(5)&&Math.abs(e.getY()-startY)<=dp(5)){
                            if(e.getEventTime()-e.getDownTime()>=KEYBOARD_HOLD_MS)v.performLongClick();
                            else v.performClick();
                        }
                        return true;
                    case MotionEvent.ACTION_CANCEL:cancelled=true;v.getParent().requestDisallowInterceptTouchEvent(false);return true;
                    default:return true;
                }
            }
        });
        gap(root,10);
        Button options=button("Opções de conexão",PANEL,WHITE,18,52,this::connectionOptions);add(root,options);
    }
    private void startVoice(){
        if(destroyed)return;
        if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},VOICE_PERMISSION);return;
        }
        if(voice!=null&&voice.isActive()){voice.close();return;}
        if(voice==null)voice=new VoiceInput(this,this::executeVoice,this::voiceState);
        voice.open();
    }
    private void voiceState(String value){
        if(destroyed||mic==null)return;
        mic.setText(value);
        mic.setContentDescription(VoiceInput.IDLE.equals(value)?"Comando de voz. Toque e fale um comando.":value+" Toque para cancelar.");
    }
    private void executeVoice(VoiceCommand command){
        if(destroyed)return;
        if(!available()){notConnected();return;}
        switch(command.action){
            case VOLUME_UP:press(24);break;
            case VOLUME_DOWN:press(25);break;
            case POWER:press(26);break;
            case BACK:homeBack();break;
            case CLICK:pointerClick();break;
            case TYPE:case SEARCH:sendVoiceText(command.text,command.action==VoiceCommand.Action.SEARCH);break;
            default:return;
        }
    }
    private void sendVoiceText(String original,boolean enter){
        String text=KeyboardText.unaccent(original);
        final java.util.List<HidReportCodec.Report> reports;
        try{reports=KeyboardText.encode(text,enter);}
        catch(IllegalArgumentException e){Toast.makeText(this,e.getMessage(),Toast.LENGTH_LONG).show();return;}
        if(!text.equals(original)){
            new AlertDialog.Builder(this).setTitle("Enviar sem acentos?")
                .setMessage("O teclado Bluetooth não envia acentos diretamente. Texto reconhecido:\n"+text)
                .setNegativeButton("Cancelar",null).setPositiveButton("Enviar",(d,w)->dispatchVoiceText(reports)).show();
        }else dispatchVoiceText(reports);
    }
    private void dispatchVoiceText(java.util.List<HidReportCodec.Report> reports){
        BtHidController controller=bluetooth;
        if(controller==null||!controller.isReady()){notConnected();return;}
        boolean accepted=controller.typeReports(reports,ok->{
            if(!destroyed)Toast.makeText(this,ok?"Texto enviado por Bluetooth. Confira a TV.":"Envio interrompido. Confira o texto na TV.",Toast.LENGTH_LONG).show();
        });
        Toast.makeText(this,accepted?"Enviando texto à TV…":"Aguarde o comando atual e tente novamente.",Toast.LENGTH_SHORT).show();
    }
    private boolean available(){return bluetooth!=null&&bluetooth.isReady();}
    private void notConnected(){Toast.makeText(this,"A TV ainda não está conectada. Toque em Conectar automaticamente.",Toast.LENGTH_SHORT).show();}
    private void press(int code){if(available())bluetooth.press(code);else notConnected();}
    private void pointerClick(){if(available())bluetooth.click();else notConnected();}
    private void homeBack(){
        if(!available()){notConnected();return;}
        // Exact report used by the default, tested Back button of NeoRemote 1.8.
        bluetooth.pressReport(HidReportCodec.rightClick());
        Toast.makeText(this,"Se a TV pedir para sair do player, escolha OK com o touchpad.",Toast.LENGTH_LONG).show();
    }
    private void searchDialog(){
        final LinearLayout content=vertical();content.setPadding(dp(18),dp(6),dp(18),dp(12));
        TextView instructions=label(available()?"Digite aqui para enviar ao campo selecionado na TV.":"Conecte a TV para enviar o texto.",18,WHITE,false);
        add(content,instructions);gap(content,10);
        final EditText query=new EditText(this);
        query.setTextColor(WHITE);query.setHintTextColor(MUTED);query.setTextSize(23);query.setHint("Digite o texto");
        query.setSingleLine(true);query.setInputType(InputType.TYPE_CLASS_TEXT);query.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        query.setFilters(new InputFilter[]{new InputFilter.LengthFilter(KeyboardText.MAX_CHARS)});
        query.setPadding(dp(12),dp(10),dp(12),dp(10));query.setMinHeight(dp(64));query.setBackground(rounded(0xff263A50,12));add(content,query);gap(content,10);
        final ScrollView keyboardScroll=new ScrollView(this);keyboardScroll.addView(content);
        final AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Teclado da TV")
            .setView(keyboardScroll).setNegativeButton("Fechar",null).create();
        add(content,button("ENVIAR TEXTO",TEAL,BG,20,58,()->sendSearch(query,dialog,false)));
        gap(content,6);
        add(content,button("ENVIAR E PESQUISAR",GREEN,WHITE,18,58,()->sendSearch(query,dialog,true)));
        add(content,label("O texto vai para o campo selecionado na TV. Acentos e alguns símbolos dependem do teclado dela.",15,MUTED,false));
        query.setOnEditorActionListener((v,action,event)->{if(action==EditorInfo.IME_ACTION_SEARCH){sendSearch(query,dialog,true);return true;}return false;});
        dialog.show();query.requestFocus();
        if(dialog.getWindow()!=null)dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE|WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        query.postDelayed(()->{if(dialog.isShowing()){InputMethodManager im=(InputMethodManager)getSystemService(Context.INPUT_METHOD_SERVICE);if(im!=null)im.showSoftInput(query,InputMethodManager.SHOW_IMPLICIT);}},200);
    }
    private void sendSearch(EditText query,AlertDialog dialog,boolean enter){
        if(!available()){notConnected();return;}
        String original=query.getText().toString();
        String text=KeyboardText.unaccent(original);
        final java.util.List<HidReportCodec.Report> reports;
        try{reports=KeyboardText.encode(text,enter);}
        catch(IllegalArgumentException e){query.setError(e.getMessage());return;}
        if(!text.equals(original)){
            new AlertDialog.Builder(this).setTitle("Enviar sem acentos?")
                .setMessage("O teclado Bluetooth não transmite acentos diretamente. O texto enviado será:\n"+text)
                .setNegativeButton("Cancelar",null).setPositiveButton("Enviar",(d,w)->dispatchSearch(reports,query,dialog)).show();
        }else dispatchSearch(reports,query,dialog);
    }
    private void dispatchSearch(java.util.List<HidReportCodec.Report> reports,EditText query,AlertDialog dialog){
        BtHidController controller=bluetooth;
        if(controller==null||!controller.isReady()){notConnected();return;}
        boolean accepted=controller.typeReports(reports,ok->{
            if(!destroyed)Toast.makeText(this,ok?"Texto enviado por Bluetooth. Confira a tela da TV.":"Envio interrompido. Confira o texto na TV antes de tentar novamente.",Toast.LENGTH_LONG).show();
        });
        if(!accepted){Toast.makeText(this,"Aguarde o comando atual e tente enviar novamente.",Toast.LENGTH_SHORT).show();return;}
        InputMethodManager im=(InputMethodManager)getSystemService(Context.INPUT_METHOD_SERVICE);
        if(im!=null)im.hideSoftInputFromWindow(query.getWindowToken(),0);dialog.dismiss();
        Toast.makeText(this,"Enviando texto à TV…",Toast.LENGTH_SHORT).show();
    }
    private void startAuto(boolean interactive){
        if(destroyed)return;
        prefs.edit().putBoolean("bt_auto",true).apply();
        if(bluetooth==null)bluetooth=new BtHidController(this);
        bluetooth.startAuto(interactive);
    }
    private void releaseConnection(boolean forget){
        BtHidController old=bluetooth;bluetooth=null;if(old!=null)old.close();
        if(!destroyed){SharedPreferences.Editor editor=prefs.edit().putBoolean("bt_auto",false);if(forget)editor.remove("bt_last_tv");editor.apply();
            onDisconnected("Desconectado. Toque em Conectar automaticamente.");
        }
    }
    private void onDisconnected(String message){ready=false;detail=message;status.setText("● Desconectado");status.setTextColor(MUTED);connect.setVisibility(View.VISIBLE);}
    void onBluetoothStatus(BtHidController source,String message,boolean connected){
        if(destroyed||bluetooth!=source)return;
        ready=connected;detail=message;
        if(ready){status.setText("● Conectado à TV");status.setTextColor(TEAL);connect.setVisibility(View.GONE);}
        else{
            boolean waiting=prefs.getBoolean("bt_auto",false)&&message.startsWith("Aguardando");
            String shortMessage=waiting?"● Aguardando a TV":message;
            status.setText(shortMessage);status.setTextColor(MUTED);connect.setVisibility(View.VISIBLE);
        }
    }
    private void connectionOptions(){
        final LinearLayout choices=vertical();choices.setPadding(dp(16),dp(6),dp(16),dp(6));
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Conexão Bluetooth").setView(choices).setNegativeButton("Fechar",null).create();
        TextView information=label(detail,17,WHITE,false);add(choices,information);gap(choices,10);
        add(choices,button("Escolher TV / parear",TEAL,BG,20,62,()->{dialog.dismiss();releaseConnection(true);startAuto(true);}));
        gap(choices,8);
        add(choices,button("Desconectar",PANEL,WHITE,20,58,()->{dialog.dismiss();releaseConnection(false);}));
        add(choices,label("A reconexão automática funciona enquanto o aplicativo está aberto.",16,MUTED,false));dialog.show();
    }
    @Override protected void onResume(){
        super.onResume();
        if(prefs==null)return;
        if(bluetooth!=null)bluetooth.setForeground(true);
        else if(prefs.getBoolean("bt_auto",false)&&!prefs.getString("bt_last_tv","").isEmpty())startAuto(false);
    }
    @Override protected void onPause(){if(voice!=null)voice.close();if(bluetooth!=null)bluetooth.setForeground(false);super.onPause();}
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] results){super.onRequestPermissionsResult(request,permissions,results);
        if(request==VOICE_PERMISSION){
            if(results.length>0&&results[0]==PackageManager.PERMISSION_GRANTED)startVoice();
            else Toast.makeText(this,"Permita o microfone para usar comandos de voz. Os botões continuam funcionando.",Toast.LENGTH_LONG).show();
            return;
        }
        if(bluetooth!=null)bluetooth.onPermissions(request);}
    @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(bluetooth!=null)bluetooth.onActivityResult(request,result);}
    @Override protected void onDestroy(){destroyed=true;if(voice!=null)voice.close();releaseConnection(false);super.onDestroy();}
}
