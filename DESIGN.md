---
name: Aetherio Mobile
description: Interfaz Android oscura, gris y compacta para una biblioteca audiovisual personal.
colors:
  ink: "#1F1F1F"
  panel: "#282828"
  raised-panel: "#323232"
  highest-panel: "#3D3D3D"
  cream: "#F5F5F7"
  muted: "#B8B8BC"
  accent: "#E4E4E7"
  accent-container: "#404043"
  on-accent-container: "#F5F5F7"
  on-primary: "#171717"
  outline: "#68686B"
  divider: "#434346"
  success: "#86D9AC"
  warning: "#EAC476"
  error: "#FFB4AB"
  error-container: "#3B191B"
typography:
  headline-large:
    fontFamily: "sans-serif"
    fontSize: "32sp"
    fontWeight: 700
  headline-small:
    fontFamily: "sans-serif"
    fontSize: "25sp"
    fontWeight: 700
  title-large:
    fontFamily: "sans-serif"
    fontSize: "20sp"
    fontWeight: 700
  title-medium:
    fontFamily: "sans-serif"
    fontSize: "16sp"
    fontWeight: 600
  title-small:
    fontFamily: "sans-serif"
    fontSize: "14sp"
    fontWeight: 500
  body-large:
    fontFamily: "sans-serif"
    fontSize: "16sp"
    lineHeight: "24sp"
  body-medium:
    fontFamily: "sans-serif"
    fontSize: "14sp"
    lineHeight: "20sp"
  body-small:
    fontFamily: "sans-serif"
    fontSize: "12sp"
  label-small:
    fontFamily: "sans-serif"
    fontSize: "11sp"
    fontWeight: 500
rounded:
  extra-small: "8dp"
  small: "12dp"
  medium: "16dp"
  large: "20dp"
  extra-large: "24dp"
  play: "14dp"
  profile-card: "18dp"
spacing:
  gap-small: "8dp"
  gap-medium: "12dp"
  inset-card: "16dp"
  inset-page: "20dp"
  inset-wide: "24dp"
components:
  detail-play:
    backgroundColor: "{colors.accent}"
    rounded: "{rounded.play}"
    padding: "17dp 18dp"
  round-action:
    textColor: "{colors.cream}"
    size: "48dp"
  settings-search:
    rounded: "{rounded.extra-large}"
  palette-card:
    rounded: "{rounded.medium}"
    padding: "{spacing.inset-card}"
  profile-card:
    rounded: "{rounded.profile-card}"
    padding: "18dp"
  floating-navigation:
    rounded: "{rounded.extra-large}"
    padding: "5dp"
  format-chip:
    textColor: "{colors.cream}"
---

# Design System: Aetherio Mobile

## Overview

Interfaz Android nativa en Jetpack Compose: gris carbón predeterminado, superficies escalonadas, portadas protagonistas y controles compactos redondeados. Mantiene la continuidad visual con Aetherio de escritorio sin sustituir las convenciones de interacción de Android.

La dirección está elegida por el usuario; este documento describe el código existente, no propone otra identidad. Las preferencias guardadas y el único perfil local se conservan.

**Key Characteristics:**
- Gris predeterminado; color alternativo solo desde Apariencia.
- Tarjetas compactas, bordes discretos y texto claro.
- Imágenes intactas con protección de lectura superpuesta.

Fuentes: `ui/Theme.kt`, `Components.kt`, `ThemeColorSettings.kt`, `HomeScreen.kt`, `ProfileSpace.kt`, `SettingsScreen.kt`, `DetailTitle.kt`, `DetailScreen.kt` y `player/PlayerScreen.kt`, dentro del paquete de la aplicación. Los valores del YAML son normativos para la paleta GRAY. `dp` y `sp` son unidades nativas Android, no CSS.

## Colors

### Primary

`accent` identifica acciones y selecciones; `accent-container` y `on-accent-container` forman los contenedores seleccionados. El esquema Material asigna `on-primary` a los botones estándar; la acción de reproducción de ficha usa su color de fondo de ficha como texto.

### Neutral

`ink` es el fondo; `panel`, `raised-panel` y `highest-panel` ordenan las superficies. `cream` es texto principal y valoración; `muted`, información secundaria. `outline` y `divider` separan sin marcos pesados. Los estados conservan `success`, `warning`, `error` y `error-container`.

GRAY es el valor inicial y el fallback si no hay una preferencia válida; nunca fuerza un reinicio. Apariencia ofrece también TEAL, VIOLET, BLUE, GREEN, PINK y AMBER. TEAL cambia además los cuatro niveles de superficie; las demás alternativas conservan la base gris. Los tokens cromáticos activos se resuelven en `Theme.kt`, no desde este YAML estático.

## Typography

Sans-serif del sistema mediante `FontFamily.SansSerif`; sin nuevas fuentes empaquetadas. La jerarquía explícita figura en el YAML; los roles Material no sobrescritos mantienen sus valores predeterminados. No deducir interlineados donde el tema no los declara.

`DetailTitle` ajusta el tamaño según la palabra más ancha medida y el ancho disponible, con límite inferior `bodyLarge`. Medición y render comparten estilo ajustado, `maxLines` y `overflow`. El fallback final fuera de la imagen permite todas las líneas y usa Clip; durante la carga o dentro de la imagen limita a tres y usa Ellipsis. El título almacenado no se modifica. Un logo válido conserva su marco de 72 dp en compacto o 112 dp en normal; solo el fallback final puede ampliar el alto.

