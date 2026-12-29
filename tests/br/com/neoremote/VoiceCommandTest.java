package br.com.neoremote;
public final class VoiceCommandTest {
    private static int passed;
    static void check(String words,VoiceCommand.Action action,String text){
        VoiceCommand parsed=VoiceCommand.parse(words);
        if(parsed.action!=action||!parsed.text.equals(text))throw new AssertionError(words+": "+parsed.action+" "+parsed.text);
        passed++;
    }
    public static void main(String[] args){
        check("Aumentar volume",VoiceCommand.Action.VOLUME_UP,"");
        check("Aumente o volume!",VoiceCommand.Action.VOLUME_UP,"");
        check("Por favor, aumentar o volume.",VoiceCommand.Action.VOLUME_UP,"");
        check("volume mais",VoiceCommand.Action.VOLUME_UP,"");
        check("volume +",VoiceCommand.Action.VOLUME_UP,"");
        check("volume -",VoiceCommand.Action.VOLUME_DOWN,"");
        check("volume −",VoiceCommand.Action.VOLUME_DOWN,"");
        check("Diminuir volume",VoiceCommand.Action.VOLUME_DOWN,"");
        check("Abaixe o volume, por favor",VoiceCommand.Action.VOLUME_DOWN,"");
        check("Ligar a televisão",VoiceCommand.Action.POWER,"");
        check("Desligar televisão!",VoiceCommand.Action.POWER,"");
        check("desligue a TV",VoiceCommand.Action.POWER,"");
        check("Voltar",VoiceCommand.Action.BACK,"");
        check("INÍCIO",VoiceCommand.Action.BACK,"");
        check("Clicar",VoiceCommand.Action.CLICK,"");
        check("Selecionar",VoiceCommand.Action.CLICK,"");
        check("Pesquisar música",VoiceCommand.Action.SEARCH,"música");
        check("Pesquise por Roberto Carlos",VoiceCommand.Action.SEARCH,"Roberto Carlos");
        check("buscar notícias",VoiceCommand.Action.SEARCH,"notícias");
        check("Digite Olá mãe",VoiceCommand.Action.TYPE,"Olá mãe");
        check("digitar por favor",VoiceCommand.Action.TYPE,"por favor");
        check("não desligar televisão",VoiceCommand.Action.UNKNOWN,"");
        check("Eu quero falar sobre desligar televisão",VoiceCommand.Action.UNKNOWN,"");
        check("aumente o volume e desligue",VoiceCommand.Action.UNKNOWN,"");
        check("pesquisar",VoiceCommand.Action.UNKNOWN,"");
        check("música",VoiceCommand.Action.UNKNOWN,"");
        check("",VoiceCommand.Action.UNKNOWN,"");
        check(null,VoiceCommand.Action.UNKNOWN,"");
        check("digitar "+"x".repeat(101),VoiceCommand.Action.UNKNOWN,"");
        System.out.println("Portuguese voice commands: "+passed+" verifications passed.");
    }
}
