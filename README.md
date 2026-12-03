# agentku

Klon clean-room dari **zerotap agent v3.1.0** — aplikasi pendamping yang memberi
kemampuan kontrol perangkat Android (baca layar, tap, swipe, ketik, navigasi)
lewat Accessibility Service, plus MCP server HTTP lokal. Semua kode ditulis baru
dari peta recon; tidak ada kode/aset/teks milik aplikasi asli yang disalin.

## Milestone 8 — Fitur dari zerotap v70 (belum dikompilasi/diuji)

- **Obrolan Agen** (`ChatActivity`, `agent/ChatStore.kt`): loop LLM → tool → LLM lewat endpoint kompatibel OpenAI (BYOK).
  Berjalan di latar, bisa dihentikan, menampilkan daftar aksi, input suara (SpeechRecognizer), konfirmasi aksi sensitif.
- **Pengaturan** jadi hub: Mode Aplikasi (preset OpenAI/Gemini/Anthropic/OpenRouter/Groq + uji koneksi), Penampilan,
  Agen, Memori, Modul & MCP (Cuaca, Kalender, Pencarian Web), Suara, Server MCP, PIN, Aksi Cepat, Orientasi, Log diagnostik.
- **Tombol mengambang** + kartu hasil tugas lewat overlay layanan aksesibilitas (`service/FloatingOverlay.kt`), 5 gaya.
- Belum ada: akun/cloud/paket, font/aksen/glow/maskot, modul MCP eksternal, model VOSK & kata bangun, pendaftaran sebagai asisten digital.

## Milestone 7 — Tampilan Sketsa (belum dikompilasi/diuji)

- Tema diganti ke gaya gambar tangan: kertas krem berbutir, garis tinta bergoyang dua goresan, arsiran pensil, tanpa glow/3D.
- Saklar (mati = diarsir, nyala = terisi tinta), checkbox, slider pensil, tombol, input, kartu, dan "Cara Kerja" semuanya digambar ulang
  lewat `ui/Sketch.kt`; nama komponen & tanda tangannya tidak berubah sehingga semua layar ikut.
- Warna teks default kini dipaksa tinta lewat `LocalContentColor` di `ScreenScaffold`.

## Milestone 6 — Tampilan Neon Glass (belum dikompilasi/diuji)

- Tema baru: navy pekat + arang, kartu kaca tembus pandang, aksen cyan & ungu, saklar teal berpendar.
- Layar **Pengaturan** disusun ulang mengikuti zerotap agent: kartu layanan aksesibilitas (17 tool, bisa dicentang satu-satu),
  server MCP (alamat, token tersamar, Tampilkan/Salin/Buat baru), panduan pemasangan, **Kemampuan** (Lokasi, Kontak, SMS,
  Telepon, Pengaturan Layar, Jangan Ganggu + Pengaturan Perangkat), slider kedalaman baca layar, kartu "Cara Kerja".
- Semua fitur lama tetap: port, izin Wi-Fi/LAN, mulai ulang, salin konfigurasi klien, token baru, konfigurasi AI, PIN.
- 11 tool MCP baru untuk kelompok Kemampuan (`location_get`, `contacts_search`, `sms_send`, `phone_call`,
  `brightness_get/set`, `screen_timeout_set`, `auto_rotate_get/set`, `dnd_get/set`); mati secara bawaan sampai kelompoknya dinyalakan.
- Perbaikan error kompilasi lama: import di dalam fungsi `PinConfig`, `McpConfig` salah paket, `weight`/`fillMaxWidth`
  dipanggil sebagai fungsi top-level, `return` non-lokal & `JSONArray` di `detect_pin_password`.

## Milestone 5 (belum dikompilasi/diuji)

- Tampilan baru (gelap, kartu membulat) dan tiga menu: **Tugas terjadwal**, **Auto-balas**, **Server MCP**.
- Tugas: Kirim pesan (ke nomor/nama chat), Posting (foto/video/teks ke aplikasi pilihan), Kustom.
- Auto-balas tanpa AI lewat notifikasi; butuh **Akses notifikasi** untuk agentku.

## Milestone 3 & 4 (belum dikompilasi/diuji)

- 22 tool MCP: tambahan `click_node`, `long_click_node` (nid dari `get_screen_state`), `submit_text`,
  `await_screen_change`, `take_screenshot`, `volume_get/set`, `ringer_mode_set`, `flashlight_set`,
  `wifi_status`, `bluetooth_status`.
