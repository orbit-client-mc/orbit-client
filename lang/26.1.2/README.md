# Textos del cliente 26.1.2

> Solo para los clientes 26.1.2 ya publicados, que leen esta carpeta desde `main`: no la muevas ni la borres.
> El cliente actual usa [`lang/26.3`](../26.3).

Todo texto que ve el jugador sale de estos archivos, uno por idioma (`es.json`, `en.json`…):

- **Esta carpeta**: nombres y descripciones de las tarjetas del menú de módulos y del editor del HUD.
- **`ui/`**: todo lo demás: ajustes y sus opciones, teclas, categorías, botones y pantallas.

El cliente usa el idioma del juego. Si un texto no existe en ese idioma, prueba con el idioma general
(`es_ar` → `es`) y después con inglés.

Los nombres de las teclas en la pantalla de Controles del juego no están aquí: van en los archivos de idioma del
propio Minecraft, en `mods-modern/src/main/resources/assets/pvpclient/lang/` (`en_us`, `es_es`, `es_ar`, `es_mx`), y
solo cambian con una versión nueva del cliente.

Los textos del cliente 1.8.9 están en `lang/1.8.9`, aparte: las pantallas no son iguales en las dos versiones.

## Cómo llegan los cambios a los jugadores

- El jar lleva la copia de estos archivos del momento en que se compiló.
- Al abrir el menú, el cliente descarga además la versión de la rama `main` y la guarda en
  `config/pvpclient-lang-26`. Lo que se edite aquí y llegue a `main` lo ven los jugadores la próxima vez que abran
  el juego, sin publicar otra versión.
- Ni esta carpeta ni `ui/` se pueden mover ni renombrar una vez publicado un cliente que las lea: los clientes
  publicados las buscan siempre en la misma dirección.

## Claves

No cambies las claves: salen de los ids del código. Donde un texto es el mismo que en 1.8.9, también lo es su clave.

| Clave | Qué es |
|---|---|
| `feature.<módulo>.<id>.name` / `.description` | Tarjeta de un módulo (esta carpeta) |
| `hud.<módulo>.<id>.name` / `.description` | Tarjeta de un elemento del HUD (esta carpeta) |
| `setting.<sección>.<ajuste>` | Etiqueta de un ajuste |
| `setting.<sección>.<ajuste>.<opción>` | Nombre de una de sus opciones |
| `setting.<sección>.<ajuste>.unit` | Unidad que va tras el número, si es una palabra |
| `setting.hudFrame.…`, `setting.hudText.…`, `setting.hudRainbow.…` | Ajustes que comparten todos los elementos del HUD |
| `featureKey.<módulo>.<id>.<tecla>` | Tecla que se cambia desde la tarjeta |
| `category.<categoría>` | Pestaña de categoría |
| `text.<módulo>.…` | Cualquier otro texto de pantallas y mensajes |

## Reglas

- Nombre de tarjeta: 40 caracteres como mucho. Descripción: 120, y que quepa en dos líneas de la tarjeta.
  Etiquetas de ajustes y teclas: 40. Otros textos: 300.
- `{0}`, `{1}`… marcan dónde va un valor (un nombre, un número). Deja los mismos marcadores que en `es.json`; puedes
  moverlos dentro de la frase. En el código, un texto que cambia de marcadores necesita una clave nueva: los
  clientes ya publicados descargan estos archivos y siguen pasando los valores de antes.
- Solo texto: sin códigos de color `§` ni saltos de línea, y solo letras que la fuente del menú sabe dibujar
  (las de Europa occidental y `– — … • ← → ↑ ↓ “ ” ‘ ’`). Un texto que no cumple las reglas se ignora, y un archivo
  que no es JSON válido se ignora entero, así que el cliente sigue con lo que tenía.
- `es.json` y `en.json` deben tener todos los textos; los tests de `mods-modern` lo comprueban (`ModuleTextsTest`,
  `UiTextsTest`). Otros idiomas pueden estar incompletos.

Para añadir un idioma, crea `<código>.json` aquí y en `ui/` con el código del juego en minúsculas (`pt_br.json`,
`fr.json`).
