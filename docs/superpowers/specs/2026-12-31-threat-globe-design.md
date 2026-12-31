# Globo de actividad en Inicio

Fecha: 2026-12-31

## Objetivo

Añadir en Inicio un globo que gire y muestre actividad de ataques observada por fuentes públicas, con arcos de un país a otro y un bloque del día. El globo no sustituye el estado local de este equipo.

## Decisiones ya aprobadas

- El globo va en Inicio, debajo de las tarjetas locales y de los botones de análisis.
- Sin token, la fuente es la API pública de OffSeq Mirage.
- Si hay un token de Cloudflare Radar guardado en Ajustes, esa pasa a ser la fuente.
- El giro se pausa al pasar el ratón o al pulsar el globo.
- Los textos nuevos van en español, inglés, alemán y serbio en escritura latina.
- El README sigue en español.
- La ventana pide los datos a Java. La página no llama a las APIs.

## Qué no es este mapa

ClamAV analiza archivos de este equipo. El globo no muestra detecciones locales ni el origen de un archivo analizado aquí.

Ninguna de las dos fuentes es el recuento de todos los ataques del mundo. Cada una ve solo lo que registran sus propios sensores o su red. La interfaz nombra la fuente activa.

Mirage publica observaciones de su red de honeypots. Cloudflare Radar publica ataques mitigados en la red de Cloudflare, agregados por país y expresados como porcentaje.

## Pantalla

Inicio conserva:

- Las tarjetas de motor, firmas, último análisis, cuarentena, vigilancia y cortafuegos.
- Los botones de análisis rápido, completo y personalizado.

Debajo aparece el bloque «Actividad observada», con:

- Un globo que gira despacio.
- Arcos del país de origen al país de destino.
- Un resumen al lado: total o países principales del día, hora de la última lectura y crédito a la fuente, con enlace.
- Un aviso breve si se está mostrando una lectura anterior.

Sin datos previos, el globo se ve en reposo y el resumen explica que todavía no hay lectura.

En ventana estrecha, el resumen pasa debajo del globo.

El aspecto sigue el tema claro u oscuro y el acabado translúcido actual. Con movimiento reducido, el globo no gira solo.

## Fuentes

### Mirage, sin token

Consultas, como máximo una vez cada cinco minutos mientras Inicio está visible:

- `GET https://mirage.offseq.com/api/intel/map?days=1&limit=80`
- `GET https://mirage.offseq.com/api/intel/summary?days=1`
- `GET https://mirage.offseq.com/api/intel/top/countries?days=1&limit=5`

Cada punto del mapa trae país y coordenadas de origen, y país y coordenadas de destino. El resumen del día usa el total de eventos. El lateral lista los cinco países de origen con más actividad.

La petición lleva un User-Agent propio de ClamAV GUI. La API anónima admite 120 consultas por minuto; la aplicación se queda muy por debajo y respeta `Retry-After` si recibe 429.

Crédito visible: OffSeq Mirage, con enlace a `https://mirage.offseq.com/data`. Licencia de los datos: CC BY 4.0.

### Cloudflare Radar, con token

El token se pega en Ajustes. Se guarda en la carpeta de datos del usuario, fuera del repositorio. La interfaz, después de guardarlo, solo indica que hay un token. No lo vuelve a mostrar ni lo escribe en registros.

Con token válido, las consultas de las últimas 24 horas son:

- Pares de ataque de capa 7 y de capa 3, de país de origen a país de destino.
- Países de origen y de destino con más peso.

Radar devuelve porcentajes, no un total mundial de ataques. El bloque del día muestra esos porcentajes y la hora `lastUpdated`. Los arcos unen centros de país, porque la API no da la ciudad de cada ataque.

El origen es la ubicación de la IP que ataca. El destino es el país de facturación del sitio protegido.

Crédito visible: Cloudflare Radar, con enlace a `https://radar.cloudflare.com/`. Licencia de los datos: CC BY-NC 4.0. El uso previsto de esta aplicación es no comercial.

Si el token falta o Radar rechaza la consulta, la fuente vuelve a Mirage.

## Datos que llegan a la ventana

Java entrega un único estado del mapa:

- Fuente activa: `mirage` o `cloudflare`.
- Hora de la lectura.
- Si la lectura es la última buena guardada, porque la consulta nueva falló.
- Lista de arcos: país de origen, país de destino, coordenadas y peso.
- Resumen del día: total de eventos en Mirage, o porcentajes y países principales en Radar.
- Aviso, si hace falta mostrarlo.
- Si hay un token guardado, sin incluir el token.

Las coordenadas de Radar salen de una tabla de centros de país incluida en la aplicación. Mirage ya envía coordenadas.

## Comportamiento

- Al abrir Inicio, se muestra enseguida la última lectura guardada, si existe, y después se pide una nueva si la guardada tiene más de cinco minutos.
- Mientras Inicio no está visible, no se consulta.
- Un fallo de red deja la última lectura y un aviso breve.
- Un token incorrecto no borra el mapa de Mirage. Ajustes avisa y el globo sigue con el respaldo.
- Sin lectura previa y sin red, el globo queda en reposo.
- Guardar o borrar el token en Ajustes pide de nuevo el mapa.

## Pruebas

Las pruebas usan respuestas guardadas. No dependen de que Mirage o Radar estén disponibles.

Cubren:

- Lectura de un mapa y un resumen de Mirage.
- Lectura de pares y porcentajes de Radar.
- Uso de Mirage cuando no hay token.
- Vuelta a Mirage cuando Radar rechaza el token.
- Conservación de la última lectura si la consulta falla.
- Ausencia del token en el estado que recibe la ventana y en los registros.

La comprobación visual se hace en la vista previa de la interfaz: globo debajo de las tarjetas, pausa al pasar el ratón, resumen de 24 horas y disposición en ventana estrecha.

## Fuera de alcance

- Mapas de Check Point, Kaspersky u otras páginas sin API pública documentada.
- Geolocalizar archivos analizados en este equipo.
- Bloquear países o crear reglas de cortafuegos a partir del mapa.
- Un servidor local para servir el globo.
