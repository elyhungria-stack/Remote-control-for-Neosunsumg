# NeoRemote 2.2 — Comandos de voz
Mantém os controles da versão 2.1: Bluetooth HID, power, volume, HOME/VOLTAR, clique, movimento, toque prolongado com teclado, reconexão automática.
- Toque em COMANDO DE VOZ e autorize o microfone na primeira vez. Fale um comando em português brasileiro. A escuta termina ao reconhecer, cancelar, atingir o limite de 18 segundos ou sair da tela.
- Comandos: “aumentar volume”, “diminuir volume”, “desligar televisão”, “ligar televisão”, “voltar”, “clicar”.
- Ligação/desligamento envia a mesma tecla power da versão 2.1; a TV precisa permanecer acessível por Bluetooth para recebê-la.
- Para pesquisa, selecione primeiro o campo na TV e fale “pesquisar” seguido do assunto. O texto e Enter são enviados pelo mesmo teclado HID da versão 2.1. “Digitar” seguido de texto envia sem Enter.
- Acentos exigem confirmação antes de remover; símbolos dependem do layout da TV. Textos acima de 100 caracteres e comandos desconhecidos são rejeitados.
- Usa o reconhecimento de voz do Android, que pode depender de conexão à internet e do serviço instalado no celular. NeoRemote não grava nem salva áudio e não escuta em segundo plano. O app não precisa de um receptor na TV.
- Os testes simulam a interpretação e os relatórios HID, e verificam instalação, interface e gestos no emulador. A recepção de voz e execução na TV física precisam ser verificadas nela.
