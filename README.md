# ClamAV GUI

Interfaz de escritorio para una suite de análisis basada en ClamAV. Sirve para escanear carpetas, archivos o unidades, actualizar firmas, cargar reglas YARA locales, revisar detecciones con contexto de hashes, vigilar una carpeta, consultar y cambiar las reglas de entrada del cortafuegos de este equipo y, en Linux, consultar el estado de la protección al acceso y lanzar comprobaciones opcionales.

La aplicación no incluye motores externos. Usa el `clamscan` y el `freshclam` instalados en el equipo cuando están disponibles. Si ClamAV no está instalado, o en el primer arranque, abre un asistente que puede descargar la última versión oficial, comprobar su firma y guardar una copia propia en el directorio de datos. Esa copia no pide permisos de administrador y no modifica un ClamAV del sistema. Si ya hay un ClamAV del sistema, la aplicación lo usa y no lo actualiza. Si usas la copia propia y hay una versión oficial más nueva, **Ajustes** muestra **Actualizar ClamAV**.

El instalador de la interfaz no incluye ClamAV, Fangfrisch, YARA, rkhunter ni Lynis. La aplicación no descarga Fangfrisch, YARA, rkhunter ni Lynis. Si cierras el asistente sin instalar ClamAV, la ventana se abre igual, el análisis queda desactivado y puedes volver a abrir el asistente con **Instalar ClamAV**.

Esta suite **no sustituye** la protección integrada del sistema operativo (por ejemplo Windows Defender, XProtect en macOS o las actualizaciones de seguridad del distribuidor en Linux). Es una herramienta complementaria de análisis bajo tu control.

## Requisitos

- Java 25 o posterior
- En el primer arranque con ventana, red para descargar el navegador integrado (Chromium) en el directorio de datos del usuario. Esa descarga del navegador no incluye ClamAV.
- ClamAV, ya instalado o descargado después por el asistente. Si ya está en el equipo, se busca en el PATH o en estas ubicaciones:
  - Windows: `C:\Program Files\ClamAV` o la carpeta indicada por `CLAMAV_HOME`
  - macOS: `/opt/homebrew/bin` o `/usr/local/bin`
  - Linux: `/usr/bin` o `/usr/local/bin`
- Red, si el asistente tiene que descargar ClamAV o si actualizas las firmas.

## Compilar

```bash
mvn -q package
```

El ejecutable queda en `target/clamav-gui.jar`.

## Paquetes

Las releases publican un instalador para cada sistema:

- macOS: `ClamAV-GUI-<versión>-macos-<arquitectura>.dmg`
- Windows: `ClamAV-GUI-<versión>-windows.exe`
- Linux: `ClamAV-GUI-<versión>-linux-<arquitectura>.deb`

