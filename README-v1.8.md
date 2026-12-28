# NeoRemote 1.8 Acessível

Nova tela com botões de alto contraste, letras grandes, vibração nativa, touchpad grande, volume, desligar, menu, HOME, voltar, reprodução e teclas coloridas. Sem botões de troca de canais (receptor de parabólica separado). Teclado numérico e Wi-Fi recolhíveis.

## Uso
1. Encerre a versão 1.7 para que ela libere o perfil HID. Abra a 1.8. Toque **Conectar automaticamente** e autorize dispositivos próximos. Escolha a TV já pareada, ou faça o pareamento na TV.
2. O app guarda localmente o endereço da TV selecionada (não envia dados). Com o app aberto, tenta reconectar a cada 15 s quando o vínculo cai. Ao reabrir o app, tenta reconectar se o modo foi ativado. Desconectar desativa a opção. Bluetooth deve estar ligado e a TV deve aceitar reconexão HID; o Android pode cancelar o perfil no segundo plano. O modo não liga a TV.
3. Os relatórios HID para os comandos confirmados pelo proprietário (volume, desligar, menu e mouse) e o descritor são os mesmos da 1.7. Controle por Bluetooth físico precisa ser retestado na nova versão.
4. Setas por padrão movem cursor; OK faz clique. Em Configurações, teste navegação HID de menu ou teclado, além das alternativas Home e Voltar. O atalho HOME Meta+Enter é conhecido no Android, mas experimental neste firmware. As teclas A/B/C/D enviam usos HID de cor padronizados; mídia depende da TV/app.
5. Entradas lista HOME, HDMI1, HDMI2, AV. HDMI/AV são seleção assistida pela interface visível na TV, via touchpad. Não há confirmação de comando Bluetooth direto de AV/HDMI. HOME tenta o atalho configurado.
6. A versão 1.8 é um app separado; a 1.7 fica intacta. Wi-Fi permanece em Configurações.

## Validação
Testes locais do protocolo, regressões de relatórios HID e testes de instalação em emulador. Não é possível simular o pareamento Bluetooth da NeoSanSung física no emulador.
