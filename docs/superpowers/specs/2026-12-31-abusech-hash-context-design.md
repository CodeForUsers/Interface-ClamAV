# Contexto de malware para detecciones de ClamAV

Fecha: 2026-12-31

## Objetivo

Cuando ClamAV ya haya detectado un archivo, la columna Contexto podrá decir si ese archivo aparece en MalwareBazaar o en URLhaus. La consulta usa solo el hash SHA-256. El archivo no sale de este equipo.

## Decisiones ya aprobadas

- Solo se consultan archivos que ClamAV haya detectado, o su copia en cuarentena.
- Se envía el hash. No se sube el archivo y no se descarga ninguna muestra.
- Hace falta una Auth-Key gratuita de abuse.ch, guardada en Ajustes.
- La misma clave sirve para MalwareBazaar y para URLhaus.
- CIRCL hashlookup sigue igual: una coincidencia allí significa archivo conocido, no archivo limpio.
- Sin clave, o si la clave es rechazada, el contexto de abuse.ch no se consulta y CIRCL sigue funcionando.
- Si el hash no aparece, eso no significa que el archivo esté limpio. ClamAV ya lo detectó.
- Los textos nuevos van en español, inglés, alemán y serbio en escritura latina.
- El README sigue en español.
- La ventana pide los datos a Java. La página no llama a las APIs.

## Qué no entra

- Consultar el hash de todos los archivos del escaneo.
- Subir archivos a VirusTotal, MetaDefender, Internxt u otro analizador.
- Scraping de esas webs.
- Descargar muestras de MalwareBazaar.
- Comprobador de contraseñas, consulta de URL y firmas extra de Fangfrisch. Cada una queda para un diseño aparte.
- Sustituir el veredicto de ClamAV por el de otra fuente.

## Pantalla

En Escaneo, la tabla de amenazas conserva archivo, detección y contexto.

La columna Contexto puede mostrar, en este orden y solo si hay dato:

- `MalwareBazaar: <familia>` cuando MalwareBazaar conoce el hash y trae familia.
- `MalwareBazaar: conocido` cuando lo conoce y no trae familia.
- `URLhaus: <firma>` cuando URLhaus conoce el hash y trae firma.
- `URLhaus: conocido` cuando lo conoce y no trae firma.
- El texto actual de CIRCL, `Conocido: <nombre>`, si CIRCL tiene el hash.

Si ninguna fuente aporta dato, se mantiene `Sin coincidencia`.

Mientras llega la respuesta, la celda puede seguir vacía o con el texto de CIRCL si esa consulta ya terminó. Una fuente lenta no borra lo que otra ya mostró.

En Ajustes, debajo del token de Cloudflare Radar, hay un bloque para la Auth-Key de abuse.ch:

- Campo de contraseña para pegar la clave.
- Estado: sin clave, o clave guardada.
- Guardar, quitar y un enlace para crear la clave en `https://auth.abuse.ch/`.
- Una nota breve: la clave se guarda solo en este equipo y se usa para consultar hashes de archivos ya detectados.

Sin clave, el bloque dice que MalwareBazaar y URLhaus no se consultan.

## Datos

Java calcula el SHA-256 del archivo detectado, o de la copia en cuarentena si el original ya no está. Ese cálculo ya existe para CIRCL y se reutiliza.

Con clave guardada, Java consulta en este orden:

1. MalwareBazaar: `POST https://mb-api.abuse.ch/api/v1/` con cabecera `Auth-Key` y cuerpo `query=get_info` y `hash=<sha256>`.
2. URLhaus: `POST https://urlhaus-api.abuse.ch/v1/payload/` con cabecera `Auth-Key` y cuerpo `sha256_hash=<sha256>`.
3. CIRCL, como ahora.

La clave se guarda en el directorio de datos, en un archivo solo legible por el usuario cuando el sistema lo permite, igual que el token de Radar. El estado que recibe la página dice si hay clave guardada. La clave no vuelve a la página, no entra en el registro y no entra en el historial.

Las consultas salen solo después de un escaneo con detecciones, y solo para esas detecciones. Un escaneo sin detecciones no llama a abuse.ch.

## Fallos

- Sin clave: no hay llamada a abuse.ch. CIRCL sigue.
- Clave rechazada (`no_auth_key`, `wrong_auth_key` o equivalente): se deja de consultar abuse.ch en ese escaneo y Ajustes indica que la clave fue rechazada. CIRCL sigue.
- Hash desconocido (`hash_not_found` o `no_results`): esa fuente no añade texto.
- Red caída, tiempo agotado o respuesta ilegible: esa fuente no añade texto. El escaneo y las demás fuentes siguen.
- Archivo ya no disponible: se mantiene `Sin coincidencia` si ninguna fuente respondió.

Un fallo de contexto no cambia la detección, la cuarentena ni la acción elegida.

## Pruebas

Las pruebas usan un servidor HTTP local. No llaman a abuse.ch ni a CIRCL.

- Sin clave, MalwareBazaar y URLhaus no reciben ninguna petición.
- Con clave, un hash conocido en MalwareBazaar muestra la familia, y uno conocido en URLhaus muestra la firma.
- Un hash desconocido en ambas no inventa un veredicto de limpieza.
- Una clave rechazada deja CIRCL disponible y marca la clave como rechazada.
- La clave no aparece en el estado publicado ni en ningún archivo de caché.
- Si el archivo en cuarentena es el que queda, se hashea esa copia.

## Textos y README

Los textos nuevos de la columna Contexto y del bloque de Ajustes se añaden a los cuatro catálogos.

El README, en español, explica que tras una detección la aplicación puede consultar el hash en MalwareBazaar y URLhaus si hay Auth-Key, que el archivo no se sube, y que la ausencia en esas bases no declara el archivo limpio.
