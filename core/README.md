# Core Windows PlayAll

PlayAll versi lengkap menjalankan game PC (.exe) memakai **Winlator Ludashi**
(https://github.com/StevenMXZ/Winlator-Ludashi, GPL-3.0), yang dibangun di atas:

- Winlator oleh brunodev85, Winlator Cmod oleh coffincolors, Winlator Bionic oleh Pipetto-crypto
- Wine (winehq.org), Box64 oleh ptitSeb, FEX-Emu, Mesa Turnip, DXVK, VKD3D, dan proyek lain
  yang tercantum di THIRD_PARTY_NOTICES Winlator Ludashi

Cara kerjanya:
- `LUDASHI_COMMIT` = versi source Winlator Ludashi yang dipakai (ganti untuk update core)
- `merge.py` = menggabungkan kode PlayAll ke source tersebut saat build di GitHub Actions
- `bridge/WindowsCoreImpl.kt` = penghubung PlayAll -> Winlator (menjalankan file .exe)

Karena memakai kode GPL-3.0, PlayAll versi lengkap juga berlisensi GPL-3.0.
