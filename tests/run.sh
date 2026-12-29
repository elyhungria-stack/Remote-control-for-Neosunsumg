#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
TMP="$(mktemp -d)"; trap 'rm -rf "$TMP"' EXIT
base=app/src/main/java/br/com/neoremote
if command -v javac >/dev/null 2>&1; then compiler=(javac); else compiler=(java -m jdk.compiler/com.sun.tools.javac.Main); fi
"${compiler[@]}" -d "$TMP" "$base/Wire.java" "$base/PairingMath.java" "$base/RemoteProtocol.java" "$base/LocalNetwork.java" tests/br/com/neoremote/ProtocolTest.java
java -cp "$TMP" br.com.neoremote.ProtocolTest

"${compiler[@]}" -cp "$TMP" -d "$TMP" "$base/ExtraRemote.java" "$base/LanHttp.java" "$base/AdbRemote.java" tests/br/com/neoremote/AdbSessionTest.java
timeout 20 java -cp "$TMP" br.com.neoremote.AdbSessionTest

"${compiler[@]}" -cp "$TMP" -d "$TMP" "$base/LanWebSocket.java" "$base/CvteRemote.java" "$base/CloudWalkerRemote.java" "$base/WisdomServices.java" tests/br/com/neoremote/WisdomServicesTest.java
timeout 30 java -cp "$TMP" br.com.neoremote.WisdomServicesTest

"${compiler[@]}" -cp "$TMP" -d "$TMP" "app/src/simple/java/br/com/neoremote/HidReportCodec.java" tests/br/com/neoremote/HidReportCodecTest.java
java -cp "$TMP" br.com.neoremote.HidReportCodecTest

"${compiler[@]}" -cp "$TMP" -d "$TMP" app/src/simple/java/br/com/neoremote/KeyboardText.java tests/br/com/neoremote/KeyboardTextTest.java
java -cp "$TMP" br.com.neoremote.KeyboardTextTest

"${compiler[@]}" -cp "$TMP" -d "$TMP" app/src/simple/java/br/com/neoremote/VoiceCommand.java tests/br/com/neoremote/VoiceCommandTest.java
java -cp "$TMP" br.com.neoremote.VoiceCommandTest
