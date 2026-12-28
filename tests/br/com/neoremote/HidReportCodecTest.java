package br.com.neoremote;
import java.util.Arrays;
public final class HidReportCodecTest {
    private static int count;
    private static void check(boolean b){if(!b)throw new AssertionError("HID test "+(count+1));count++;}
    public static void main(String[] args){
        int[] code={19,20,21,22,23,7,8,16};
        int[] usage={0x52,0x51,0x50,0x4f,0x28,0x27,0x1e,0x26};
        for(int i=0;i<code.length;i++){HidReportCodec.Report r=HidReportCodec.key(code[i]);check(r.id==1&&r.bytes.length==8&&(r.bytes[2]&255)==usage[i]);}
        check(Arrays.equals(HidReportCodec.key(24).bytes,new byte[]{(byte)0xe9,0}));
        check(Arrays.equals(HidReportCodec.key(4).bytes,new byte[]{0x24,0x02}));
        check(Arrays.equals(HidReportCodec.key(3).bytes,new byte[]{0x23,0x02}));
        check(Arrays.equals(HidReportCodec.mouse(9,200,-200,0),new byte[]{1,127,-127,0}));
        check(Arrays.equals(HidReportCodec.mouse(0,10,-15,0),new byte[]{0,10,-15,0}));
        check(HidReportCodec.key(178)==null);
        check(HidReportCodec.neutral(1).length==8&&HidReportCodec.neutral(2).length==4&&HidReportCodec.neutral(3).length==2&&HidReportCodec.neutral(4)==null);
        // Regression: preserve exact working 1.7 consumer and mouse reports.
        check(Arrays.equals(HidReportCodec.key(25).bytes,new byte[]{(byte)0xea,0}));
        check(Arrays.equals(HidReportCodec.key(26).bytes,new byte[]{0x30,0}));
        check(Arrays.equals(HidReportCodec.key(82).bytes,new byte[]{0x40,0}));
        check(Arrays.equals(HidReportCodec.mouse(1,0,0,0),new byte[]{1,0,0,0}));
        check(Arrays.equals(HidReportCodec.neutral(2),new byte[4]));
        check(Arrays.equals(HidReportCodec.rightClick().bytes,new byte[]{2,0,0,0}));
        check(Arrays.equals(HidReportCodec.homeShortcut().bytes,new byte[]{8,0,0x28,0,0,0,0,0}));
        int[] menuCode={19,20,21,22,23};int[] menuUsage={0x42,0x43,0x44,0x45,0x41};
        for(int i=0;i<menuCode.length;i++)check(Arrays.equals(HidReportCodec.menuNavigation(menuCode[i]).bytes,new byte[]{(byte)menuUsage[i],0}));
        int[] colorCode={183,184,185,186};int[] colorUsage={0x69,0x6a,0x6c,0x6b};
        for(int i=0;i<colorCode.length;i++)check(Arrays.equals(HidReportCodec.key(colorCode[i]).bytes,new byte[]{(byte)colorUsage[i],0}));
        check(Arrays.equals(HidReportCodec.key(86).bytes,new byte[]{(byte)0xb7,0}));
        check(Arrays.equals(HidReportCodec.key(87).bytes,new byte[]{(byte)0xb5,0}));
        check(Arrays.equals(HidReportCodec.key(88).bytes,new byte[]{(byte)0xb6,0}));
        // Parse HID short items and check report lengths are consistent with the encoder.
        int size=0,n=0,id=0;int[] bits=new int[4];byte[] descriptor=HidReportCodec.DESCRIPTOR;
        for(int i=0;i<descriptor.length;){int prefix=descriptor[i++]&255;int len=prefix&3;if(len==3)len=4;int val=0;for(int j=0;j<len;j++)val|=(descriptor[i++]&255)<<(8*j);int type=prefix&0xfc;
            if(type==0x74)size=val;if(type==0x94)n=val;if(type==0x84)id=val;if(type==0x80)bits[id]+=size*n;}
        check(bits[1]==64&&bits[2]==32&&bits[3]==16);
        System.out.println("Bluetooth HID: "+count+" verificações aprovadas.");
    }
}
