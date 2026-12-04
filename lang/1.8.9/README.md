# Textos de los módulos (cliente 1.8.9)

Nombres y descripciones de las tarjetas del menú de módulos y del editor del HUD, un archivo por idioma:
`es.json`, `en.json`… El cliente usa el idioma del juego. Si un texto no existe en ese idioma, prueba con el
idioma general (`es_ar` → `es`) y después con inglés.

## Cómo llegan los cambios a los jugadores

- El jar lleva la copia de estos archivos del momento en que se compiló.
- Al abrir el menú, el cliente descarga además la versión de la rama `main` y la guarda en
  `config/pvpclient-lang`. Lo que se edite aquí y llegue a `main` lo ven los jugadores la próxima vez que abran
  el juego, sin publicar otra versión.
- Esta carpeta no se puede mover ni renombrar: los clientes publicados la buscan siempre en la misma dirección.

## Reglas

- Cada clave es `feature.<módulo>.<id>.name` / `.description`, o `hud.<módulo>.<id>.name` / `.description`.
  No cambies las claves: salen de los ids del código.
- Nombre: 40 caracteres como mucho. Descripción: 120, y que quepa en dos líneas de la tarjeta.
- Solo texto: sin códigos de color `§` ni saltos de línea. Un texto que no cumple las reglas se ignora, y un
  archivo que no es JSON válido se ignora entero, así que el cliente sigue con lo que tenía.
- `es.json` y `en.json` deben tener todas las tarjetas; los tests de CI lo comprueban (`ModuleTextsTest`). Otros
  idiomas pueden estar incompletos.

Para añadir un idioma, crea `<código>.json` con el código del juego en minúsculas (`pt_br.json`, `fr.json`).
