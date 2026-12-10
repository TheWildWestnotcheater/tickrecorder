# TickRecorder (Minecraft 26.3, Fabric)

🇩🇪 [Deutsch](#deutsch) · 🇬🇧 [English](#english)

> **Kurz:** Ein kleiner Client-Mod, der aufzeichnet, *wie* du spielst (Blickrichtung, Tasten, Klicks), aber nur, wenn du es selbst startest. Er hat **keine Internetverbindung**, sendet **nichts** von selbst und speichert **nicht deinen Namen**. Die Dateien bleiben auf deinem PC, bis du sie selbst verschickst.

---

## Deutsch

### Wofür sind die Daten?

Die Aufnahmen sind für mich (gib_mir_Dias). Ich trainiere damit eine KI, die von echten Spielern lernen soll, wie Menschen Minecraft spielen.

**Datenschutz:**
- Die Aufnahmen bleiben auf deinem PC. Du entscheidest, ob und welche Dateien du schickst.
- Statt deines Minecraft-Namens steht in den Dateien nur eine zufällige ID (z. B. `3f9a1c07`).
- Du kannst jederzeit verlangen, dass deine Aufnahmen gelöscht werden. Nenn dafür einfach deine ID aus `tickrecordings/participant_id.txt`.

### Server-Version (Spieler installieren nichts)

Es gibt auch eine Version, die nur auf dem Server läuft: `tickrecorder-server-26.3.jar`. Spieler installieren dafür **gar nichts**.

- Beim Joinen bekommt jeder Spieler einen Hinweis im Chat.
- **Aufgenommen wird nur, wer `/record yes` eintippt.** Ohne Zustimmung wird nichts gespeichert.

| Befehl | Was er macht |
|---|---|
| `/record info` | Zeigt, was aufgenommen wird |
| `/record yes` | Zustimmen und Aufnahme starten (bleibt an, auch beim nächsten Joinen) |
| `/record no` | Aufnahme stoppen (bleibt aus) |
| `/record status` | Wirst du gerade aufgenommen? |
| `/record task <name>` | Beschriftet, was du gerade machst |
| `/record delete` | Aufnahme stoppen und **alle deine Aufnahmen auf dem Server löschen** |

Die Server-Version nimmt dasselbe auf wie der Client-Mod, nur einige Dinge kann ein Server nicht sehen: Mausposition in Menüs, Maus-Empfindlichkeit, ob Minecraft im Vordergrund ist und das eigene Inventar. Dazu kommt dein Ping. Nicht aufgenommen werden Chat, Befehle, dein Name und deine IP-Adresse.

### Download

Lade die Datei **nur** von der [Releases-Seite](../../releases/latest) herunter. Sie wird dort automatisch von GitHub aus genau diesem Quellcode gebaut. Niemand lädt die .jar von Hand hoch.

### Installation

1. Du brauchst **Minecraft 26.3** mit **Fabric Loader** und **Fabric API**.
2. Leg `tickrecorder-26.3.jar` in deinen `mods`-Ordner und starte das Spiel.

### Benutzung

| Befehl | Was er macht |
|---|---|
| `/tickrec start` | Startet die Aufnahme. Sie läuft weiter, bis du sie stoppst, auch wenn du eine Welt verlässt und wieder betrittst (jede Welt bekommt eine eigene Datei). |
| `/tickrec stop` | Stoppt und speichert. |
| `/tickrec status` | Zeigt, ob aufgenommen wird und wie lange schon. |
| `/tickrec task <name>` | Beschriftet, was du gerade machst, z. B. `/tickrec task lectern`. `/tickrec task` löscht die Beschriftung. |
| `/tickrec folder` | Öffnet den Ordner mit deinen Aufnahmen. |

Dann **einfach normal spielen**. Lass Minecraft während der Aufnahme im Vordergrund. Zeit in anderen Programmen wird markiert und ignoriert.

### Aufnahmen verschicken

1. `/tickrec stop`, dann `/tickrec folder`. Der Ordner öffnet sich.
2. Alle `recording_*.csv` markieren → Rechtsklick → **Senden an** → **ZIP-komprimierter Ordner**.
3. Die ZIP-Datei verschicken.

### Was aufgenommen wird

20-mal pro Sekunde, nur innerhalb von Minecraft:

- Blickrichtung (yaw, pitch) und Position
- welche Bewegungstasten gedrückt sind (W/A/S/D, Sprinten, Schleichen, Springen) und Links-/Rechtsklicks
- Hotbar-Wechsel (Zahlentaste oder Mausrad)
- was unter dem Fadenkreuz ist (Blockname oder Entity-Typ)
- welches Menü offen ist, Mausposition und Klicks darin
- deine Maus-Empfindlichkeit (Kopfzeile der Datei)
- ob Minecraft das aktive Fenster ist

**Nicht** aufgenommen: dein Minecraft-Name, Chat-Nachrichten, alles, was du tippst, alles außerhalb von Minecraft, dein Bildschirm.

Die Dateien sind reiner Text (CSV). Du kannst sie mit jedem Texteditor öffnen und genau sehen, was drinsteht.

### Selbst prüfen

- **Kein Internet:** Im Code gibt es keine einzige Netzwerkverbindung. Der komplette Code liegt in [`src/main/java/dev/tickrecorder`](src/main/java/dev/tickrecorder) (4 kurze Dateien).
- **Herkunft der .jar prüfen** (mit der [GitHub CLI](https://cli.github.com)):
  ```
  gh attestation verify tickrecorder-26.3.jar --repo TheWildWestnotcheater/tickrecorder
  ```
- **Prüfsumme vergleichen** (Windows PowerShell): `Get-FileHash tickrecorder-26.3.jar` und mit der `.sha256`-Datei aus dem Release vergleichen.
- **Selbst bauen:** JDK 25 installieren, dann `./gradlew build` (bzw. `gradlew.bat build`). Die .jar liegt danach in `build/libs/`.

---

## English

> **In short:** A small client mod that records *how* you play (view direction, keys, clicks), and only when you start it yourself. It has **no internet connection**, sends **nothing** by itself and does **not** store your name. The files stay on your PC until you send them yourself.

### What is the data for?

The recordings are for me (gib_mir_Dias). I use them to train an AI that learns from real players how humans play Minecraft.

**Privacy:**
- Recordings stay on your PC. You decide whether and which files you send.
- Instead of your Minecraft name, the files only contain a random ID (e.g. `3f9a1c07`).
- You can ask for your recordings to be deleted at any time. Just give your ID from `tickrecordings/participant_id.txt`.

### Server version (players install nothing)

There is also a version that only runs on the server: `tickrecorder-server-26.3.jar`. Players install **nothing**.

- Every player gets a notice in chat when they join.
- **Only players who type `/record yes` are recorded.** Without agreeing, nothing is saved.

| Command | What it does |
|---|---|
| `/record info` | Shows what is recorded |
| `/record yes` | Agree and start recording (stays on, also next time you join) |
| `/record no` | Stop recording (stays off) |
| `/record status` | Are you being recorded right now? |
| `/record task <name>` | Labels what you are doing |
| `/record delete` | Stop and **delete all your recordings on the server** |

The server version records the same as the client mod, except what a server cannot see: the mouse cursor in menus, mouse sensitivity, whether Minecraft is the active window and your own inventory screen. It adds your ping. Not recorded: chat, commands, your name, your IP address.

### Download

Only download the file from the [Releases page](../../releases/latest). GitHub builds it there automatically from exactly this source code. Nobody uploads the jar by hand.

### Install

1. You need **Minecraft 26.3** with **Fabric Loader** and **Fabric API**.
2. Put `tickrecorder-26.3.jar` into your `mods` folder and start the game.

### Use

| Command | What it does |
|---|---|
| `/tickrec start` | Start recording. It keeps going until you stop it, even after leaving and rejoining a world (each world gets its own file). |
| `/tickrec stop` | Stop and save. |
| `/tickrec status` | Shows whether it is recording and for how long. |
| `/tickrec task <name>` | Labels what you are doing, e.g. `/tickrec task lectern`. `/tickrec task` clears the label. |
| `/tickrec folder` | Opens the folder with your recordings. |

Then **just play normally**. Keep Minecraft as the active window while recording; time spent in other programs is marked and ignored.

### Sending the recordings

1. Type `/tickrec stop`, then `/tickrec folder`. The folder opens.
2. Select all `recording_*.csv` files, right-click → **Send to** → **Compressed (zipped) folder**.
3. Send the zip file.

The folder is `.minecraft/tickrecordings/` (Prism/MultiMC: `instances/<name>/minecraft/tickrecordings/`).

### What is recorded

20 times per second, only from inside Minecraft:

- where you look (yaw, pitch) and your position
- which movement keys are held (W/A/S/D, sprint, sneak, jump) and when you left/right click
- hotbar slot changes (number key or mouse wheel)
- what is under your crosshair (block name or entity type)
- which menu is open, the mouse cursor position inside menus and clicks there
- your mouse sensitivity (file header)
- whether Minecraft was the active window

**Not** recorded: your Minecraft name, chat messages, anything you type, anything outside Minecraft, your screen.

### Check it yourself

- **No internet:** The code contains no network connection at all. All of it is in [`src/main/java/dev/tickrecorder`](src/main/java/dev/tickrecorder) (4 short files).
- **Verify where the jar comes from** (with the [GitHub CLI](https://cli.github.com)):
  ```
  gh attestation verify tickrecorder-26.3.jar --repo TheWildWestnotcheater/tickrecorder
  ```
- **Compare the checksum** with the `.sha256` file from the release.
- **Build it yourself:** install JDK 25, then run `./gradlew build`. The jar ends up in `build/libs/`.

## For the server owner

1. Download the Fabric server launcher for **Minecraft 26.3** from https://fabricmc.net/use/server and put it in an empty folder.
2. Start it once (`java -Xmx2G -jar <launcher>.jar nogui`), then set `eula=true` in `eula.txt`.
3. Put **Fabric API** (26.3) and `tickrecorder-server-26.3.jar` into the `mods` folder and start the server again.
4. Make it reachable, e.g. with a playit.gg tunnel to `127.0.0.1:25565`.

Recordings are in `tickrecordings/recording_*.csv`, one file per player and session, named after a random ID.
`tickrecordings/participants.csv` links those IDs to players. It is needed for `/record delete`. **Keep it private and never share it.**

## License

MIT
