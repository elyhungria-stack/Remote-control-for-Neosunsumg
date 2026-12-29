package br.com.neoremote;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.function.Consumer;

/** One intentional speech command; the microphone button is the only visible listening UI. */
final class VoiceInput {
    static final String IDLE="COMANDO DE VOZ";
    static final String LISTENING="OUVINDO…";
    static final String PROCESSING="RECONHECENDO…";
    private final MainActivity activity;
    private final Consumer<VoiceCommand> receiver;
    private final Consumer<String> state;
    private final Handler main=new Handler(Looper.getMainLooper());
    private SpeechRecognizer recognizer;
    private boolean listening;
    private final Runnable timeout=()->failed("Não ouvi um comando. Tente novamente.");
    VoiceInput(MainActivity activity,Consumer<VoiceCommand> receiver,Consumer<String> state){
        this.activity=activity;this.receiver=receiver;this.state=state;
    }
    boolean isActive(){return listening;}
    void open(){
        if(listening)return;
        listening=true;
        state.accept(LISTENING);
        try{
            if(!SpeechRecognizer.isRecognitionAvailable(activity)){
                failed("Reconhecimento de voz indisponível neste celular.");
                return;
            }
            final SpeechRecognizer session=SpeechRecognizer.createSpeechRecognizer(activity);
            recognizer=session;
            session.setRecognitionListener(new RecognitionListener(){
                private boolean active(){return listening&&recognizer==session;}
                public void onReadyForSpeech(Bundle params){if(active())state.accept(LISTENING);}
                public void onBeginningOfSpeech(){if(active())state.accept(LISTENING);}
                public void onRmsChanged(float rms){}
                public void onBufferReceived(byte[] buffer){}
                public void onEndOfSpeech(){if(active())state.accept(PROCESSING);}
                public void onError(int error){
                    if(!active())return;
                    String message;
                    switch(error){
                        case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS:message="Permita o uso do microfone nas configurações.";break;
                        case SpeechRecognizer.ERROR_NETWORK:case SpeechRecognizer.ERROR_NETWORK_TIMEOUT:message="O serviço de voz não conseguiu acessar a rede.";break;
                        case SpeechRecognizer.ERROR_NO_MATCH:case SpeechRecognizer.ERROR_SPEECH_TIMEOUT:message="Não entendi. Tente novamente.";break;
                        default:message="Não foi possível reconhecer a voz. Tente novamente.";
                    }
                    failed(message);
                }
                public void onResults(Bundle results){
                    if(!active())return;
                    ArrayList<String> choices=results==null?null:results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    String words=choices==null||choices.isEmpty()?"":choices.get(0);
                    VoiceCommand command=VoiceCommand.parse(words);
                    if(command.action==VoiceCommand.Action.UNKNOWN){failed("Não reconheci o comando.");return;}
                    // Release the microphone and restore the button before sending the existing HID command.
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
            if(listening&&recognizer==session)main.postDelayed(timeout,18000);
        }catch(Exception e){failed("O serviço de voz não pôde ser iniciado.");}
    }
    private void failed(String message){if(!listening)return;close();Toast.makeText(activity,message,Toast.LENGTH_SHORT).show();}
    void close(){
        main.removeCallbacks(timeout);
        boolean wasListening=listening;listening=false;
        SpeechRecognizer old=recognizer;recognizer=null;
        if(old!=null){try{old.cancel();}catch(Exception ignored){}try{old.destroy();}catch(Exception ignored){}}
        if(wasListening)state.accept(IDLE);
    }
}
