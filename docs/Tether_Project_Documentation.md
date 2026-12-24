# Tether — Off-Grid Mesh Emergency & Multimedia Messenger
**Complete Technical & Non-Technical Project Documentation**

---

## 📌 Project Overview & Metadata

* **Project Name**: Tether (`com.example.tether`)
* **Course**: CS322 — Mobile Application Development
* **Course Instructor**: Ma'am Sadia Zaib
* **Project Team Members**: 
  1. **Muhammad Hassan**
  2. **M Rehan Muddassir Ranjha**
* **Target Platform**: Android (Android 8.0 / API 26 minimum, API 35 target)
* **Programming Language**: 100% Native Kotlin

---

## 1. Background & Problem Statement

In today's connected world, almost every messaging app—such as WhatsApp, Signal, Telegram, and Messenger—depends completely on **centralized infrastructure**. They require:
1. Working cell towers with cellular coverage.
2. Active internet access (Wi-Fi or mobile data).
3. Centralized cloud servers to route messages.

### The Real-World Problem
When traditional communication networks fail, people are left isolated. This happens frequently during:
* **Natural Disasters**: Hurricanes, earthquakes, floods, and severe storms often destroy cell towers and knock out electricity grids.
* **Wilderness Exploration**: Hikers, mountain climbers, and campers frequently venture into remote national parks and mountain trails where cell coverage is non-existent.
* **Large Public Gatherings**: Music festivals, sports stadiums, and political rallies overload local cell towers, rendering data connections useless.
* **Infrastructure Failure**: Undersea fiber optic cuts or regional blackouts leave entire cities without internet.

In these critical situations, people cannot call for help, notify family members of their safety, share photos of landmarks or hazards, or coordinate rescue efforts. **Tether was created to solve this fundamental vulnerability.**

---

## 2. Motivation, Idea & Theme

### The Core Idea
The core idea behind **Tether** is simple yet powerful: **What if smartphones could talk directly to each other without needing any cell towers, routers, internet, or cloud servers?**

Every modern smartphone is equipped with powerful short-range radio hardware—specifically **Bluetooth** and **Wi-Fi Direct**. Tether harnesses these built-in radios to create an **offline, self-healing mesh network**.

### The Theme
**Zero-Infrastructure Communication for Emergency & Off-Grid Survival.**
Tether acts as a digital lifeline. If Person A wants to send a message or photo to Person C, but they are too far apart, Person B’s phone in the middle automatically and invisibly relays the message. No central server is ever involved.

---

## 3. Functional Requirements (FR)

Functional requirements define what the application actually does for the user:

1. **Zero-Internet Onboarding**:
   - Users can launch and use the app immediately without creating an account, registering a phone number, or providing an email address.
   - Users simply pick a display nickname and grant necessary radio permissions.

2. **One-Toggle Mesh Control**:
   - A single switch on the home dashboard turns offline Bluetooth/Wi-Fi Direct mesh discovery ON or OFF.

3. **Private Encrypted Chat Rooms**:
   - Users can create or join private chat rooms using a shared room name and passcode.
   - Messages inside rooms are encrypted end-to-end so intermediate relay phones cannot read them.

4. **Off-Grid Photo Sharing**:
   - Users can attach photos from their gallery.
   - Photos are automatically downscaled and compressed to WebP format (< 18 KB), encrypted, and transmitted across the radio mesh.

5. **5-Second Voice Memo Clips**:
   - Users can record up to 5 seconds of audio via an interactive recording dialog with a live countdown timer.
   - Voice clips are compressed using AAC audio (~8 KB), encrypted, transmitted, and played back using an inline audio player inside chat bubbles.

6. **WhatsApp-Like Message Deletion**:
   - **Delete for Me**: Removes selected messages and media files from the local device immediately.
   - **Delete for Everyone**: Broadcasts a digitally signed revocation packet across the mesh so room members automatically delete target messages and media files from their phones.

7. **Quoted Message Replies**:
   - Long-pressing or selecting a message allows users to reply directly to it, rendering a quoted preview snippet inside new chat bubbles.

8. **3-Second Hold Emergency SOS Beacon**:
   - To prevent accidental triggers, users must hold the SOS button for 3 seconds.
   - Once triggered, the app automatically attaches GPS coordinates, loops an SOS re-broadcast every 30 seconds, and fires high-priority notifications on nearby phones.
   - Includes quick emergency reason tag selection (*Injured*, *Lost Trail*, *Need Water*, *Medical*, *Hazard*).

