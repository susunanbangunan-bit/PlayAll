# PlayAll

Launcher Android untuk memainkan game PC buatan RPG Maker, Ren'Py, Godot, dan HTML5.
APK dibuild otomatis oleh GitHub Actions, jadi **tidak perlu laptop**.

## Status

| Engine | Status |
|---|---|
| RPG Maker MV / MZ | ✅ Bisa dimainkan + menu cheat |
| HTML5 | ✅ Bisa dimainkan |
| RPG Maker 2000/2003 | ⏳ Fase 2 (EasyRPG Player) |
| RPG Maker XP / VX / VX Ace | ⏳ Fase 3 (mkxp-z) |
| Ren'Py | ⏳ Fase 4 |
| Godot | ⏳ Fase 5 |
| Unity | 🧪 Fase terakhir (eksperimental) |

Game yang engine-nya belum didukung tetap bisa diimpor. Aplikasi akan mengenali engine-nya, dan game itu otomatis bisa dimainkan setelah core-nya ditambahkan.

## Cara upload ke GitHub dari tablet/HP (pakai Termux)

1. Install **Termux** dari F-Droid (versi Play Store sudah lama tidak di-update).
2. Buka Termux, lalu jalankan:
   ```
   pkg update -y && pkg install -y git gh unzip
   termux-setup-storage
   ```
   Izinkan akses penyimpanan saat diminta.
3. Ekstrak project (anggap `PlayAll.zip` ada di folder Download):
   ```
   cd ~ && unzip ~/storage/downloads/PlayAll.zip && cd ~/PlayAll
   ```
4. Login GitHub (izin `workflow` wajib supaya file Actions bisa di-push):
   ```
   gh auth login -s workflow
   gh auth setup-git
   ```
   Pilih: GitHub.com → HTTPS → Login with a web browser. Salin kodenya, lalu buka link yang muncul.
5. Isi identitas, lalu buat repo dan upload:
   ```
   git config --global user.name "NamaKamu"
   git config --global user.email "email@kamu.com"
   git init -b main
   git add .
   git commit -m "PlayAll versi awal"
   gh repo create PlayAll --public --source=. --push
   ```
6. Buka repo di browser, masuk ke tab **Actions**, dan tunggu sekitar 5–10 menit.
   Kalau sudah centang hijau, APK ada di bagian **Releases** di halaman repo. Download, lalu install.

### Update setelah mengubah kode
```
cd ~/PlayAll
git add . && git commit -m "pesan perubahan" && git push
```
Setiap kali push, APK baru otomatis dibuild. APK baru bisa langsung di-install menimpa versi lama (save game tidak hilang), karena kunci tanda tangannya tetap (`keystore/debug.keystore`).

## Cara main

1. Salin folder game PC ke HP/tablet, apa adanya (tidak perlu diubah).
2. Buka PlayAll, tekan **🎮 Pilih game (.exe)**.
   Pertama kali, aplikasi akan meminta izin **Akses semua file**. Nyalakan izinnya, lalu kembali ke aplikasi.
3. Masuk ke folder game dan pilih file `.exe`-nya (misalnya `Game.exe`).
4. PlayAll langsung mengenali engine-nya dan menjalankan game **dari folder aslinya, tanpa menyalin file**.
   Game juga otomatis masuk daftar, jadi lain kali cukup ketuk namanya.
5. Masih punya game berbentuk ZIP? Pilih file `.zip` di penjelajah yang sama. ZIP tetap perlu diekstrak sekali.
6. Tekan lama nama game untuk ganti nama atau menghapusnya dari daftar. Folder aslinya tidak ikut terhapus.

## Fitur saat bermain (menu ☰)

- **Ukuran layar**: Asli (pas layar, default), 720p, 1080p, 2K (hanya yang muat di layarmu), atau Penuh (stretch)
- **Bahasa game**: English (default), Indonesia, Jepang, China, Korea. Game multi-bahasa memilih bahasanya dari sini.
- **Tombol panah (D-pad) + tombol**: bisa digeser, diganti fungsinya, dibesarkan/dikecilkan, dan ditambah. Susunannya disimpan per game.
- **Cheat** (khusus RPG Maker MV/MZ)

## Patch terjemahan

- Game folder biasa: timpa file game dengan file patch seperti biasa, lalu jalankan dari PlayAll.
- Game yang dibongkar dari .exe: taruh patch terjemahan (misalnya folder `www/` atau `data/`) di sebelah .exe. File patch otomatis didahulukan daripada file hasil bongkaran, persis seperti di PC.

## Layar utama

- Grid game memakai gambar judul/logo game. Tekan lama kartu untuk mengganti gambarnya.
- ⚙ Pengaturan: wallpaper (galeri atau warna bawaan) dan animasi pembuka.

## Menu cheat (RPG Maker MV/MZ)

Tombol **CHEAT** ada di pojok kanan atas saat bermain. Cheat hanya bisa dipakai setelah masuk ke dalam game (bukan di layar judul).

- 💰 Tambah uang
- ⭐ Naik level semua anggota party
- 💪 Tambah stat (ATK, DEF, MAT, MDF, AGI, LUK, HP & MP maks)
- ❤️ Pulihkan HP & MP
- 🎒 Semua item ×99 + semua senjata & armor (key item tidak ikut, supaya cerita tidak rusak)
- 🛡️ God mode: tidak bisa kena damage
- 👻 Tembus tembok
- 🚫 Matikan pertarungan acak
- 🔢 Ubah variabel / 🔀 ubah switch game (untuk yang sudah paham)

Kode cheat ada di `app/src/main/assets/cheats.js`, jadi gampang kalau mau menambah cheat baru.

## Batasan saat ini

- Game MV/MZ yang memakai plugin khusus Windows/NW.js (misalnya membaca file langsung pakai `require('fs')`) bisa error.
- Save game MV/MZ disimpan di dalam aplikasi. Menghapus game atau uninstall aplikasi akan menghapus save-nya.

## Struktur project

```
app/src/main/java/com/playall/launcher/
  MainActivity.kt     layar daftar game + impor
  GameActivity.kt     pemutar game (WebView) + menu cheat
  EngineDetector.kt   deteksi engine dari file penanda
  Importer.kt         salin folder / ekstrak ZIP
  GameFileHandler.kt  menyajikan file game ke WebView
  GameLibrary.kt      daftar game tersimpan
  Game.kt             data game + daftar engine
app/src/main/assets/cheats.js   kode cheat MV/MZ
.github/workflows/build.yml     build APK otomatis
```

## Lisensi

Saat core EasyRPG Player (GPLv3) dan mkxp-z (GPLv2+) ditambahkan, project ini wajib tetap open source dengan lisensi GPL yang sesuai.
