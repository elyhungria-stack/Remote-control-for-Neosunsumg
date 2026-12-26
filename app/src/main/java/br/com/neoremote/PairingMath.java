package br.com.neoremote;

import java.security.MessageDigest;
import java.security.interfaces.RSAPublicKey;
import java.math.BigInteger;
import java.util.Arrays;

final class PairingMath {
    static byte[] unsigned(BigInteger value){byte[] b=value.toByteArray();return b.length>1&&b[0]==0?Arrays.copyOfRange(b,1,b.length):b;}
    static byte[] secret(RSAPublicKey client, RSAPublicKey server, String code) throws Exception {
        if(!code.matches("[0-9A-Fa-f]{6}"))throw new IllegalArgumentException("Digite os seis caracteres exibidos na TV.");
        byte[] c=new byte[3]; for(int i=0;i<3;i++)c[i]=(byte)Integer.parseInt(code.substring(2*i,2*i+2),16);
        MessageDigest hash=MessageDigest.getInstance("SHA-256");
        hash.update(unsigned(client.getModulus())); hash.update(unsigned(client.getPublicExponent()));
        hash.update(unsigned(server.getModulus())); hash.update(unsigned(server.getPublicExponent()));
        hash.update(c,1,2); byte[] result=hash.digest();
        if(result[0]!=c[0])throw new IllegalArgumentException("Código incorreto ou de outra TV. Confira na tela.");
        return result;
    }
}