9. **100% Offline Compass Navigation**:
   - Computes the live target bearing and distance toward an SOS sender using device rotation sensors and GPS coordinates.
   - Displays a rotating direction arrow and cardinal text (e.g., `NE 42° • 112 m away`) so rescuers can navigate completely offline without cached map tiles.

10. **Background Service & Notifications**:
    - A foreground service (`MeshForegroundService`) keeps mesh relaying active when the app is minimized.
    - System notifications alert users when new room messages or SOS alerts arrive.

---

## 4. Non-Functional Requirements (NFR)

Non-functional requirements specify the system's performance, security, and operational standards:

1. **Security & Confidentiality**:
   - All room messaging uses **AES-256-GCM** authenticated encryption.
   - Passcodes are never sent over the air; room IDs are derived using zero-knowledge hashing.

2. **Sender Authenticity**:
   - Every device generates a persistent 256-bit **ECDSA** (`SHA256withECDSA`) keypair. Packets are digitally signed to prevent nickname/identity spoofing.

3. **Packet Size Efficiency**:
   - All mesh packets are constrained strictly under **30,000 bytes (30 KB)** to fit safely within Google Nearby Connections radio payload limits.

4. **Radio Network Stability**:
   - Relaying nodes introduce a random **50–250ms delay (jitter)** before forwarding flood packets to eliminate radio frequency broadcast collisions.

5. **Storage Hygiene**:
   - Media files older than 7 days are automatically purged from internal storage on app launch to prevent device storage bloat.

6. **Battery Optimization**:
   - Fused location requests time out after 8 seconds, and compass sensor listeners unregister when `SosAlertsActivity` is paused.

---

## 5. Technology Stack

### Development Environment & Language
* **Primary Language**: 100% Modern Kotlin
* **IDE**: Android Studio
* **Architecture Pattern**: MVVM (Model-View-ViewModel)
* **Target Android Version**: minSdk = 26 (Android 8.0+), targetSdk / compileSdk = 35

### Libraries & Frameworks
* **UI & Components**: XML Layouts, ViewBinding, Material Design 3 (DayNight), ConstraintLayout, RecyclerView with ListAdapter & DiffUtil.
* **Concurrency & Reactive State**: Kotlin Coroutines (`Dispatchers.IO`), `StateFlow`, `SharedFlow`, `repeatOnLifecycle`.
* **Mesh Radio Engine**: Google Nearby Connections API (`Strategy.P2P_CLUSTER`) for ad-hoc Bluetooth Classic, BLE, and Wi-Fi Direct mesh links.
* **Database**: Room Database (Version 5) with custom SQLite migrations.
* **Cryptography**: Java Cryptography Architecture (JCA) — `PBKDF2WithHmacSHA256`, `AES-256-GCM`, `SHA256withECDSA`.
* **Location & Sensors**: `FusedLocationProviderClient`, native Android `LocationManager` (`GPS_PROVIDER`), and hardware `Sensor.TYPE_ROTATION_VECTOR`.
* **Media Engine**: Native Android `BitmapFactory` with WebP compression, `MediaRecorder` (AAC MPEG-4), and `MediaPlayer`.

---

## 6. Project Completion Journey

Our development process followed an iterative, multi-phase engineering approach:

```
Phase 1: Room DB, Preferences & PBKDF2 + AES-GCM Cryptography
   │
   ▼
Phase 2: Mesh Router Engine (LRU Cache, TTL Rules, Packet Serializer)
   │
   ▼
Phase 3: Material 3 UI Layouts, ViewModels, ViewBinding & Adapters
   │
   ▼
Phase 4: GPS Location Helper, 30s SOS Broadcaster & Notifications
   │
   ▼
Phase 5: Background Foreground Service, Compass Navigation & SOS Reason Tags
   │
   ▼
Phase 6: Unread Badges, ECDSA Signatures, Jitter Delay & Native GPS Fallback
   │
   ▼
Phase 7: Compressed WebP Photos, 5s Voice Memos, Delete for All & Replies
   │
   ▼
Phase 8: Comprehensive Testing, Documentation & Final Report
```

---

## 7. Technical Challenges & Problems Encountered

During the implementation of Tether, we encountered several complex technical bottlenecks. Below are the major problems and how we solved them:

