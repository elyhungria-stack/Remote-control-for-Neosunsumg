package br.com.neoremote;

import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.view.View;
import java.util.ArrayList;
import java.util.function.Consumer;

/** Single, user-initiated listening session, kept inside the remote Activity. */
final class VoiceInput {
    private final MainActivity activity;
    private final Consumer<VoiceCommand> receiver;
    private final Handler main=new Handler(Looper.getMainLooper());
    private AlertDialog dialog;
    private SpeechRecognizer recognizer;
    private TextView status;
    private final Runnable timeout=()->failed("Não ouvi um comando. Toque em Tentar novamente.");
    VoiceInput(MainActivity activity,Consumer<VoiceCommand> receiver){this.activity=activity;this.receiver=receiver;}
    void open(){
        close();
        LinearLayout body=new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);
        int p=Math.round(20*activity.getResources().getDisplayMetrics().density);
        body.setPadding(p,p/2,p,p/2);
        status=new TextView(activity);status.setTextSize(24);status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        body.addView(status);
        TextView examples=new TextView(activity);examples.setTextSize(18);
        examples.setText("\nExemplos:\nAumentar volume\nDiminuir volume\nDesligar televisão\nVoltar\nClicar\nPesquisar música\n\nPara pesquisar, selecione o campo na TV antes de falar.");
        body.addView(examples);
        TextView info=new TextView(activity);info.setTextSize(14);info.setText("\nO microfone funciona só nesta tela. O serviço de voz do celular pode usar internet.");
        body.addView(info);
        android.widget.ScrollView scroll=new android.widget.ScrollView(activity);scroll.addView(body);
        dialog=new AlertDialog.Builder(activity).setTitle("Comando de voz").setView(scroll)
            .setNegativeButton("Fechar",null).setPositiveButton("Tentar novamente",null).create();
        dialog.setOnDismissListener(d->{stop();dialog=null;});
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->listen());
        listen();
    }
    private void listen(){
        if(dialog==null||!dialog.isShowing())return;
        stop();
        status.setText("Preparando microfone…");
        if(!SpeechRecognizer.isRecognitionAvailable(activity)){
            failed("Reconhecimento de voz indisponível neste celular. Use os controles manuais.");
            return;
        }
        try{
            final SpeechRecognizer session=SpeechRecognizer.createSpeechRecognizer(activity);
            recognizer=session;
            session.setRecognitionListener(new RecognitionListener(){
                private boolean active(){return recognizer==session&&dialog!=null&&dialog.isShowing();}
                public void onReadyForSpeech(Bundle params){if(active())status.setText("Ouvindo… fale um comando.");}
                public void onBeginningOfSpeech(){if(active())status.setText("Ouvindo…");}
                public void onRmsChanged(float rms){}
                public void onBufferReceived(byte[] buffer){}
                public void onEndOfSpeech(){if(active())status.setText("Reconhecendo…");}
                public void onError(int error){
                    if(!active())return;
                    String message;
                    switch(error){
                        case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS:message="Permita o uso do microfone nas configurações.";break;
                        case SpeechRecognizer.ERROR_NETWORK:case SpeechRecognizer.ERROR_NETWORK_TIMEOUT:message="O serviço de voz não conseguiu acessar a rede.";break;
                        case SpeechRecognizer.ERROR_NO_MATCH:case SpeechRecognizer.ERROR_SPEECH_TIMEOUT:message="Não consegui entender. Tente novamente.";break;
                        default:message="Não foi possível reconhecer a voz. Tente novamente ou use os controles.";
                    }
                    failed(message);
                }
                public void onResults(Bundle results){
                    if(!active())return;
                    ArrayList<String> choices=results==null?null:results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    String words=choices==null||choices.isEmpty()?"":choices.get(0);
                    VoiceCommand command=VoiceCommand.parse(words);
                    if(command.action==VoiceCommand.Action.UNKNOWN){failed("Não reconheci um comando. Tente novamente.");return;}
                    close();
                    receiver.accept(command);
                }
                public void onPartialResults(Bundle partial){}
                public void onEvent(int type,Bundle params){}
            });
            Intent intent=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE,"pt-BR");
            intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS,false);
            intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS,1);
            session.startListening(intent);
            main.postDelayed(timeout,18000);
        }catch(Exception e){failed("O serviço de voz não pôde ser iniciado. Use os controles manuais.");}
    }
    private void failed(String message){stop();if(dialog!=null&&dialog.isShowing())status.setText(message);}
    private void stop(){
        main.removeCallbacks(timeout);
        SpeechRecognizer old=recognizer;recognizer=null;
        if(old!=null){try{old.cancel();}catch(Exception ignored){}try{old.destroy();}catch(Exception ignored){}}
    }
    void close(){stop();AlertDialog old=dialog;dialog=null;if(old!=null)old.dismiss();}
}
