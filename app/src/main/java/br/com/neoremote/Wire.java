package br.com.neoremote;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Minimal bounded protobuf codec for the wire fields used by Remote v2. */
final class Wire {
    static final int LIMIT = 1024 * 1024;
    static byte[] v(long n) { if(n<0) throw new IllegalArgumentException(); ByteArrayOutputStream b=new ByteArrayOutputStream(); while(n>127){ b.write((int)n&127|128); n>>>=7;} b.write((int)n); return b.toByteArray(); }
    static long readV(InputStream in) throws IOException {long n=0; for(int i=0;i<10;i++){int b=in.read(); if(b<0)throw new EOFException("Fim da conexão"); if(i==9 && (b&254)!=0)throw new IOException("Varint inválido"); n|=(long)(b&127)<<(i*7); if((b&128)==0)return n;} throw new IOException("Varint inválido");}
    static byte[] join(byte[]... parts){ByteArrayOutputStream out=new ByteArrayOutputStream(); for(byte[] p:parts)out.write(p,0,p.length); return out.toByteArray();}
    static byte[] num(int field,long value){return join(v((long)field<<3),v(value));}
    static byte[] bytes(int field,byte[] value){return join(v(((long)field<<3)|2),v(value.length),value);}
    static byte[] str(int field,String text){return bytes(field,text.getBytes(StandardCharsets.UTF_8));}
    static byte[] readExact(InputStream in,int count)throws IOException{byte[] b=new byte[count];int pos=0;while(pos<count){int n=in.read(b,pos,count-pos);if(n<0)throw new EOFException("Conexão encerrada");pos+=n;}return b;}
    static byte[] readFrame(InputStream in)throws IOException{long len=readV(in);if(len<0||len>LIMIT)throw new IOException("Mensagem fora do limite");return readExact(in,(int)len);}
    static void frame(OutputStream out,byte[] b)throws IOException{if(b.length>LIMIT)throw new IOException("Mensagem fora do limite");out.write(v(b.length));out.write(b);out.flush();}
    static final class Message {
        final Map<Integer,Long> numbers=new HashMap<>(); final Map<Integer,byte[]> data=new HashMap<>();
        long n(int f){return numbers.getOrDefault(f,0L);} boolean has(int f){return numbers.containsKey(f)||data.containsKey(f);} byte[] b(int f){return data.getOrDefault(f,new byte[0]);}
        String s(int f){return new String(b(f),StandardCharsets.UTF_8);} Message m(int f)throws IOException{return parse(b(f));}
    }
    static Message parse(byte[] bytes)throws IOException{Message m=new Message(); ByteArrayInputStream in=new ByteArrayInputStream(bytes);while(in.available()>0){long tag=readV(in);int field=(int)(tag>>>3), type=(int)(tag&7);if(field<=0)throw new IOException("Campo inválido");if(type==0)m.numbers.put(field,readV(in));else if(type==2){long len=readV(in);if(len<0||len>in.available()||len>LIMIT)throw new IOException("Campo truncado");m.data.put(field,readExact(in,(int)len));}else if(type==1)readExact(in,8);else if(type==5)readExact(in,4);else throw new IOException("Tipo de campo não suportado");}return m;}
    static byte[] pairing(int field,byte[] content){return join(num(1,2),num(2,200),bytes(field,content));}
    static byte[] key(int code){return bytes(10,join(num(1,code),num(2,3)));}
    static byte[] encoding(){return join(num(1,3),num(2,6));}
    static byte[] options(){return pairing(20,join(bytes(1,encoding()),num(3,1)));}
    static byte[] configuration(){return pairing(30,join(bytes(1,encoding()),num(2,1)));}
}
