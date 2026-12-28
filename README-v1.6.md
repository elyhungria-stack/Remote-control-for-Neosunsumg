# NeoRemote 1.6 — diagnóstico e alternativas Wisdom Share

Base: versão 1.4, mantendo as cores e os controles. Instalação paralela à 1.4.
Informe o IP privado da sua TV e selecione **Testar Wisdom Share (novo)**.
O diagnóstico consulta somente portas do IP informado. Recusas, timeouts e
portas abertas são distinguidos. Um WebSocket aberto não prova o controle.

- CVTE/Bytello: WebSocket local TCP 8125, eventos protobuf de teclas; caminho
  experimental sem fluxo de PIN. Caso a TV requeira credencial ou pareamento,
  o controle não é suportado nesta versão. Confirme o dispositivo e teste VOL+.
- CloudWalker: HTTP TCP 5511; exige resposta de identificação em GET /tvInfo
  antes de enviar teclas fixas para /input/?keycode=. Teste experimental.
- EShare / MHShare / MAXHUB: sondagem TCP de portas publicamente documentadas,
  apenas indícios. Não implementa protocolo proprietário nem pareamento UDP.
- ADB e demais protocolos anteriores permanecem disponíveis. Busca histórica
  da porta 5555 não é usada como confirmação da porta atual.
- Nenhum serviço é habilitado, não há contorno de autorização e nenhum
  encaminhamento de porta para a Internet. A compatibilidade da NeoSanSung
  LD-43 ainda depende do teste no aparelho físico.

Referências técnicas:
- https://github.com/amolood/Universal-Remote (MIT; referência para o formato
  de eventos CVTE, implementado de forma independente em Java)
- https://github.com/sethihq/baron-tv/blob/main/docs/baron-tv.md (uma TV Baron
  específica com firmware CloudWalker)
- https://eshare.app/doc/network-requirements-security-framework.html
- https://sgp-cstore-pub.maxhub.com/maxhub_global_public/upload/m40ux7ek/MAXHUB%20Share_Whitepaper_V1.5.pdf
- https://www.maxhub.com/us/maxhub_share/
