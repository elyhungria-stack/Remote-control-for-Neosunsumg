# NeoRemote 1.7 — Bluetooth HID

Android 9+ on the phone for Bluetooth mode; Wi-Fi modes from 1.6 retained.
No receiver app, IP address, ADB or debugging is needed in Bluetooth mode.
The TV must support Bluetooth HID keyboard/mouse. The owner's test with a third-party Bluetooth keyboard/mouse confirmed this path is possible; NeoRemote itself still requires a test on the physical NeoSanSung.

1. Close other Bluetooth keyboard/mouse apps.
2. Open NeoRemote and tap Conectar por Bluetooth. Grant Nearby devices.
3. Select the paired SMART TV, or make the phone visible and choose it in TV settings: Rede → Tipo de acessório: Celular → Acessório. Confirm the system pairing.
4. Confirm that the connection is to your TV. Test the touchpad first, then arrows and OK.
5. If the TV cached another app's HID description, remove the old pairing on TV and phone and pair again. Keep NeoRemote open.

The keyboard/mouse/consumer reports use Android's public HID Device profile and have explicit host selection and press/release. TV power, input and media key handling vary. Entrada is not mapped in Bluetooth mode; use the touchpad. Bluetooth cannot guarantee wake from standby.
This release is installed separately from 1.6. Tests cover HID report sizes, mappings and relative mouse bounds; emulator installation does not verify Bluetooth hardware.
