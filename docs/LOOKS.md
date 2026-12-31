# Estilos de Sonet

Sonet trae **estilos**: looks completos que cambian la forma de la app, no
solo los colores. En **Ajustes → Pantalla e idioma → Estilos** (Classic) o
**Ajustes → Pantalla e idioma → Estilos** (Immersive) eliges un estilo
incluido, importas uno desde un archivo `look.json` de tu teléfono o desde
un link https, y borras los que ya no quieras. Cada estilo se muestra con
una mini vista previa de su forma.

Incluidos de fábrica, además de **Sonet** (por defecto, el aspecto de
siempre):

- **Comfy**: esquinas muy redondeadas, tarjetas suaves, más aire,
  mini-reproductor píldora.
- **Hazy**: cristal translúcido reforzado en barras y tarjetas, bordes
  luminosos suaves.
- **Fluent**: superficies planas y esquinas medias, tipo Microsoft.
- **Throwback**: retro, esquinas casi rectas, texto más denso.
- **Minimal**: compacto y sin adornos; oculta el DJ y los podcasts de Home.

## Cómo se combina con los temas

- El **tema de colores** (ver `docs/THEMES.md`) manda en los colores:
  acento, fondo, tarjetas, texto.
- El **estilo** manda en la forma: esquinas, espaciado, tamaño de texto,
  opacidad de superficies y cristal, forma del mini-reproductor y partes
  ocultas.
- Puedes mezclar cualquier estilo con cualquier tema (p. ej. Comfy +
  Catppuccin Mocha).
- Un look de extensión (`ui.style`) sigue mandando en los colores y partes
  que declare.
- Volver a **Sonet (por defecto)** en Estilos regresa la forma de siempre
  sin tocar tu tema de colores.

## Formato `look.json`

```json
{
  "name": "Mi Look",
  "author": "Tu nombre",
  "detail": "Suave y redondeado",
  "style": {
    "corner": 28,
    "coverCorner": 18,
    "spacing": 1.25,
    "textScale": 1.03,
    "surfaceAlpha": 0.92,
    "glassAlpha": 0.82,
    "edgeAlpha": 0.18,
    "pillPlayer": true,
    "rowHeight": 68,
    "hideExtras": false
  }
}
```

- `name` (obligatorio): nombre del estilo. `author` y `detail` son
  opcionales; el detalle se muestra bajo el nombre.
- Los parámetros van en `"style"` o sueltos arriba, sin `"style"`. Todos
  son opcionales; lo que no declares queda como Sonet por defecto. Un
  estilo que no cambia nada se rechaza.
- Parámetros y rangos:
  - `corner`: radio de esquina de tarjetas y botones, en dp (0–40).
  - `coverCorner`: radio de esquina de las portadas, en dp (0–32).
  - `spacing`: espaciado general; 1 es el de siempre (0.7–1.5).
  - `textScale`: tamaño de texto; 1 es el de siempre (0.8–1.3).
  - `surfaceAlpha`: opacidad de tarjetas y superficies (0.3–1).
  - `glassAlpha`: opacidad del cristal de barras y cápsulas (0.3–1).
  - `edgeAlpha`: fuerza del borde luminoso del cristal (0–0.6).
  - `pillPlayer`: `true` para mini-reproductor píldora, `false` para
    tarjeta con las esquinas del estilo.
  - `rowHeight`: alto de fila de lista, en dp (40–84).
  - `hideExtras`: `true` oculta el DJ y los podcasts de Home.

Si el archivo no sirve, la app dice por qué en español y no instala nada.
Los estilos instalados se guardan en el teléfono; borrarlos no toca tu
cuenta ni tus descargas.
