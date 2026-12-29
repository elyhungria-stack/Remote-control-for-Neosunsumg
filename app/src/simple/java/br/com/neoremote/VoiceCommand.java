package br.com.neoremote;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Accept explicit Portuguese commands only; never infer a command from unrelated speech. */
final class VoiceCommand {
    enum Action { VOLUME_UP, VOLUME_DOWN, POWER, BACK, CLICK, TYPE, SEARCH, UNKNOWN }
    final Action action;
    final String text;
    private VoiceCommand(Action action,String text){this.action=action;this.text=text;}
    private static VoiceCommand of(Action action){return new VoiceCommand(action,"");}
    private static final Pattern DICTATION=Pattern.compile("^(pesquisar|pesquise|buscar|busque|digitar|digite)\\s+(.+)$",Pattern.CASE_INSENSITIVE|Pattern.UNICODE_CASE);
    static VoiceCommand parse(String raw){
        if(raw==null)return of(Action.UNKNOWN);
        String phrase=raw.trim().replaceAll("(?iu)^por favor[, ]+","").trim();
        if(phrase.isEmpty())return of(Action.UNKNOWN);
        String normalized=KeyboardText.unaccent(phrase).toLowerCase(Locale.ROOT)
            .replaceAll("[.!?,;:]+"," ").replaceAll("\\s+"," ").trim()
            .replaceAll(" por favor$","").trim();
        switch(normalized){
            case "aumentar volume":case "aumentar o volume":case "aumente o volume":case "aumente volume":
            case "volume +":case "volume mais":case "mais volume":case "aumentar som":case "aumenta o volume":
                return of(Action.VOLUME_UP);
            case "diminuir volume":case "diminuir o volume":case "diminua o volume":case "diminua volume":
            case "volume -":case "volume −":case "volume menos":case "menos volume":case "baixar volume":case "baixar o volume":
            case "abaixar o volume":case "abaixe o volume":case "abaixa o volume":
                return of(Action.VOLUME_DOWN);
            case "desligar televisao":case "desligar a televisao":case "desligar tv":case "desligar a tv":
            case "desligue a tv":case "desligue a televisao":case "desligar":
            case "ligar televisao":case "ligar a televisao":case "ligar tv":case "ligar a tv":case "ligar":
                return of(Action.POWER);
            case "voltar":case "volte":case "home":case "inicio":case "voltar para o inicio":case "voltar ao inicio":
                return of(Action.BACK);
            case "clicar":case "clique":case "selecionar":case "selecione":case "confirmar":case "confirme":
                return of(Action.CLICK);
            default:break;
        }
        Matcher m=DICTATION.matcher(phrase);
        if(m.matches()){
            String verb=m.group(1).toLowerCase(Locale.ROOT);
            boolean search=!(verb.equals("digitar")||verb.equals("digite"));
            String text=m.group(2).trim();
            if(search)text=text.replaceFirst("(?iu)^por\\s+","");
            if(!text.isEmpty()&&text.length()<=KeyboardText.MAX_CHARS)return new VoiceCommand(search?Action.SEARCH:Action.TYPE,text);
        }
        return of(Action.UNKNOWN);
    }
}