## Layout

Listas verticales y carruseles horizontales, márgenes habituales de 18–24 dp y separaciones de 8–16 dp. Inicio y ficha limitan el bloque central de metadatos a 600 dp; sus composiciones distinguen anchos menores de 600 dp. Las portadas compartidas usan proporciones 2:3 o 16:9.

La navegación flotante ofrece Inicio, Calendario, Biblioteca y Ajustes, con búsqueda separada; puede contraerse. Sus destinos miden 48–70 dp de ancho y 54 dp de alto, o 48 dp en compacto. Se reserva espacio inferior para navegación y se aplican insets de sistema/teclado en los contenedores correspondientes.

El reproductor distingue ancho desde 600 dp y alto compacto por debajo de 360 dp; usa `safeDrawing`. Son ramas observadas en código, no una validación visual de tablet. El objetivo táctil es al menos 48 dp; no se certifica aquí el cumplimiento de cada control.

## Elevation & Depth

Predominan los niveles tonales y los bordes finos de 1 dp con opacidad contextual. No imponer una prohibición global de sombras: navegación y búsqueda flotantes llevan sombra de 8 dp. El reproductor usa translucidez sin desenfoque del vídeo; los paneles no superpuestos al vídeo usan `GlassPanelAlpha` (.94).

En la cabecera principal de perfil, `protectHeader` superpone negro .72 al inicio, negro .80 al 55 % y finalmente `Ink`. No transforma ni reemplaza la foto guardada. La previsualización del editor conserva su degradado distinto; no extender esa protección a todas las imágenes por defecto.

## Shapes

La escala Material explícita va de `extra-small` a `extra-large`. Las portadas y la reproducción principal de ficha tienen radio propio `play`; las tarjetas de perfil y grupos de ajustes usan `profile-card`. Los avatares y las acciones redondas son círculos.

No todos los botones tienen radio de 14 dp: los `Button`, `OutlinedButton` y `TextButton` sin `shape` explícito conservan su forma Material predeterminada. La navegación usa 24 dp, sus destinos 18 dp y la búsqueda flotante 22 dp.

## Components

- **Acción principal de ficha:** superficie seleccionable de radio `play`, acento cuando está habilitada, relleno horizontal 18 dp y vertical 17 dp; estado no disponible con superficie y texto secundarios.
- **RoundAction:** círculo de 48 dp, `Panel` con `ButtonSurfaceAlpha`, borde claro .14 y descripción accesible. La transparencia cambia las opacidades, no la función.
- **Tarjetas:** selección de paleta con radio `medium`, relleno `inset-card` y borde de acento al seleccionar; perfil con radio `profile-card`, relleno 18 dp y avatar circular. Los grupos de ajustes separan filas con líneas discretas.
- **Campos:** `OutlinedTextField` nativo; la búsqueda de ajustes tiene radio `extra-large`, fondo claro .045 y borde inactivo .09. Foco, error, teclado y deshabilitado siguen Material salvo personalización explícita.
- **Chips:** `FilterChip` Material para formato y filtros, con estado seleccionado; no inventar una forma o animación global.
- **Navegación:** contenedor tonal translúcido, destino activo en `AccentContainer` y etiqueta/icono en `Accent`; el resto en `Muted`. Mantener semántica de pestaña y selección.
- **Reproductor:** controles circulares, volumen y progreso nativos; superficies translúcidas con borde blanco .16. Los controles inactivos reducen su tinta a .35. Esta descripción proviene del código, no de un render visual aprobado.

El sidecar `.impeccable/design.json` contiene siete ilustraciones HTML/CSS autónomas para consultar los patrones y rampas tonales sintetizadas en OKLCH para visualizar cada color. Sus píxeles, estados hover, anillos de foco y rampas son aproximaciones de previsualización, no unidades Android ni estilos de producción. La app no incorpora HTML, fuentes ni imágenes nuevas por esta documentación.

## Do's and Don'ts

### Do:
- **Do** Mantener gris como fallback y respetar la paleta y transparencia guardadas.
- **Do** Conservar funciones, rutas y el único perfil local.
- **Do** Medir y renderizar el título con el mismo estilo ajustado y los mismos límites.
- **Do** Proteger el texto de la cabecera sin alterar la fotografía original.

### Don't:
- **Don't** Aplicar radio de 14 dp a todos los botones ni sustituir estados Material por CSS.
- **Don't** Añadir recursos raster o tipográficos empaquetados para reproducir las ilustraciones.
- **Don't** Interpretar una captura de carga como evidencia del contenido final.
- **Don't** Extender la aprobación de los dos ajustes a accesibilidad global, reproducción o tablet.

La disposición de revisión es **ship únicamente para el ajuste de líneas del título y el contraste de cabecera sobre foto**, revisados en el Xiaomi 22101320G. Las capturas reales de biblioteca/calendario solo acreditan estados iniciales o de carga; no hay evidencia visual de reproductor ni tablet. Esta documentación no constituye una auditoría global ni una nueva ejecución de pruebas.
