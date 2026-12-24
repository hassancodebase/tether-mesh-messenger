# Tether — Offline Mesh Emergency & Multimedia Messenger

> **CS322: Mobile Application Development**  
> **National University of Technology (NUTECH)** — Department of Software Engineering  
> **Course Instructor**: Ma'am Sadia Zaib  
> **Team Presenters**: **Muhammad Hassan** & **M Rehan Muddassir Ranjha**

---

**Tether** (`com.example.tether`) is a zero-internet, zero-cellular off-grid Android messenger and emergency rescue navigation system built in Kotlin with XML layouts, ViewBinding, Material 3, MVVM architecture, Room Database, and Google Nearby Connections (`Strategy.P2P_CLUSTER`).

Smartphones communicate directly peer-to-peer via Bluetooth and Wi-Fi Direct radios, multi-hopping encrypted text, compressed WebP photos, 5-second AAC voice memos, quoted replies, message revocation broadcasts ("Delete for Everyone"), and emergency SOS alerts across off-grid environments like hiking trails, natural disaster blackouts, underground areas, or crowded public events.

---

## 📂 Project Documentation & Deliverables

All core academic deliverables, reports, and presentation materials are located in the [`docs/`](file:///D:/AndroidStudioProjects/Tether/docs/) directory:

- 📄 **[Tether Complete Project Documentation (.md)](docs/Tether_Project_Documentation.md)**: Full technical & non-technical breakdown, core logic, architecture, and functional specs.
- 📄 **[PBL Project Report (.pdf)](docs/MAD_PBL_Report.pdf)**: Formal academic course project report following NUTECH guidelines.
- 📊 **[PBL Presentation Deck (.pptx)](docs/MAD_PBL_Presentation.pptx)**: 12-slide presentation deck with visual cards and speaker notes.

---

## 🌟 Key Features & Capabilities

- **100% Off-Grid Operation**: Operates with zero internet, zero mobile data, zero cellular towers, and zero cloud account registration.
- **End-to-End Encrypted Private Rooms**: Room passcodes are derived into 256-bit AES keys via `PBKDF2WithHmacSHA256` (100,000 iterations). Messages, photos, and voice notes are encrypted with `AES-256-GCM`.
- **ECDSA Sender Authenticity**: Every device generates a persistent 256-bit ECDSA keypair (`SHA256withECDSA`). Outgoing packets are signed to prevent identity spoofing on the mesh.
- **Encrypted Compressed Photo Sharing**: Picked/captured photos are downscaled and WebP-compressed (< 18 KB), encrypted end-to-end, and saved locally to internal disk.
- **5-Second Voice Memo Clips**: Records low-bitrate AAC voice notes (16 kHz Mono, 12 kbps ~8 KB), encrypts payload, and renders inline play/pause audio bubbles in chat.
- **Multi-Select Message Deletion ("Delete for Me" & "Delete for Everyone")**:
  - **Delete for Me**: Instantly purges selected messages from local Room DB and deletes associated media files from disk.
  - **Delete for Everyone**: Broadcasts a signed `MessageType.DELETE` revocation packet over the mesh so room members automatically purge target messages/media locally.
- **Quoted Message Replies**: Quoted in-reply-to preview bars inside chat bubbles and above the input field.
- **3-Second Hold Emergency SOS with Reason Tags**: Prevents accidental triggers, attaches GPS coordinates, re-broadcasts every 30 seconds until cancelled, and includes reason tags (*Injured*, *Lost Trail*, *Need Water*, *Medical*, *Hazard*).
- **100% Offline Compass Bearing Pointer**: Uses Android's rotation vector / accelerometer & magnetometer sensors plus GPS coordinates to compute live target bearing and distance (e.g., `NE 42° • 112 m away`) for rescuers completely offline.
- **Mesh Stability & Hardening**:
  - **Broadcast Storm Jitter**: Introduces a random 50–250ms coroutine delay before relaying flood packets to eliminate radio collisions.
  - **Native GPS Fallback**: Uses Android native `LocationManager` (`GPS_PROVIDER` / `NETWORK_PROVIDER`) if Google Play Services location fails.
  - **Auto Storage Hygiene**: Automatically purges cached media files older than 7 days on app startup and via a manual "Clear Old Media" toolbar action.

---

## 📊 Comprehensive Feature Comparison

| Feature / Metric | **Tether** | **Bridgefy** | **Briar** | **Meshtastic** | **goTenna** |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **Extra Hardware Required** | **None ($0)** | None ($0) | None ($0) | $35+ LoRa Board | $200+ Dongle |
| **Account / Cellular Registration** | **Zero (Instant)** | Requires SMS / Cloud | Tor Pairing | None | App Pairing |
| **Off-Grid Photo Sharing** | **Yes (WebP < 18KB)** | No | Low-res Photos | No | No |
| **Off-Grid Voice Notes** | **Yes (5s AAC)** | No | No | No | No |
| **Quoted Message Replies** | **Yes** | No | No | No | No |
| **Message Revocation Broadcast** | **Yes (Delete for All)** | No | No | No | No |
| **100% Offline Live Rescue Compass** | **Yes (Live Bearing)** | No | No | Basic GPS | Basic GPS |
| **Sender Packet Signatures** | **Yes (ECDSA 256)** | Proprietary | P2P Keys | AES-256 | Basic |
| **Hop-to-Hop Radio Range** | **20m–100m (BT/Wi-Fi)** | 20m–100m | 20m–100m | **5km–30km (LoRa)**| Short Radio |

---

## 🏗 System Architecture (MVVM)

```
+-------------------------------------------------------------------------+
|                        UI Layer (ViewBinding + Material 3)              |
|  SplashActivity | SetupActivity | MainActivity | ChatActivity           |
|  PeersActivity  | SosAlertsActivity                                     |
|  ViewModels (StateFlow + repeatOnLifecycle) & ListAdapters (DiffUtil)   |
+-------------------------------------------------------------------------+
          |                                       |
          v                                       v
+-----------------------------+       +-----------------------------------+
|     Service & Utilities     |       |            Mesh Engine            |
| MeshForegroundService       |       | NearbyManager (P2P_CLUSTER)       |
| LocationHelper (Fused + GPS)|       | MeshRouter (LRU 1000 + Jitter)    |
| SosBroadcaster (30s Loop)   |       | Packet (JSON, ECDSA Signed)       |
| AudioUtil / ImageUtil       |       | AudioPlayerHelper (MediaPlayer)   |
+-----------------------------+       +-----------------------------------+
          |                                       |
          +-------------------+-------------------+
                              v
+-------------------------------------------------------------------------+
|                        Data & Cryptography Layer                        |
|  TetherRepository   |  AppDatabase (Room v5: Message, Room, Packet)    |
|  AppPreferences     |  RoomCrypto (PBKDF2 + AES-GCM + ECDSA)           |
+-------------------------------------------------------------------------+
```

---

## 💾 Database Schema & Storage Architecture

- **Room Database (`tether_mesh.db` v5)**:
  - **`rooms`**: Joined/created rooms (`roomId`, `name`, `derivedKeyBase64`, `createdAt`).
  - **`messages`**: Room messages (`id`, `roomId`, `senderId`, `senderName`, `text`, `timestamp`, `isMine`, `hopCount`, `type`, `lat`, `lng`, `accuracy`, `isRead`, `reasonTag`, `mediaPath`, `replyToId`, `replyToSender`, `replyToText`).
  - **`cached_packets`**: Raw mesh packets for store-and-forward sync (pruned after 24 hours).
- **Disk Media Directory (`filesDir/chat_media/`)**:
  - WebP images (`<messageId>.webp`) & AAC audio files (`<messageId>.m4a`). Automatically cleaned up after 7 days.

---

## 🧪 Physical Device Test Checklist

> **Note**: Google Nearby Connections requires **physical Android phones** with Bluetooth and Wi-Fi enabled (Location ON for Android 12 or lower).

### 2-Phone Test
1. Install Tether on **Phone A** and **Phone B**; enable Airplane Mode and turn Bluetooth + Wi-Fi back ON.
2. Complete setup entering nicknames, grant permissions, and toggle **Mesh Switch ON**.
3. Create room `Trail5` with passcode `1234` on both phones.
4. **Text Chat**: Send messages and verify outgoing (`via 0 hops`) and incoming (`via 1 hop`).
5. **Photo Sharing**: Tap attachment icon, pick a photo, and confirm it downscales, encrypts, and renders in chat.
6. **Voice Memo**: Tap mic button, record for 5 seconds, send, and tap Play/Pause to verify inline playback.
7. **Quoted Reply**: Long-press a message -> tap **Reply** -> send reply. Confirm quoted box renders.
8. **Delete for Everyone**: Select a sent message -> tap **Delete** -> **Delete for Everyone**. Confirm it is removed on both phones.
9. **Emergency SOS**: Hold SOS button for 3 seconds, select reason tag (*Injured*), and verify Phone B receives the notification + live compass pointer (`NE 42° • 112 m away`).

### 3-Phone Multi-Hop & Store-and-Forward Test
1. Position **Phone A** and **Phone C** out of direct radio range, with **Phone B** in the middle.
2. Join `Trail5` on Phone A and Phone C ONLY (leave Phone B outside the room).
3. Send a photo from Phone A -> verify Phone C receives it with `via 2 hops` even though Phone B cannot decrypt it.
4. **Store-and-Forward**: Turn Mesh OFF on Phone C. Send a voice memo from Phone A. Wait 1 minute, turn Mesh OFF on Phone A, and turn Mesh ON on Phone C. When Phone B and Phone C connect, confirm Phone C automatically syncs the cached voice memo!