Descárgalos desde [las releases del repositorio](https://github.com/CodeForUsers/Interface-ClamAV/releases). Esos instaladores incluyen el entorno Java. No incluyen ClamAV, Fangfrisch, YARA, rkhunter ni Lynis. Si falta ClamAV, el asistente de la ventana puede instalar una copia propia desde los paquetes oficiales.

En macOS la imagen no está firmada por Apple. Si el sistema la bloquea, ábrela con clic derecho y **Abrir**. En Windows, SmartScreen puede avisar porque el instalador no está firmado.

También puedes generar el instalador en el sistema correspondiente. Los scripts `scripts/package-app.sh` (macOS y Linux) y `scripts/package-app.ps1` (Windows) no descargan ni instalan ClamAV. La salida queda en `target/dist/`. El directorio `target/` sigue ignorado por Git. La copia propia de ClamAV, si la pides, la descarga la aplicación ya instalada, no el script de empaquetado.

Necesitas `jpackage` del JDK 25 en el PATH. En Windows hace falta WiX Toolset 3. En Linux hace falta `fakeroot`. Ejemplo en macOS o Linux:

```bash
chmod +x scripts/package-app.sh
scripts/package-app.sh
```

## Ejecutar

```bash
java -jar target/clamav-gui.jar
```

La ventana de escritorio carga la interfaz HTML, CSS y JavaScript desde el propio jar, dentro de un navegador Chromium integrado. La ventana usa superficies translúcidas, con el rojo y el fondo oscuro de ClamAV. No abre un servidor local ni un puerto. En macOS, al ejecutar el jar, la aplicación se relanza con las opciones de JVM que ese navegador necesita.

La primera vez que se abre la ventana, la aplicación descarga el navegador integrado en el directorio de datos y muestra un aviso mientras termina. Las siguientes aperturas reutilizan esa copia. El análisis sin ventana (`--scan`) no abre Chromium.

En el primer arranque de la ventana se abre el asistente de ClamAV. Si el motor ya está en el equipo, el asistente lo indica y deja continuar. Si falta, pide confirmación antes de descargar el paquete oficial y su firma. Después de instalarlo, abre **Ajustes** y pulsa **Actualizar firmas**. La aplicación crea su propia configuración en el directorio de datos del usuario y descarga las firmas ahí, sin pedir permisos de administrador:

- Windows: `%LOCALAPPDATA%\ClamAV GUI`
- macOS: `~/Library/Application Support/ClamAV GUI`
- Linux: `~/.local/share/clamav-gui`

Dentro de ese directorio también guarda la cuarentena (`quarantine`), el historial de escaneos (`history`), las preferencias (`preferences.properties`), el idioma elegido (`language.properties`), el tema (`theme.properties`), la actualización automática de firmas (`autoupdate.properties`), la programación diaria (`schedule.properties`), las reglas YARA (`rules`), la copia de la interfaz (`ui`), el navegador integrado (`jcef-bundle`), la última lectura del mapa (`threat-map.json`), el token opcional de Cloudflare Radar (`radar.token`), la clave opcional de abuse.ch (`abusech.key`), la copia propia de ClamAV (`engine`), si el asistente ya se mostró (`engine-wizard.properties`) y, si usas Fangfrisch, las firmas no oficiales (`unofficial`).

### Ventana

La cabecera permanece visible: muestra el nombre de la aplicación y el estado del motor. A la izquierda hay una barra lateral con seis secciones: **Inicio**, **Escaneo**, **Cuarentena**, **Puertos**, **Protección** y **Ajustes**. Esa barra se puede plegar para dejar solo los iconos, y al pasar el cursor aparece el nombre de cada sección. Si la ventana se estrecha, la barra pasa arriba en una fila. El área de trabajo muestra una sola sección a la vez. Al abrir la ventana, la sección inicial es **Inicio**. La sección activa queda marcada en la barra.

- **Inicio**: estado del motor, fecha de las firmas, último análisis, archivos en cuarentena, vigilancia de carpeta y cortafuegos. Desde aquí están **Análisis rápido**, **Análisis completo** y **Análisis personalizado**. Debajo aparece un globo con la actividad observada por una fuente pública.
- **Escaneo**: destino, límite por archivo, exclusiones, acción, **Escanear**, **Detener**, la tabla de amenazas y el registro.
- **Cuarentena**: archivos aislados, con **Restaurar**, **Eliminar** y **Abrir carpeta**.
- **Puertos**: reglas de entrada del cortafuegos de este equipo.
- **Protección**: **Vigilar carpeta**, **Dejar de vigilar**, **Programar**, el estado de la protección al abrir archivos en Linux y, si esas herramientas existen, **Buscar rootkits** y **Auditar sistema**.
- **Ajustes**: idioma, tema, **Actualizar firmas automáticamente**, el token opcional de Cloudflare Radar, la clave opcional de abuse.ch, **Instalar ClamAV** cuando falta el motor, **Actualizar ClamAV** cuando la copia propia está atrasada, **Actualizar firmas**, **Actualizar firmas extra**, **Abrir reglas**, **Abrir datos**, **Historial** y **Acerca de**.

### Inicio y los tres análisis

**Inicio** muestra si ClamAV está instalado, la fecha de las firmas o si faltan o están antiguas, el último análisis del historial, cuántos archivos hay en cuarentena y si la vigilancia de carpeta está activa. También muestra el cortafuegos cuando se puede leer: listo, apagado, sin cortafuegos compatible, o que la lectura requiere permiso de administrador. En macOS, si `pf` deniega la lectura, **Inicio** indica ese permiso; no presenta el cortafuegos como una lista vacía y limpia.

- **Análisis rápido** analiza las carpetas Descargas y Escritorio del usuario. Si una de las dos no existe, analiza la otra. Si no existe ninguna, la ventana lo indica y no empieza el análisis.
- **Análisis completo** analiza la carpeta personal del usuario.
- **Análisis personalizado** abre **Escaneo**, sin empezar un análisis.

Debajo de esos botones, **Inicio** muestra un bloque compacto con un globo que gira despacio. La imagen de la Tierra es NASA Blue Marble, de dominio público. El giro se pausa al pasar el ratón o al pulsar el globo. Sin token, los arcos y el total del día salen de OffSeq Mirage, que publica lo que ve su red de honeypots. Si guardas en **Ajustes** un token de lectura de Cloudflare Radar, el globo pasa a mostrar los flujos de país a país que mitiga esa red, en porcentaje. Ninguna de las dos fuentes es el recuento de todos los ataques del mundo, ni el origen de un archivo analizado en este equipo. El crédito de la fuente aparece junto al resumen. Si la consulta falla, se mantiene la última lectura guardada.

**Análisis rápido** y **Análisis completo** solo informan detecciones, aunque en **Escaneo** esté elegida la cuarentena o la eliminación. Reutilizan el flujo de escaneo actual y cambian el área de trabajo a **Escaneo** para que veas el progreso, las amenazas y el registro. Si el análisis usa `clamscan`, aplican el límite por archivo y las exclusiones actuales. Si en **Escaneo** está marcada **Usar clamd si está disponible**, ese análisis usa `clamdscan` y no recibe ese límite ni esas exclusiones. Si falta ClamAV, esos dos botones quedan desactivados y **Inicio** muestra **Instalar ClamAV**. Las exclusiones, el límite y el registro siguen en **Escaneo**.

### Idioma

La aplicación está en español, inglés, alemán y serbio en escritura latina. En **Ajustes**, el selector **Idioma** muestra esos cuatro nombres: Español, English, Deutsch y Srpski. Al elegir uno, la ventana se actualiza sin reiniciar y la elección se guarda en `language.properties` dentro del directorio de datos. Al abrir, la aplicación usa el idioma guardado.

Si no hay un idioma guardado, se usa el idioma del sistema cuando es uno de esos cuatro. Un sistema en serbio abre en serbio latino. Cualquier otro idioma del sistema abre en español.

### Tema

En **Ajustes**, el selector **Tema** ofrece **Claro**, **Oscuro** y **Sistema**. El valor por defecto es **Oscuro**. Al elegir uno, la ventana se actualiza sin reiniciar y la elección se guarda en `theme.properties`. **Sistema** sigue el aspecto claro u oscuro del equipo; si no puede leerlo, usa el tema claro.

### Actualización automática de firmas

En **Ajustes**, **Actualizar firmas automáticamente** está activa por defecto. Mientras la ventana está abierta, si las firmas faltan o tienen un día o más y `freshclam` está disponible, la aplicación lanza la misma actualización que **Actualizar firmas**. Lo hace como máximo una vez al día, y no la lanza si ya hay un escaneo u otra actualización en curso. El botón manual sigue disponible aunque desactives la casilla.

### Destinos del escaneo

Elige carpeta, archivo o unidad. Puedes arrastrar varios archivos o carpetas a la ventana, o seleccionar varios en el diálogo de examinar. El primer elemento aparece en el campo de destino y el resto se escanean en la misma ejecución.

El límite por archivo en `0` deja el valor por defecto de ClamAV. Un archivo más grande que ese límite **no se analiza**: ClamAV lo omite y lo trata como limpio. La ventana indica que los archivos por encima del límite no se analizan.

### Exclusiones

En **Exclusiones**, escribe un patrón por línea. Las líneas que empiezan por `dir:` aplican a carpetas; el resto, a archivos. Las líneas vacías y las que empiezan por `#` se ignoran.

Esos patrones son **expresiones regulares de ClamAV**, no comodines del intérprete de órdenes. Un texto como `*.tmp` no excluye los archivos `.tmp` y la ventana muestra un aviso. Para excluir nombres que terminan en `.tmp`, usa por ejemplo `\.tmp$`.

Los escaneos con `clamscan` excluyen siempre los directorios de datos de la aplicación (`quarantine`, `rules`, `unofficial`, `database` e `history`), también cuando analizas la carpeta personal o una unidad. Así un segundo escaneo no vuelve a mover ni a borrar lo que ya está en cuarentena o en las reglas. `clamdscan` no recibe esas exclusiones: usa la configuración propia de `clamd`.

### Acción ante detecciones

En el desplegable **Acción** puedes elegir:

- **Solo informar**: lista las amenazas sin modificar los archivos.
- **Mover a cuarentena**: mueve los infectados a la carpeta de cuarentena de la aplicación. Cada archivo se registra con el destino de la línea `moved to` de ClamAV. Si ClamAV detecta un archivo y no lo mueve, la ventana lo indica y no lo marca como puesto en cuarentena.
- **Eliminar**: borra los infectados; pide confirmación antes de hacerlo.

Si el resumen del escaneo indica `Scanned files: 0`, la ventana no termina solo con **Sin amenazas**: informa de que no se analizó ningún archivo.

### Firmas extra (Fangfrisch)

Si tienes [Fangfrisch](https://github.com/rseichter/fangfrisch) instalado en el PATH (o junto a `clamscan`), **Ajustes** muestra **Actualizar firmas extra**. La aplicación no instala Fangfrisch; solo genera `fangfrisch.conf` en el directorio de datos y ejecuta Fangfrisch (`initdb` la primera vez, luego `refresh`) para que las firmas no oficiales queden en la carpeta `unofficial`. Los escaneos con `clamscan` cargan esa carpeta como base adicional cuando contiene archivos `.ndb`, `.hdb`, `.ldb`, `.yar` o `.yara`. `clamdscan` no carga esa carpeta.

Las firmas de Sanesecurity y otros proveedores pueden usarse según sus condiciones; **no** copies ni revendas esas firmas sin permiso. Las firmas extra pueden aumentar los falsos positivos.

### Reglas YARA

La carpeta `rules` dentro del directorio de datos es para reglas locales (archivos `.yar` o `.yara`) que tú añades; la aplicación no descarga paquetes de reglas. En **Ajustes**, **Abrir reglas** crea la carpeta si falta y la abre en el gestor de archivos. Si hay al menos un archivo de regla válido, el estado muestra **Reglas YARA listas** y los escaneos con `clamscan` añaden esa carpeta como base adicional. Si el siguiente escaneo usará `clamdscan`, la ventana no afirma que esas reglas se vayan a usar. Sin reglas, verás **Sin reglas YARA**. El formato YARA lo interpreta ClamAV al escanear; no hace falta instalar un ejecutable `yara` aparte para este uso.

### Contexto de hashes

Tras un escaneo con detecciones, la tabla de amenazas incluye la columna **Contexto**. Solo entonces la aplicación calcula el SHA-256 de cada archivo detectado (o de la copia en cuarentena). El archivo no se envía.

Si en **Ajustes** hay una clave de [abuse.ch](https://auth.abuse.ch/), consulta [MalwareBazaar](https://bazaar.abuse.ch/) y [URLhaus](https://urlhaus.abuse.ch/). Una coincidencia se muestra como `MalwareBazaar: <familia>` o `URLhaus: <firma>`. Si esa base conoce el hash y no trae nombre, verás `conocido`. La misma clave sirve para las dos consultas y se guarda en `abusech.key`.

También consulta [CIRCL hashlookup](https://www.circl.lu/services/hashlookup/). Una coincidencia se muestra como `Conocido: <nombre>`: significa que el hash está catalogado como archivo conocido en CIRCL. Eso no declara el archivo limpio o seguro.

Si el hash no aparece en esas bases, o falla la consulta, no se inventa un veredicto. Si ninguna fuente aporta dato, verás `Sin coincidencia`. La consulta requiere red y no detiene el escaneo si un servicio no responde. Sin clave, MalwareBazaar y URLhaus no se consultan y CIRCL sigue igual.

### Firmas desactualizadas

Los escaneos con `clamscan` pasan a ClamAV la opción `--fail-if-cvd-older-than=7`: si la base de firmas tiene más de siete días, el análisis no puede terminar como un escaneo limpio. **Escanear** sigue disponible cuando hay una base instalada; la etiqueta de estado puede mostrar **Firmas antiguas** con la fecha del día de firmas. Si la actualización automática está activa y la ventana está abierta, la aplicación intenta actualizar las firmas cuando tienen un día o más. Si siguen antiguas, abre **Ajustes**, pulsa **Actualizar firmas** y vuelve a escanear.

Si `clamdscan` está disponible, la ventana muestra la casilla **Usar clamd si está disponible**. Solo se usa con la acción **Solo informar**. `clamdscan` no recibe las exclusiones, el límite por archivo, las reglas YARA, las firmas extra ni `--fail-if-cvd-older-than=7`. Esas opciones siguen aplicándose a `clamscan`. La aplicación no inicia `clamd`. Las acciones **Mover a cuarentena** y **Eliminar** siguen usando `clamscan`.

### Historial y carpetas de datos

- **Historial**, en **Ajustes**, abre un listado de escaneos guardados; al elegir uno se carga su registro en la ventana.
- **Abrir datos**, en **Ajustes**, abre el directorio de datos del usuario en el gestor de archivos.
- **Cuarentena** muestra los archivos registrados, incluidos los de sesiones anteriores y los de antes de reiniciar la aplicación. Desde esa lista puedes restaurar o eliminar cada archivo. También puedes abrir la carpeta de cuarentena.

**Abrir registro**, en **Escaneo**, muestra el archivo del último escaneo.

### Puertos

La sección **Puertos** lista solo las reglas de entrada del cortafuegos de este equipo. Cada fila muestra el nombre, el puerto o el rango, el protocolo (TCP o UDP) y si la regla permite o bloquea. La lista no recorre todos los números de puerto y no controla los procesos que escuchan.

**Añadir regla** pide nombre, puerto inicial, puerto final, protocolo (TCP, UDP o ambos) y acción (Permitir o Bloquear). Si indicas un solo puerto, el rango es ese puerto. Si el protocolo es ambos, se crean una regla TCP y otra UDP con el mismo nombre, puertos y acción; la lista las muestra como dos filas.

Antes de añadir o quitar una regla, la ventana pide confirmación. El texto nombra el puerto y la acción; si el protocolo es ambos, nombra las dos reglas. Después pide permiso de administrador. Si cancelas la confirmación, no se escribe nada. Si cancelas el permiso de administrador, la sección lo indica.

Leer la lista no pide administrador cuando el sistema entrega esa lectura sin privilegios. Si la lectura exige privilegios, la sección dice que hace falta permiso de administrador y ofrece **Reintentar con permiso de administrador**. **Inicio** muestra el mismo estado de lectura sin permiso; no lo presenta como un cortafuegos limpio. Si el cortafuegos está apagado, la sección lo indica. La aplicación no apaga el cortafuegos y no cambia las reglas de salida.

- **Windows**: usa las reglas de entrada del Firewall de Windows.
- **macOS**: usa el filtro de paquetes `pf`. El cortafuegos de aplicaciones de macOS no gestiona números de puerto, así que esta sección no lo usa. La lista muestra las reglas de entrada que `pf` permita leer. Las reglas nuevas se escriben en un ancla propia de la aplicación. Solo se pueden quitar las reglas creadas por la aplicación; una regla del sistema se muestra y **Quitar regla** permanece desactivado para esa fila. Si leer `pf` está denegado, el panel dice que hace falta permiso de administrador. La aplicación no activa `pf` si está desactivado y no edita `/etc/pf.conf`.
- **Linux**: usa `ufw` cuando está instalado y activo; si no, `firewalld` cuando está en ejecución. Si no hay ninguno de los dos, el panel dice que no hay un cortafuegos compatible. En Linux el nombre mostrado es el del puerto (por ejemplo `8080/tcp`), porque `ufw` y `firewalld` no guardan el nombre que escribiste.

### Vigilancia de carpeta

En **Protección**, **Vigilar carpeta** observa una carpeta que elijas (no incluye subcarpetas). Si la acción es mover a cuarentena o eliminar, la confirmación se pide al empezar a vigilar, no en cada archivo, salvo que cambies después a una acción destructiva. Cuando aparece o se modifica un archivo normal en esa carpeta, la aplicación espera a que el tamaño y la fecha de modificación se estabilicen y luego lo escanea; no bloquea la apertura del archivo. Si el archivo cambia mientras se analiza, se vuelve a encolar al terminar. **Dejar de vigilar** detiene la vigilancia. Si ya hay un escaneo o una actualización de firmas en curso, los archivos detectados esperan en cola y se analizan uno tras otro al terminar el trabajo actual. Mientras dura la vigilancia, la tabla acumula las detecciones de esa sesión y el resultado del último escaneo sigue visible junto al estado de vigilancia. El escaneo usa la acción, las exclusiones y el límite por archivo configurados en la ventana.

### Protección al abrir archivos (Linux)

En Linux, ClamAV puede bloquear malware al abrir archivos con `clamonacc` y el demonio `clamd`. La sección **Protección** muestra si encuentra esos componentes y si `clamd` parece estar en ejecución; **no** inicia `clamd` ni `clamonacc` ni activa la protección por ti.

Para configurar la protección real al acceso en Linux (fuera de esta aplicación):

- `clamonacc` suele ejecutarse con privilegios de root.
- Configura `OnAccessIncludePath` en `clamd.conf` con las rutas que quieras vigilar.
- No vigiles la raíz del sistema (`/`): es costoso y puede afectar al rendimiento.

La vigilancia de carpeta de la aplicación sigue siendo distinta: escanea después de escribir el archivo, no al abrirlo.

### Comprobaciones opcionales en Linux

En Linux, si `rkhunter` o `lynis` están instalados y en las mismas rutas de búsqueda que el resto de herramientas, en **Protección** aparecen **Buscar rootkits** y **Auditar sistema**. La aplicación no los instala ni los actualiza. **Buscar rootkits** ejecuta `rkhunter --check --sk --nocolors`. **Auditar sistema** ejecuta `lynis audit system --quick`. La salida va al registro de la ventana; no usa la tabla de amenazas ni modifica el sistema. En Windows y macOS estos botones no se muestran.

### Escaneo programado

En **Protección**, **Programar** guarda un destino y una hora diaria (`HH:mm`) en `schedule.properties`. Al guardar una programación activa, la aplicación registra una tarea del usuario en el sistema:

- Windows: Programador de tareas
- macOS: un agente `launchd` del usuario
- Linux: un temporizador de usuario

Esa tarea ejecuta el jar con `--scan` y el destino guardado, también con la ventana cerrada. El análisis en segundo plano solo informa detecciones. Al desactivar la programación, la aplicación quita esa tarea. Si ejecutas la aplicación desde las clases y no hay jar, la ventana indica que no puede registrar la tarea.

Mientras la ventana está abierta, también comprueba la hora al abrir y después una vez por minuto. El temporizador de la ventana y la tarea del sistema no analizan dos veces el mismo día: el primero que reserva el día es el que lanza el escaneo. El escaneo de la ventana usa el límite por archivo y las exclusiones actuales. Si en ese minuto la ventana está ocupada, el escaneo programado de ese día se omite.

También puedes lanzar un análisis sin ventana a mano:

```bash
java -jar target/clamav-gui.jar --scan /ruta/a/escanear
```

Ese comando escanea una sola vez, imprime la salida en la consola y termina con el mismo código de salida que `clamscan` (o con un código distinto de cero si falta ClamAV, la base de firmas o la ruta). Queda en solo informar.

## Pruebas

```bash
mvn -q test
```

## Licencia

La interfaz ClamAV GUI (este repositorio) es copyright de David Carreres Gómez y se distribuye bajo [GNU GPL versión 3](https://www.gnu.org/licenses/gpl-3.0.html). El texto completo está en el archivo `LICENSE`.

Los motores y servicios externos que la suite puede usar conservan sus propias licencias y condiciones:

- **ClamAV**: motor de antivirus y actualización de firmas (`clamscan`, `freshclam`, y en Linux también `clamd` / `clamonacc` para protección al acceso).
- **Fangfrisch**: herramienta opcional para descargar firmas no oficiales a la carpeta `unofficial` cuando tú la tienes instalada.
- **YARA**: formato de reglas que añades en la carpeta `rules`; ClamAV las carga durante el escaneo.
- **CIRCL hashlookup**: servicio en línea para contextualizar hashes de archivos ya detectados.
- **MalwareBazaar** y **URLhaus**: consultas opcionales del hash de un archivo ya detectado, si hay clave de abuse.ch. El archivo no se envía.
- **rkhunter** y **Lynis**: comprobaciones opcionales del sistema en Linux cuando están instalados.

La aplicación no redistribuye esos componentes.