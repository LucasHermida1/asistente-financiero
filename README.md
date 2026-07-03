# Asistente Financiero

Asistente personal por voz con foco financiero, para **Android nativo (Kotlin + Jetpack Compose)**.
Le hablas en lenguaje natural ("gasté 500 en el supermercado", "¿cuánto me queda disponible este
mes?") y la app actualiza saldos, vencimientos, gastos y lugares, razonando con un modelo de
lenguaje.

## Por qué lo hice

Estaba cansado de llevar la cuenta mental de mis finanzas y de que las apps del rubro exijan una
carga manual disciplinada que nunca sostengo. Quería algo al revés: hablarle al teléfono en un
segundo ("pagué el alquiler", "cargá 800 de nafta") y que el sistema mantenga solo el estado al
día y me diga lo único que me importa: **cuánto puedo gastar de verdad** este mes sin comerme lo
que ya está comprometido.

Lo construí para mi propio uso diario. **Este repositorio es una versión pública y genérica de ese
sistema**: la lógica y el diseño son los mismos que uso, pero los datos que trae sembrados
(obligaciones, lugares, montos) son de ejemplo y la configuración es neutra. Lo comparto como
muestra de lo que armé.

## La idea central

**SQLite (Room) = memoria. Un modelo de lenguaje (LLM) = razonamiento. Kotlin = pegamento.**

No hay backend propio: el estado vive local en Room y la app llama directo a la API del modelo. En
cada interacción se arma un contexto compacto `[estado + frase + movimientos recientes]`, el modelo
devuelve un **JSON estructurado con acciones**, y la app las aplica sobre el ledger. La precisión
financiera vive en el ledger; el modelo solo razona y propone acciones.

```
voz → texto → leer estado (Room) → [estado + frase + instrucciones]
    → POST a la API → JSON con acciones → aplicar → responder
```

## Stack

- **Kotlin** + **Jetpack Compose** (UI declarativa, Material 3).
- **Room** (sobre SQLite) para persistencia; procesador de anotaciones **KSP**.
- **OkHttp** + **kotlinx.serialization** para la API y el parseo del JSON.
- **Corrutinas / Flow** para la capa reactiva.
- Voz: `SpeechRecognizer` nativo (entrada) + TTS (salida), con voz neuronal opcional
  y _fallback_ al TTS del sistema.
- minSdk 26 (Android 8.0, por `java.time`), targetSdk/compileSdk 34, JDK 17.

## Cómo correrlo

1. Clona el repo y ábrelo en **Android Studio** (o usa `gradlew` desde la terminal).
2. Copia `local.properties.example` a **`local.properties`** y completa:
   - `sdk.dir` → la ruta de tu Android SDK (Android Studio suele autogenerarla).
   - `ANTHROPIC_API_KEY` → clave de la API del modelo (la app la usa en runtime). Se obtiene en la
     consola del proveedor. **`local.properties` está gitignoreado: las claves nunca se suben.**
   - `ELEVENLABS_API_KEY` → *(opcional)* voz neuronal para el TTS. Sin ella, usa la voz del sistema.
3. Conecta un dispositivo con **depuración USB** (o un emulador) y ▶ Run.

Desde terminal:

```powershell
.\gradlew.bat assembleDebug     # compilar
.\gradlew.bat installDebug      # instalar en el dispositivo conectado
```

> Las claves se inyectan en tiempo de compilación a `BuildConfig` desde `local.properties`
> (ver `app/build.gradle.kts`). Al no haber backend, viven en el APK: es un diseño pensado para
> **uso personal**, no para distribución pública. Un despliegue real usaría un proxy/backend.

## Qué hace

Seis pantallas, todas reactivas (cualquier acción escribe en Room y la UI se actualiza sola):

| Pantalla         | Qué hace |
|------------------|----------|
| **Home**         | Chat por voz/texto + hero "Disponible" (contador animado, _sparkline_ del saldo, desglose del piso intocable). Modo conversación inmersivo con un **orbe** reactivo a la voz. |
| **Vencimientos** | Obligaciones del ciclo con fecha exacta, estados (facturar / pagar / omitir / editar), historial de ciclos anteriores y alta manual. |
| **Movimientos**  | Historial con buscador, filtro por período y categoría, y total filtrado; edición de notas. |
| **Tarjetas**     | Crédito (ciclos con cierre/vencimiento flexibles, pagables por moneda, cuotas) y débito. |
| **Lugares**      | Mini-CRM con estadísticas del ledger (visitas, total gastado) por lugar. |
| **Ahorro**       | Saldo de la cuenta de ahorro, objetivo del ciclo, depositar/retirar e historial. |

El concepto central es el **"Disponible"**: el dinero realmente libre para gastar tras cubrir el
**piso intocable** (vencimientos sin pagar + resumen de la tarjeta del ciclo + un margen de
seguridad). También modela: ciclo mensual configurable, cuentas en dos monedas (peso + dólar, con
giro bidireccional) porque es el contexto para el que lo diseñé, obligaciones plantilla/instancia,
cuotas derivadas, y consumibles ("¿cuánto me duró?").

## Arquitectura de datos

- **Dinero** siempre en `Long` (centavos), nunca `Double`. Tipo de cambio `Long ×100`.
- **Fechas** con `Instant` / `LocalDate` / `YearMonth`, cada una con su `TypeConverter`.
- **Ledger** (`movimientos`) reducido a `INGRESO`/`EGRESO`: el saldo es una sola query derivada.
- **Obligaciones**: plantilla recurrente vs. instancia concreta del ciclo.
- **Bajas lógicas** (`activa = false`), FKs con índices, `config` de una sola fila.
- Esquemas exportados en `app/schemas/` para versionar migraciones de Room (DB v7).

## Capa reactiva

Las DAOs exponen `Flow`; Room re-emite al cambiar la tabla. El repositorio deriva el estado
(`estadoFlow`, `ciclosTarjetaFlow`, listas…) y el `ViewModel` hace `stateIn(...)`. **No hay refresco
manual**: aplicar una acción cambia la tabla y la UI se entera sola.

## Sistema de diseño

Compose puro (sin librerías de UI extra). Tokens de spacing/shapes/motion en `ui/theme/`
(`Dimens`, `Formas`, `Motion`), paleta extendida con colores por categoría, fuentes **variables**
(Fraunces + Manrope) cargadas por eje de peso, y una biblioteca de componentes reutilizables en
`ui/components/`: cards, data-viz en Canvas animado (donut, anillo de objetivo, sparkline, barra de
ciclo), chips, badges, estados vacíos, contador animado, nav bar custom y micro-interacciones.

## Notas de seguridad

- `allowBackup=false` y `usesCleartextTraffic=false` en el manifiesto (todo HTTPS; la DB no se
  respalda a la nube ni se extrae con `adb backup`).
- Sin logs con datos sensibles, sin componentes exportados salvo el launcher, queries de Room
  parametrizadas, permisos mínimos, archivos en el _sandbox_ de la app.
- Datos en reposo cifrados por el SO (File-Based Encryption atado al lock del dispositivo).
- Las API keys **no** están en el repo: van en `local.properties` (gitignoreado).

## Estructura

```
app/src/main/java/com/example/asistente/
├─ AsistenteApp.kt        Application: aplica restores pendientes y arma DB + repo
├─ data/                  Modelo (entidades, enums, converters, AppDatabase), DAOs,
│                         repositorio (lógica financiera), seeds, backup/sandbox
├─ api/                   SystemPrompt, contrato JSON de respuesta, cliente HTTP del modelo
├─ logic/                 AccionAplicador: acciones del modelo → operaciones del repo
├─ notif/                 Recordatorios (alarmas locales) + receivers
├─ voice/                 Reconocimiento de voz + TTS
└─ ui/                    Activity, ViewModel, theme/, components/, screens/
```

## Licencia

MIT — ver [`LICENSE`](LICENSE).
