# Neo Remote — versão 0.2

Aplicativo experimental para o Galaxy M54, para controlar a NeoSanSung de 43 polegadas pela rede Wi-Fi. Não é um aplicativo da Samsung ou da fabricante da TV.

## O que esta versão implementa

- Descoberta mDNS do serviço `_androidtvremote2._tcp` (Android TV Remote v2).
- IP manual para TVs que não apareceram na busca automática.
- Diagnóstico das portas 6466 (controle), 6467 (pareamento) e 5555 (indicador de ADB clássico, somente diagnóstico).
- Pareamento por código hexadecimal apresentado na televisão; conexão TLS por certificado e verificação da identidade do aparelho em reconexões. A chave privada é criada no Android Keystore, não é transmitida. O certificado do servidor é aceito provisoriamente no pareamento; o código da TV autentica a sessão antes de gravar a impressão digital.
- Teclas Android reais: ligar/desligar (quando suportado), entrada, início, voltar, setas, OK, menu, volume, canais, números e reprodução. Os botões permanecem desativados até a sessão ser iniciada pela TV.
- Nenhuma conta, serviço externo, permissão de root ou envio de dados à nuvem. Apenas conexão com IP privado local. Não abre portas no roteador nem ativa ADB.

## Limitações importantes

- O modelo exato, a versão do Android e o protocolo da NeoSanSung ainda não foram identificados. O M54 não contém emissor infravermelho. O aplicativo não adiciona esse hardware.
- Esta versão controla apenas aparelhos compatíveis com Android TV Remote v2 e que aceitem o pareamento. Uma Play Store na TV, por si só, não prova essa compatibilidade. O Google TV não encontrou a televisão anteriormente. Inserir o IP pode contornar uma falha de descoberta, mas não a ausência do serviço.
- ADB é apenas diagnosticado. Se o serviço v2 não estiver disponível, não há controle funcional nesta versão; será preciso investigar a TV e possivelmente criar um receptor nela ou obter um controle IR compatível. Não habilite depuração ou encaminhamento de portas sem necessidade.
- O botão de energia envia uma tecla quando a conexão está ativa; ligar depois de um desligamento completo pode ser impossível por Wi-Fi. Teclas de canais/entradas podem depender do fabricante.
- O núcleo Java foi testado com mensagens e uma TV simulada (23 verificações). Não foi testado numa NeoSanSung real. A interface Android, o Android Keystore, a descoberta mDNS e a negociação TLS também precisam de compilação e teste em aparelho real. O ambiente Codex usado na criação não contém SDK Android ou Gradle: nenhum APK foi gerado nesta entrega.

## Compilar (PC)

1. Instale Android Studio com JDK 17, SDK Platform 35 e Build Tools 35.0.0.
2. Abra a pasta `NeoRemote`, sincronize o projeto Gradle. Use Gradle 8.9 (não incluído) e Android Gradle Plugin 8.7.3.
3. No Android Studio: Build → Generate App Bundles or APKs → Generate APKs. Alternativamente, com Gradle 8.9 instalado, execute `gradle :app:assembleDebug`.
4. O APK de testes estará em `app/build/outputs/apk/debug/app-debug.apk`. Instale somente o APK que você próprio compilou ou obteve de fonte confiável. Ele usa a assinatura de depuração, não é publicação definitiva.

Também há um workflow manual preparado em `.github/workflows/android.yml`: caso deseje compilar no GitHub sem instalar Android Studio, crie ou use um repositório privado, copie o conteúdo de `NeoRemote` para a raiz, e execute Actions → Compilar Neo Remote → Run workflow. O APK aparecerá como artefato se a etapa de build for bem-sucedida. A versão no GitHub inclui compilação automática ao enviar mudanças relevantes à branch main.

Para executar os testes independentes da interface: `bash tests/run.sh` (JDK 17+).

## Testar na televisão real

1. Ligue a TV pelo botão físico se necessário. Mantenha a TV e o M54 na mesma rede doméstica (não na rede de visitantes).
2. Abra Neo Remote, toque em Buscar TV. Se ela aparecer, selecione. Caso contrário, consulte os dispositivos conectados no aplicativo/página do seu roteador ou, com mouse USB conectado à TV, procure o IP nas configurações de rede.
3. Digite o IP da TV e escolha Testar IP. Registre o resultado das três portas. Portas abertas não provam compatibilidade; fechadas podem indicar serviço inexistente, TV desligada ou isolamento de rede.
4. Se 6466/6467 responderem, toque em Parear com código. Confirme que o código aparece na SUA TV. Digite os seis caracteres e aguarde o indicador Conectado.
5. Teste OK, setas, Vol+ e Início. Para conexões seguintes, use Conectar no mesmo IP. Alteração de IP ou certificado exige novo pareamento.
6. Se falhar, envie a captura do diagnóstico, foto da etiqueta (pode ocultar número de série) e, se possível, Configurações → Sobre da TV. Não envie senhas ou códigos de pareamento.

## Referências técnicas

Implementação independente em Java, usando os campos do protocolo documentados publicamente:
- https://github.com/tronikos/androidtvremote2 (referência comunitária, Remote v2)
- https://github.com/kud/androidtv-remote/blob/main/src/pairing/pairingmessage.proto (campos de pareamento)
- https://android.googlesource.com/platform/external/google-tv-pairing-protocol/ (Polo)
- https://support.google.com/androidtv/answer/6122465?hl=pt-BR (procedimento de controle virtual)


## Versão 0.2

Pacote com o nome Controle NeoSanSung, versão Android release sem depuração, assinado para teste pelos esquemas v1, v2 e v3; inclui verificação de alinhamento e teste de instalação/inicialização em emulador no CI. A assinatura continua sendo uma chave de testes (não é uma publicação na Play Store). Se a versão anterior tiver sido instalada com uma chave diferente, poderá ser necessário desinstalá-la antes de instalar esta. A compatibilidade real depende da TV.
