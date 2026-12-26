package br.com.neoremote;

import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import java.security.*;
import java.security.cert.*;
import java.net.*;
import java.math.BigInteger;
import java.util.Date;
import javax.net.ssl.*;
import javax.security.auth.x500.X500Principal;

final class TlsIdentity {
    private static final String ALIAS="neo_remote_client_v1";
    final PrivateKey key; final X509Certificate cert;
    TlsIdentity() throws Exception {
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
        if(!ks.containsAlias(ALIAS)){
            KeyPairGenerator gen=KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_RSA,"AndroidKeyStore");
            long now=System.currentTimeMillis();
            gen.initialize(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_SIGN|KeyProperties.PURPOSE_VERIFY|KeyProperties.PURPOSE_DECRYPT)
                    .setKeySize(2048).setDigests(KeyProperties.DIGEST_NONE,KeyProperties.DIGEST_SHA1,KeyProperties.DIGEST_SHA256,KeyProperties.DIGEST_SHA384,KeyProperties.DIGEST_SHA512)
                    .setSignaturePaddings(KeyProperties.SIGNATURE_PADDING_RSA_PKCS1,KeyProperties.SIGNATURE_PADDING_RSA_PSS)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_RSA_PKCS1)
                    .setCertificateSubject(new X500Principal("CN=Neo Remote"))
                    .setCertificateSerialNumber(BigInteger.valueOf(now))
                    .setCertificateNotBefore(new Date(now-86400000L)).setCertificateNotAfter(new Date(now+315360000000L)).build());gen.generateKeyPair();
        }
        key=(PrivateKey)ks.getKey(ALIAS,null);cert=(X509Certificate)ks.getCertificate(ALIAS);
    }
    static String fingerprint(X509Certificate c)throws Exception{byte[] h=MessageDigest.getInstance("SHA-256").digest(c.getEncoded());StringBuilder b=new StringBuilder();for(byte x:h)b.append(String.format(java.util.Locale.ROOT,"%02x",x&255));return b.toString();}
    SSLSocket connect(String ip,int port,String pin)throws Exception{
        if(port!=6466&&port!=6467)throw new IllegalArgumentException("Porta inválida");
        if(port==6466&&(pin==null||pin.isEmpty()))throw new CertificateException("Pareie a TV primeiro.");
        // Pairing is provisional until the displayed code is verified. On subsequent connections enforce the saved fingerprint.
        X509TrustManager trust=new X509TrustManager(){public X509Certificate[] getAcceptedIssuers(){return new X509Certificate[0];}public void checkClientTrusted(X509Certificate[] c,String t)throws CertificateException{throw new CertificateException("Não é um servidor");}public void checkServerTrusted(X509Certificate[] c,String t)throws CertificateException{if(c==null||c.length==0)throw new CertificateException("TV sem certificado");try{if(!(c[0].getPublicKey() instanceof java.security.interfaces.RSAPublicKey))throw new CertificateException("Certificado RSA esperado");if(pin!=null&&!pin.equals(fingerprint(c[0])))throw new CertificateException("A identidade da TV mudou. Pareie novamente somente se for sua TV.");}catch(Exception e){throw new CertificateException(e);}}};
        X509ExtendedKeyManager km=new X509ExtendedKeyManager(){
            private boolean rsa(String[] types){if(types==null)return false;for(String t:types)if(t!=null&&t.startsWith("RSA"))return true;return false;}
            public String[] getClientAliases(String t,Principal[] p){return rsa(new String[]{t})?new String[]{ALIAS}:null;}
            public String chooseClientAlias(String[] t,Principal[] p,Socket s){return rsa(t)?ALIAS:null;}
            public String chooseEngineClientAlias(String[] t,Principal[] p,SSLEngine e){return rsa(t)?ALIAS:null;}
            public String[] getServerAliases(String t,Principal[] p){return null;}
            public String chooseServerAlias(String t,Principal[] p,Socket s){return null;}
            public X509Certificate[] getCertificateChain(String a){return ALIAS.equals(a)?new X509Certificate[]{cert}:null;}
            public PrivateKey getPrivateKey(String a){return ALIAS.equals(a)?key:null;}
        };
        SSLContext tls=SSLContext.getInstance("TLS");tls.init(new KeyManager[]{km},new TrustManager[]{trust},new SecureRandom());
        Socket raw=new Socket();SSLSocket s=null;
        try{raw.connect(new InetSocketAddress(LocalNetwork.validate(ip),port),4500);s=(SSLSocket)tls.getSocketFactory().createSocket(raw,ip,port,true);s.setSoTimeout(15000);s.startHandshake();return s;}catch(Exception e){try{if(s!=null)s.close();else raw.close();}catch(Exception ignored){}throw e;}
    }
}
