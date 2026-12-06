# Mando Samsung (Android, Kotlin + Compose)

Mando a distancia para Samsung Tizen (2016 o posterior). Busca la tele en la red, guarda el permiso
y puede encender la tele por Wi‑Fi (Wake-on-LAN).

## Compilar el APK

### Opción A: Android Studio (PC)
1. Descomprime el zip y abre la carpeta con Android Studio (File → Open).
2. Espera a que termine "Gradle sync" (descarga lo necesario; la primera vez tarda).
3. Build → Build Bundle(s) / APK(s) → Build APK(s).
4. Pulsa "locate" y copia `app-debug.apk` al móvil. Instálalo (permite "orígenes desconocidos").

### Opción B: GitHub Actions (sin instalar nada)
1. Crea un repositorio nuevo en GitHub y sube TODO el contenido de esta carpeta
   (incluida la carpeta oculta `.github`).
2. Pestaña Actions → "Compilar APK" → se ejecuta sola (o "Run workflow").
3. Al terminar, abre la ejecución y descarga el artefacto `MandoSamsung-apk`.

## Primer uso
1. Tele encendida y móvil en la misma Wi‑Fi.
2. Engranaje ⚙ → "Buscar tele en la red" → Conectar.
3. En la tele aparece "¿Permitir?" → Permitir. Solo la primera vez.

## Encender la tele
Funciona si en la tele está activado Ajustes → General → Red → Ajustes de experto →
"Encender con móvil / Wi‑Fi" (el nombre varía según el modelo). La app aprende la MAC
la primera vez que te conectas con la tele encendida.
