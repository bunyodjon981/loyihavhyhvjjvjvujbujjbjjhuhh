# USB Manager Pro (Windows 32-bit / x86)

Kompyuter uchun 32-bit (`x86`) **USB Manager Pro** ilovasi.

## Asosiy imkoniyatlar
- **Avtomatik ishga tushish va fon rejimi**: Bir marta ochilgach Windows yuklanganda avtomatik ravishda tizim treyida (System Tray) ishga tushadi.
- **Haqiqiy USB va Telefon (MTP) aniqlash**: `WM_DEVICECHANGE` va WMI orqali USB fleshka, tashqi disk va USB orqali ulangan telefonlarni darhol aniqlaydi.
- **O'zbek tilida ovozli xabar ("Dud" + TTS)**: USB ulanganda va uzilganda "dud" tovushi bilan o'zbek tilida (`uz-UZ`) qurilma modelini aytadi (internet bo'lmasa lokal kesh va SAPI orqali ishlaydi).
- **3 soniyali o'ng-pastki bildirishnoma**: USB ulanganda ekranning pastki o'ng burchagida USB rasmi bilan 3 soniyali xabar chiqadi.
- **To'liq xotira va fayl boshqaruvi**: Umumiy, band va bo'sh joy (GB / MB), fayl tizimi va seriya raqamini ko'rsatadi; USB fleshka va telefon xotirasidagi barcha fayllarni ko'rish, ochish va kompyuterga nusxalash imkonini beradi.

## GitHub orqali tayyor `.exe` olish
1. Loyihani GitHub repository ga yuklang (`main` yoki `master` branchga).
2. GitHub -> **Actions** -> **Build USB Manager Pro 32-bit EXE** ishga tushadi.
3. **Artifacts** bo'limidan `USB-Manager-Pro-32bit-EXE` arxivini yuklab oling:
   - `USBManagerPro_Setup_x86.exe` — Kompyuterning Ilovalar bo'limiga o'rnatuvchi 32-bit Setup fayl.
   - `USBManagerPro.exe` — O'rnatishsiz ishlaydigan 32-bit portable fayl.
