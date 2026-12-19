# RifaPro

Aplicación Android nativa (Kotlin + Jetpack Compose + Material 3) para organizar **rifas y sorteos del 00 al 99**, con backend en tiempo real en **Cloudflare Workers + D1** y actualizaciones automáticas OTA desde **GitHub Releases**.

## Funciones principales

- **Tabla completa del 00 al 99**: colores claros para diferenciar **Libre**, **Reservado**, **Pagado** y **Solicitado**.
- **Datos por número**: nombre de la persona, teléfono/WhatsApp, nota o referencia de pago, y cambio rápido de estado.
- **Selección múltiple**: asigna varios números a una misma persona en un solo paso.
- **Monedas soportadas**: **Colones (`₡`) por defecto**, **Dólares (`$`)** y **Euros (`€`)**, con precio configurable por número.
- **Imagen opcional de la rifa**: agrega una foto desde tu galería; se incluye automáticamente en la tarjeta PNG compartida y en el enlace interactivo.
- **Compartir como imagen**: genera una imagen PNG de alta resolución (1080px, estilo claro u oscuro) con la foto, el título, premio, precio, tabla 00–99, lista de números disponibles, datos de pago y enlace.
- **Compartir como enlace interactivo en vivo**: tus clientes abren el link desde cualquier celular, eligen sus números disponibles, ven el total en tiempo real, escriben su nombre y envían la solicitud.
- **Notificaciones en la app**: las solicitudes llegan en segundos mientras la app está abierta y periódicamente en segundo plano (`JobScheduler`), con botones de **Aceptar como Reservado**, **Aceptar como Pagado** o **Rechazar**.
- **Directorio de compradores**: agrupa los números por persona, muestra totales pagados y pendientes, permite marcar todo como pagado en un toque, enviar recordatorio por WhatsApp y compartir **comprobante digital PNG**.
- **Ruleta / Sorteo ganador**: sorteo animado aleatorio (entre Pagados, Pagados + Reservados o Todos), ingreso manual del número oficial (ej. Lotería Nacional) y **tarjeta PNG del ganador**.
- **Multi-rifa, búsqueda, historial, estadísticas y respaldos**: exporta a **CSV (Excel)** o respalda/restaura en **JSON**.
- **Modo oscuro y claro** (plus seguir el sistema).
- **Actualizador integrado (OTA)**: botón **Buscar actualización** en *Más* que descarga e instala el nuevo APK directamente desde GitHub Releases sin perder tus rifas.

## Descarga e instalación

Descarga la última versión lista para instalar desde la sección de [Releases](https://github.com/farrietap202/rifa-pro/releases/latest).

## Arquitectura del repositorio

- `app/` — Aplicación Android (Kotlin, Jetpack Compose, Material 3, OkHttp, Coil, DataStore).
- `cloudflare-worker/` — API REST + página pública interactiva (`/r/:code`) desplegada en Cloudflare Workers con D1.
- `.github/workflows/android-release.yml` — Compilación y publicación automática del APK al crear un tag `v*`.

## Desarrollo

```bash
# Ejecutar pruebas unitarias
gradle testDebugUnitTest

# Compilar APK release firmado (requiere signing.properties + keystore)
gradle assembleRelease
```
