# Instrucciones para trabajar en este repositorio

Sitio personal de ale634 publicado con GitHub Pages en https://ale634.github.io. El README.md explica la estructura completa.

## Reglas

- Sin paso de compilación: HTML, CSS y módulos ES nativos (`<script type="module">`). No agregues bundlers, npm ni frameworks.
- Textos de la interfaz en español rioplatense/paraguayo con voseo ("tocá", "elegí"). Comentarios del código en español.
- El usuario trabaja desde un celular Android: todo tiene que funcionar bien a 360–400 px de ancho, con botones de 44 px o más.
- Repositorio público: nunca subas claves de servicios, contraseñas ni datos del trabajo del usuario. Si una función necesita una clave, que el usuario la cargue en la página y quede solo en su navegador (localStorage).
- No cambies las claves de localStorage `cpy.favs`, `cpy.cat`, `cpy.mode` y `cpy.rmode`: tienen lo que el usuario guardó.
- Ajustes y datos van en los archivos de configuración (`mapa/js/config.js`, `categorias.js`, `paletas.js`), no sueltos en la lógica.
- Una función nueva del mapa va en su propio archivo de `mapa/js/` con una función `iniciarX()` llamada desde `main.js`. El mapa compartido está en `app.map` (`estado.js`).
- Páginas nuevas: copiar `plantilla/`, usar `compartido/tema.css` y `compartido/pagina.css`, y sumarlas a `paginas.js`.
- Al terminar un cambio, actualizá el README si cambia la estructura o dónde se modifica algo.

## Cómo probar

Los módulos ES no funcionan abiertos como archivo: serví la carpeta con `python3 -m http.server` y abrila en un navegador sin interfaz (Playwright + Chrome) con tamaño de celular (390×844). Si no hay acceso a internet para los mapas, interceptá los pedidos a `tiles.openfreemap.org`, `api.open-meteo.com` y `routing.openstreetmap.de` con respuestas de prueba. Revisá que no haya errores de página y mirá capturas de pantalla antes de subir.

## Cómo publicar

Commit en `main` y `git push`. GitHub Pages publica en uno o dos minutos. El archivo `.nojekyll` hace que los archivos se sirvan tal cual.