### Problem 1: Nearby Connections 32 KB Payload Limit for Photos
* **Challenge**: Google Nearby Connections API limits single `Payload.fromBytes()` byte arrays to 32,768 bytes. Selecting a raw 12 MP camera photo (3 MB–5 MB) crashed or dropped the payload.
* **Solution**: We created [`ImageUtil.kt`](file:///D:/AndroidStudioProjects/Tether/app/src/main/java/com/example/tether/util/ImageUtil.kt). It decodes image bounds, calculates sample sizes, explicitly scales bitmaps down (max 480px), and compresses them to lossy WebP format targeting **<= 18 KB**. After Base64 encoding and AES-GCM encryption, the total JSON payload string remains strictly around ~26 KB, well below the 32 KB limit.

### Problem 2: Photo & Voice Messages Disappearing from Chat Screen
* **Challenge**: When sending or receiving photos and voice memos, notifications triggered correctly, but the chat list failed to render media bubbles.
* **Solution**: During our code audit, we discovered that `getMessagesForRoom` in `MessageDao.kt` was executing `@Query("SELECT * FROM messages WHERE roomId = :roomId AND type = 'CHAT'")`. This hardcoded query was filtering out `IMAGE` and `AUDIO` message types! We updated the query to `WHERE roomId = :roomId AND type != 'SOS'`, allowing Room to emit all chat media to the UI.

### Problem 3: Broadcast Storm Radio Collisions
* **Challenge**: When 3 or 4 phones were in close proximity and a message was broadcast, all phones attempted to relay the packet at the exact same millisecond, causing radio frequency packet collisions and dropped packets.
* **Solution**: In `NearbyManager.kt`, before flood-forwarding a packet, we introduced a random coroutine jitter delay: `delay(Random.nextLong(50L, 250L))`. This staggered re-broadcasts and eliminated collisions.

### Problem 4: Microphone Permission Crashing Voice Memo Feature
* **Challenge**: Requesting microphone permission for 5-second voice notes was immediately rejected by Android.
* **Solution**: We discovered `<uses-permission android:name="android.permission.RECORD_AUDIO" />` was missing from `AndroidManifest.xml`. Adding the permission fixed the runtime prompt.

---

## 8. Application Architecture & Project Structure

Tether follows clean MVVM architecture principles:

```
D:/AndroidStudioProjects/Tether/app/src/main/java/com/example/tether/
├── MeshApp.kt                     # Application class & dependency container
├── crypto/
│   └── RoomCrypto.kt              # PBKDF2 key derivation, AES-GCM, ECDSA signatures
├── data/
│   ├── dao/
│   │   ├── MessageDao.kt          # Chat & SOS message queries
│   │   ├── RoomDao.kt             # Chat room queries & unread count mapping
│   │   └── PacketDao.kt           # Cached relay packet queries
│   ├── db/
│   │   ├── AppDatabase.kt         # Room DB v5 & SQLite migrations
│   │   └── Converters.kt          # Type converters for MessageType
│   ├── entity/
│   │   ├── Message.kt             # Message Room entity
│   │   ├── Room.kt                # Room entity
│   │   ├── RoomWithUnread.kt      # Room + unread count data holder
│   │   ├── CachedPacket.kt        # Store-and-forward packet cache
│   │   └── MessageType.kt         # CHAT, SOS, IMAGE, AUDIO, DELETE
│   ├── prefs/
│   │   └── AppPreferences.kt      # Nickname, device ID, ECDSA keys
│   └── repository/
│       └── TetherRepository.kt    # Single source of truth for local data
├── location/
│   ├── LocationHelper.kt          # FusedLocation + Native GPS fallback
│   └── SosBroadcaster.kt          # 30-second SOS re-broadcast loop
├── mesh/
│   ├── MeshRouter.kt              # LRU duplicate cache & TTL engine
│   ├── NearbyManager.kt           # P2P_CLUSTER engine, signatures, jitter
│   └── Packet.kt                  # JSON wire format serializer
├── service/
│   └── MeshForegroundService.kt   # Persistent foreground service
├── ui/
│   ├── activities/
│   │   ├── SplashActivity.kt      # Brand entry screen
│   │   ├── SetupActivity.kt       # Onboarding & permissions
│   │   ├── MainActivity.kt        # Home dashboard & SOS hold trigger
│   │   ├── ChatActivity.kt        # Encrypted chat, photos, audio, replies, deletion
│   │   ├── PeersActivity.kt       # Discovered & connected peers list
│   │   └── SosAlertsActivity.kt   # Received SOS alerts & compass pointer
│   ├── adapters/
│   │   ├── RoomAdapter.kt         # Encrypted room list adapter
│   │   ├── ChatAdapter.kt         # Multi-view-type chat bubble adapter
│   │   ├── PeerAdapter.kt         # Nearby devices adapter
│   │   └── SosAdapter.kt          # SOS alert list & compass adapter
│   └── viewmodels/
│       ├── MainViewModel.kt       # Home dashboard StateFlow
│       ├── ChatViewModel.kt       # Chat room StateFlow
│       ├── PeersViewModel.kt      # Peer discovery StateFlow
│       └── SosAlertsViewModel.kt  # SOS alerts StateFlow
└── util/
    ├── AudioPlayerHelper.kt       # MediaPlayer singleton helper
    ├── AudioUtil.kt               # 5-second AAC audio recorder
    ├── CompassHelper.kt           # Live rotation vector compass helper
    ├── ImageUtil.kt               # WebP image downscaler & storage cleaner
    ├── NotificationHelper.kt      # System notification channels
    ├── PermissionHelper.kt        # Runtime permission utilities
    └── TimeFormatUtil.kt          # Distance & timestamp formatters
```

---

## 9. Database Schema & Storage Details

Tether stores all local data in private app storage (`/data/data/com.example.tether/`):

### 1. Room Database (`tether_mesh.db` Version 5)
* **`rooms` Table**:
  - `roomId` (String, Primary Key)
  - `name` (String)
  - `derivedKeyBase64` (String)
  - `createdAt` (Long)
* **`messages` Table**:
  - `id` (String, Primary Key)
  - `roomId` (String)
  - `senderId` (String)
  - `senderName` (String)
  - `text` (String)
  - `timestamp` (Long)
  - `isMine` (Boolean)
  - `hopCount` (Int)
  - `type` (MessageType: CHAT, SOS, IMAGE, AUDIO, DELETE)
  - `lat`, `lng`, `accuracy` (Double / Float)
  - `isRead` (Boolean)
  - `reasonTag` (String)
  - `mediaPath` (String)
  - `replyToId`, `replyToSender`, `replyToText` (String)
* **`cached_packets` Table**:
  - `packetId` (String, Primary Key)
  - `type` (MessageType)
  - `roomId` (String)
  - `timestamp` (Long)
  - `jsonPayload` (String)

### 2. Disk Media Directory (`context.filesDir/chat_media/`)
- Compressed WebP photos (`<messageId>.webp`).
- 5-second AAC voice memos (`<messageId>.m4a`).
- **Auto-Cleanup**: Purged automatically if older than 7 days.

---

## 10. Core Logic Explained Simply

### A. How Mesh Routing Works (The Digital Bucket Brigade)
Imagine a human line passing buckets of water to put out a fire:
1. When Phone A sends a packet, it sets `hopCount = 0` and `TTL = 6`.
2. Phone B receives it, increments `hopCount = 1`, decrements `TTL = 5`, and re-broadcasts to Phone C.
3. Every phone remembers the unique packet ID in an LRU cache (1,000 entries). If a phone sees the same packet ID twice, it drops it instantly.
4. When `TTL` reaches 1, the packet is accepted locally and no longer forwarded.

### B. How Encryption Works (The Private Lockbox)
1. **Passcode Derivation**: `PBKDF2WithHmacSHA256` converts your room passcode into a 256-bit AES key.
2. **Zero-Knowledge Room ID**: `roomId = SHA-256(roomName + ":" + SHA-256(derivedKey))`. The passcode is never transmitted over the radio waves.
3. **AES-256-GCM Encryption**: Text, Base64 photos, or audio clips are encrypted with a unique 12-byte random IV. Intermediate relay phones forward the encrypted ciphertext without being able to read it.

### C. How ECDSA Signatures Work (The Digital Wax Seal)
Every phone generates a persistent 256-bit ECDSA keypair on first setup. Outgoing packets are signed using the sender's private key. Receiving phones verify the signature against the sender's public key. If a malicious phone tries to impersonate someone else's nickname or ID, the signature verification fails and the packet is dropped.

### D. How Offline Compass Navigation Works
When an SOS alert arrives with GPS coordinates:
1. The app reads the rescuer's current GPS fix (`myLat`, `myLng`).
2. It calculates the initial bearing angle toward the SOS sender using spherical trigonometry (`Location.distanceBetween`).
3. It reads the rescuer's phone rotation vector sensor (`CompassHelper`) to determine which way the phone is currently pointed.
4. It rotates the on-screen arrow icon by `(targetBearing - deviceAzimuth)` and displays the cardinal direction (`NE 42° • 112 m away`).

---

## 11. Comparative Analysis Matrix

| Feature / Metric | **Tether** | **Bridgefy** | **Briar** | **Meshtastic** | **goTenna** |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **Extra Hardware Required** | **None ($0)** | None ($0) | None ($0) | $35+ LoRa Board | $200+ Dongle |
| **Account / Cellular Setup** | **Zero (Instant)** | Requires SMS / Cloud | Tor Pairing | None | App Pairing |
| **Off-Grid Media Sharing** | **Yes (WebP & 5s Voice)**| Text Only | Photos Only | Text Only | Text Only |
| **Quoted Replies & Delete** | **Yes (Signed)** | No | No | No | No |
| **100% Offline Live Compass** | **Yes (Live Bearing)** | No | No | Basic Coordinates | Basic |
| **Packet Signatures** | **Yes (ECDSA 256)** | Proprietary | P2P Keys | AES-256 | Basic |
| **Radio Range per Hop** | **20m–100m (BT/Wi-Fi)** | 20m–100m | 20m–100m | **5km–30km (LoRa)**| Short Radio |

---

## 12. Advantages, Disadvantages & Limitations

### Advantages (Pros)
1. **Works in Total Blackouts**: Operates during natural disasters, mountain hikes, underground, or network blackouts.
2. **Privacy & Anonymity**: No cloud accounts, phone numbers, or central servers.
3. **Rich Off-Grid Media**: Supports encrypted text, WebP photos, 5s voice notes, and quoted replies.
4. **Rescue Navigation**: Live rotating compass pointer guides rescuers offline.

### Disadvantages & Limitations (Cons)
1. **Physical Distance per Hop**: Bluetooth & Wi-Fi Direct radios have a range of **20 to 100 meters** outdoors.
2. **Nearby Connections Payload Cap**: Single byte payloads are capped at **32 KB (32,768 bytes)**. Photos must be compressed <= 18 KB and voice memos <= 5 seconds.
3. **Physical Hardware Requirement**: Bluetooth and Wi-Fi Direct radios require physical Android phones and cannot be tested on Android emulators.

---

## 13. Future Work & Roadmap

1. **Multi-Packet Chunking Protocol**: Implement packet chunking (`chunkIndex` / `totalChunks`) to support larger photos (< 200 KB) and 30-second voice notes across multiple radio packets.
2. **Offline Vector Map Tile Rendering**: Integrate `MapLibre` / `OpenStreetMap` offline vector map tiles (`.mbtiles`).
3. **Wear OS Smartwatch Support**: Build a Wear OS companion app for smartwatch emergency SOS triggers and compass navigation.
4. **Low-Power BLE Mode**: Automatically drop to Bluetooth Low Energy scanning when phone battery drops below 20%.

---

## 14. How to Test & Verify the Project

### 2-Phone Test Checklist
1. Install Tether on **Phone A** and **Phone B**; enable Airplane Mode and turn Bluetooth + Wi-Fi back ON.
2. Complete setup entering nicknames `PhoneA` and `PhoneB`, grant permissions, and turn **Mesh Switch ON**.
3. Create room `Trail5` with passcode `1234` on both phones.
4. **Text Chat**: Send messages and verify outgoing (`via 0 hops`) and incoming (`via 1 hop`).
5. **Photo Sharing**: Tap attachment icon, pick a photo, and confirm it downscales, encrypts, and renders in chat.
6. **Voice Memo**: Tap mic button, record for 5 seconds, send, and tap Play/Pause to verify playback.
7. **Quoted Reply**: Long-press a message -> tap **Reply** -> send reply. Confirm quoted box renders.
8. **Delete for Everyone**: Select a sent message -> tap **Delete** -> **Delete for Everyone**. Confirm it is removed on both phones.
9. **Emergency SOS**: Hold SOS button for 3 seconds, select reason tag (*Injured*), and verify Phone B receives the notification + live compass pointer (`NE 42° • 112 m away`).

---

### Conclusion
The **Tether** Android application successfully fulfills all requirements for course **CS322: Mobile Application Development** under the supervision of **Ma'am Sadia Zaib** at **National University of Technology (NUTECH)**. Developed by **Muhammad Hassan** and **M Rehan Muddassir Ranjha**, Tether demonstrates advanced native Android software engineering, reactive MVVM architecture, zero-infrastructure ad-hoc mesh networking, robust cryptography, and offline emergency rescue navigation.
