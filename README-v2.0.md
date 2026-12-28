# NeoRemote 2.0 — Pesquisa
Based on the functional Bluetooth-only 1.9. Touchpad taps still click; removed the redundant CLICAR button as reported not functional; replaced it with PESQUISAR.
1. Connect to the TV (as in 1.9).
2. With the touchpad, select the TV's search text box. Tap PESQUISAR on the phone to open its native keyboard. Type the search and tap ENVIAR TEXTO or ENVIAR E PESQUISAR (the latter includes Enter).
3. The app sends real Bluetooth HID keyboard reports, with press/release and a short gap for repeated letters. It validates the entire text first, supports up to 100 characters, and interrupts the batch on a transport failure or on leaving the app.
4. Physical HID cannot inject arbitrary Unicode. The app asks consent before removing accents; unsupported characters are rejected. Symbols follow US keyboard layout and may vary on the TV's own configured keyboard.
5. HOME/VOLTAR, power, volume, mouse, connection and descriptor are based on the functional 1.9. The new keyboard reception and Enter must be confirmed on the physical TV. The app does not promise to change the currently focused TV field or automatically launch a search app.
