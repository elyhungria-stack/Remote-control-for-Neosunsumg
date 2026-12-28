package br.com.neoremote;
import java.util.List;
public final class KeyboardTextTest {
    private static int count;
    private static void check(boolean condition){if(!condition)throw new AssertionError("Keyboard test "+(count+1));count++;}
    private static void verify(char c,int modifier,int usage){HidReportCodec.Report r=KeyboardText.character(c);check(r!=null&&r.id==1&&r.bytes.length==8&&(r.bytes[0]&255)==modifier&&(r.bytes[2]&255)==usage);}
    public static void main(String[] args){
        verify('a',0,4);verify('z',0,29);verify('A',2,4);verify('Z',2,29);
        verify('1',0,0x1e);verify('0',0,0x27);verify(' ',0,0x2c);
        verify('@',2,0x1f);verify('?',2,0x38);verify('-',0,0x2d);verify('.',0,0x37);
        verify('\\',0,0x31);verify('~',2,0x35);
        check(KeyboardText.unaccent("São João").equals("Sao Joao"));
        check(KeyboardText.character('é')==null);
        List<HidReportCodec.Report> r=KeyboardText.encode("Hello 123",true);
        check(r.size()==10&&(r.get(0).bytes[0]&255)==2&&(r.get(9).bytes[2]&255)==0x28);
        check(r.get(2).bytes[2]==r.get(3).bytes[2]); // repeated letters separated by neutral reports at transport
        check(KeyboardText.encode("a".repeat(100),true).size()==101);
        check(KeyboardText.encode("abc",false).size()==3);
        boolean invalid=false;try{KeyboardText.encode("🎬",false);}catch(IllegalArgumentException e){invalid=true;}check(invalid);
        invalid=false;try{KeyboardText.encode("a".repeat(101),false);}catch(IllegalArgumentException e){invalid=true;}check(invalid);
        System.out.println("Keyboard search: "+count+" verifications passed.");
    }
}