- **Otomasi & jadwal** (tombol di beranda): pilih jam/hari, susun langkah, alarm membangunkan HP.
- Setelah update ini, **matikan lalu nyalakan lagi layanan aksesibilitas agentku** (izin screenshot baru).

## Status milestone 2 (sudah terpasang & berjalan)

Sudah ditulis:

- `MainActivity` (S01) dan `SettingsActivity` (S04 server MCP, S05 kedalaman baca layar)
- `AgentAccessibilityService`, `ScreenReader` (teks + JSON), `DeviceControl`, `AgentActions`
- `mcp/McpServer` (HTTP + JSON-RPC 2.0, bearer token), `mcp/McpTools`, `mcp/McpConfig`
- `service/McpForegroundService` (foreground, tipe connectedDevice)
- Tool MCP: `get_device_status`, `get_screen_state`, `tap`, `long_press`, `swipe`,
  `click_text`, `type_text`, `press`, `scroll`, `launch_app`, `list_apps`

Yang belum (milestone 3): kontrol perangkat (kecerahan/timeout/DND/rotasi),
kemampuan opsional kontak/SMS/telpon, branding final (placeholder "agentku").

## Mencoba server MCP

1. Aktifkan layanan aksesibilitas, lalu buka **Pengaturan** → nyalakan **server**.
2. Salin alamat dan token dari layar Pengaturan.
3. Uji dari Termux (perangkat yang sama) atau PC di Wi-Fi yang sama:

```bash
curl -s http://<IP>:8485/mcp \
  -H "Authorization: Bearer <TOKEN>" -H "Content-Type: application/json" \
  -d '{"jsonrpc":"2.0","id":1,"method":"tools/list"}'
```

Klien MCP (contoh Claude Code):
`claude mcp add --transport http agentku http://<IP>:8485/mcp --header "Authorization: Bearer <TOKEN>"`

## Build lewat GitHub Actions

Push folder ini ke GitHub (`.github/workflows/build.yml` harus ada di akar repo).
Workflow menghasilkan artifact `agentku-debug-apk`.

## Cara build

**Cara paling mudah — Android Studio (PC/laptop):**
1. Buka folder ini dengan Android Studio (Versi Ladybug atau lebih baru).
2. Tunggu sinkronisasi Gradle (unduh otomatis; gunakan mirror jika jaringan lambat).
3. Jalankan ke perangkat atau pilih *Build → Build APK(s)*.

**Cara CLI:**
```bash
# butuh: JDK 17, Android SDK (platforms;android-35, build-tools;35.0.0), Gradle 8.11.1
echo "sdk.dir=/path/ke/android-sdk" > local.properties
gradle assembleDebug
# hasil: app/build/outputs/apk/debug/app-debug.apk
```

## Konfigurasi di ponsel setelah terpasang

1. Buka aplikasi → tombol **Aktifkan layanan aksesibilitas**.
2. Di pengaturan aksesibilitas, nyalakan **agentku — kontrol perangkat**.
3. Android 13+: jika sakelar terkunci, buka *Info aplikasi → menu ⋮ →
   Izinkan pengaturan terbatas*, lalu coba lagi.
4. Kembali ke aplikasi: status harus **Aktif**, lalu coba *Baca layar sekarang*.

## Struktur

```
app/src/main/java/com/agentku/app/
  MainActivity.kt                 UI beranda (Compose, layar S01)
  SettingsActivity.kt             pengaturan server MCP + kedalaman baca layar
  service/AgentAccessibilityService.kt
  service/McpForegroundService.kt foreground service untuk server
  mcp/                            McpServer, McpTools, McpConfig, NetUtil
  core/AgentActions.kt            klik teks, ketik, scroll, buka app
  core/ScreenReader.kt            pembaca hierarki UI
  core/DeviceControl.kt           injeksi gestur
  core/AgentState.kt              status global (StateFlow)
  ui/theme/                       tema dari design tokens
app/src/main/res/                 manifest, config aksesibilitas, ikon
```

## Dokumen pendamping (folder ../replica)

- `recon.md` — peta layar/alur/komponen/data model aplikasi asli
- `features.csv` — matriks fitur (must/should/could/skip)
- `architecture.md` — stack, skema data, daftar tool MCP, urutan build
- `design/tokens.json` + `design/components.md` — design tokens & spesifikasi komponen
- `build-log.md` — catatan progres

## Lisensi

Proyek belajar pribadi, dibuat dengan metode clean-room (fitur & alur ditiru,
kode ditulis ulang). Tidak berafiliasi dengan zerotap/INSCODE.
