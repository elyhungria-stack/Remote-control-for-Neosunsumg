package br.com.neoremote;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;

/** Encode actual standard USB keyboard input reports (physical US keyboard layout). */
final class KeyboardText {
    static final int MAX_CHARS=100;
    private static final String PLAIN="1234567890-=[]\\;',./`";
    private static final String SHIFTED="!@#$%^&*()_+{}|:\"<>?~";
    // US keyboard usages (digits, minus, equals, brackets, backslash, semicolon, quote, comma, period, slash, grave).
    private static final int[] USAGES={0x1e,0x1f,0x20,0x21,0x22,0x23,0x24,0x25,0x26,0x27,0x2d,0x2e,0x2f,0x30,0x31,0x33,0x34,0x36,0x37,0x38,0x35};
    static String unaccent(String text){
        return Normalizer.normalize(text,Normalizer.Form.NFD).replaceAll("\\p{M}","");
    }
    static HidReportCodec.Report character(char c){
        if(c>='a'&&c<='z')return HidReportCodec.keyboardModified(0,0x04+c-'a');
        if(c>='A'&&c<='Z')return HidReportCodec.keyboardModified(2,0x04+c-'A');
        if(c==' ')return HidReportCodec.keyboardModified(0,0x2c);
        int i=PLAIN.indexOf(c);if(i>=0)return HidReportCodec.keyboardModified(0,USAGES[i]);
        i=SHIFTED.indexOf(c);if(i>=0)return HidReportCodec.keyboardModified(2,USAGES[i]);
        return null;
    }
    static List<HidReportCodec.Report> encode(String text,boolean enter){
        if(text==null||text.isEmpty()||text.length()>MAX_CHARS)throw new IllegalArgumentException("Digite de 1 a "+MAX_CHARS+" caracteres.");
        ArrayList<HidReportCodec.Report> reports=new ArrayList<>();
        for(int i=0;i<text.length();i++){
            HidReportCodec.Report r=character(text.charAt(i));
            if(r==null)throw new IllegalArgumentException("Este teclado Bluetooth não aceita todos os caracteres digitados. Use letras, números, espaços e símbolos básicos.");
            reports.add(r);
        }
        if(enter)reports.add(HidReportCodec.keyboardModified(0,0x28));
        return reports;
    }
}
