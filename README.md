# Klávesnice pro počítadlo kulečníku (Bluetooth HID)

Jednoduchá Android aplikace, která promění telefon v bezdrátovou Bluetooth klávesnici pro ovládání počítadla kulečníku na PC. Sestavení APK probíhá automaticky přes GitHub Actions bez nutnosti instalovat Android Studio.

## Mapování tlačítek
- **Hráč** -> `a`
- **1** -> `b`
- **2** -> `c`
- **10** -> `d`
- **20** -> `e`
- **-** -> `f`
- **000** -> `g`

## Jak získat instalační APK přes GitHub
1. Vytvořte nový repozitář na GitHubu a nahrajte do něj všechny soubory z tohoto archivu (včetně složky `.github`).
2. Přejděte na záložku **Actions** ve vašem repozitáři.
3. Spusťte workflow **Build Android APK** (nebo se spustí automaticky po nahrání souborů).
4. Po dokončení klikněte na proběhlý běh a v sekci **Artifacts** stáhněte `kulecnik-bt-klavesnice-debug`.
5. Rozbalte stažený soubor a nainstalujte `app-debug.apk` do svého Android telefonu (vyžaduje Android 9 a novější).
