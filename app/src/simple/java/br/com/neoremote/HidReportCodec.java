package br.com.neoremote;

/** Bluetooth HID report-mode format: keyboard, relative mouse and consumer control. */
final class HidReportCodec {
    static final int KEYBOARD=1, MOUSE=2, CONSUMER=3;
    static final byte[] DESCRIPTOR=hex(
        "05 01 09 06 A1 01 85 01 05 07 19 E0 29 E7 15 00 25 01 75 01 95 08 81 02 "
        +"95 01 75 08 81 01 95 06 75 08 15 00 25 65 05 07 19 00 29 65 81 00 C0 "
        +"05 01 09 02 A1 01 85 02 09 01 A1 00 05 09 19 01 29 03 15 00 25 01 95 03 75 01 81 02 "
        +"95 01 75 05 81 01 05 01 09 30 09 31 09 38 15 81 25 7F 75 08 95 03 81 06 C0 C0 "
        +"05 0C 09 01 A1 01 85 03 15 00 26 FF 03 19 00 2A FF 03 75 10 95 01 81 00 C0");
    private static byte[] hex(String s){String[] v=s.split(" ");byte[] b=new byte[v.length];for(int i=0;i<v.length;i++)b[i]=(byte)Integer.parseInt(v[i],16);return b;}
    static final class Report {
        final int id; final byte[] bytes;
        Report(int id,byte[] bytes){this.id=id;this.bytes=bytes;}
    }
    private static Report keyboard(int usage){return keyboardModified(0,usage);}
    static Report keyboardModified(int modifiers,int usage){byte[] data=new byte[8];data[0]=(byte)modifiers;data[2]=(byte)usage;return new Report(KEYBOARD,data);}
    private static Report consumer(int usage){return new Report(CONSUMER,new byte[]{(byte)usage,(byte)(usage>>>8)});}
    static byte[] neutral(int id){switch(id){case KEYBOARD:return new byte[8];case MOUSE:return new byte[4];case CONSUMER:return new byte[2];default:return null;}}
    private static byte relative(int value){return (byte)Math.max(-127,Math.min(127,value));}
    static byte[] mouse(int buttons,int x,int y,int wheel){return new byte[]{(byte)(buttons&7),relative(x),relative(y),relative(wheel)};}
    static Report menuNavigation(int code){
        switch(code){case 19:return consumer(0x42);case 20:return consumer(0x43);case 21:return consumer(0x44);case 22:return consumer(0x45);case 23:return consumer(0x41);default:return null;}
    }
    static Report rightClick(){return new Report(MOUSE,mouse(2,0,0,0));}
    static Report escape(){return keyboard(0x29);}
    static Report menuEscape(){return consumer(0x46);}
    static Report homeShortcut(){byte[] data=new byte[8];data[0]=8;data[2]=0x28;return new Report(KEYBOARD,data);}
    static Report key(int code){
        if(code==7)return keyboard(0x27);
        if(code>=8&&code<=16)return keyboard(0x1e+code-8);
        switch(code){
            case 19:return keyboard(0x52);
            case 20:return keyboard(0x51);
            case 21:return keyboard(0x50);
            case 22:return keyboard(0x4f);
            case 23:return keyboard(0x28);
            case 3:return consumer(0x223);
            case 4:return consumer(0x224);
            case 24:return consumer(0xe9);
            case 25:return consumer(0xea);
            case 164:return consumer(0xe2);
            case 166:return consumer(0x9c);
            case 167:return consumer(0x9d);
            case 82:return consumer(0x40);
            case 85:return consumer(0xcd);
            case 89:return consumer(0xb4);
            case 90:return consumer(0xb3);
            case 26:return consumer(0x30);
            case 165:return consumer(0x60);
            case 86:return consumer(0xb7);
            case 87:return consumer(0xb5);
            case 88:return consumer(0xb6);
            case 183:return consumer(0x69);
            case 184:return consumer(0x6a);
            case 185:return consumer(0x6c);
            case 186:return consumer(0x6b);
            default:return null;
        }
    }
}
