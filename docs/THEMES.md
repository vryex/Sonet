# Temas de Sonet

Sonet trae temas de colores estilo Spicetify: en **Ajustes → Pantalla e
idioma → Temas** (Classic) o **Ajustes → Pantalla e idioma → Temas**
(Immersive) eliges un tema incluido, importas uno desde un archivo
`theme.json` de tu teléfono o desde un link https, y borras los que ya no
quieras. El tema se aplica en los dos diseños (Immersive y Classic). El tema
por defecto es el aspecto de siempre: negro AMOLED y el acento de siempre.

Incluidos de fábrica: **Sonet Rosa**, Catppuccin (Mocha, Macchiato, Frappé),
Rosé Pine (Main, Moon), Dracula, Nord, Gruvbox y Tokyo Night (Night, Storm).
Las paletas son de sus proyectos; créditos en `THIRD_PARTY_NOTICES.md`.

## Formato `theme.json`

```json
{
  "name": "Mi Tema",
  "author": "Tu nombre",
  "schemes": {
    "Mocha": {
      "accent": "#CBA6F7",
      "background": "#1E1E2E",
      "surface": "#313244",
      "text": "#CDD6F4",
      "muted": "#A6ADC8"
    },
    "Otro esquema": {
      "accent": "#F8027D",
      "background": "#000000"
    }
  }
}
```

- `name` (obligatorio): nombre del tema. `author` es opcional.
- `schemes`: uno o más esquemas de colores por nombre. En la app eliges tema
  y esquema; cada esquema se muestra con puntitos de vista previa.
- Colores por esquema, en `#RRGGBB` o `#AARRGGBB`:
  - `accent` (obligatorio): botones, enlaces, pestaña elegida, interruptores.
  - `background`: fondo de las páginas. Debe ser opaco y oscuro (Sonet usa
    temas oscuros); si eliges un tema con fondo, ese fondo manda sobre el
    negro AMOLED mientras el tema esté puesto.
  - `surface`: tarjetas y superficies elevadas.
  - `text`: texto principal. `muted`: texto atenuado.
  - Alias aceptados: `button` = accent, `page`/`base` = background,
    `card`/`cards` = surface, `subtext`/`subdued` = muted.
- Un solo esquema también puede ir plano, sin `schemes`:

```json
{
  "name": "Plano",
  "colors": { "accent": "#F8027D", "background": "#000000", "surface": "#1C1016" }
}
```

Si el archivo no sirve, la app dice por qué en español y no instala nada.
Los temas instalados se guardan en el teléfono; borrarlos no toca tu cuenta
ni tus descargas. Un look de extensión (`ui.style`) sigue mandando sobre el
tema en los colores que declare.
