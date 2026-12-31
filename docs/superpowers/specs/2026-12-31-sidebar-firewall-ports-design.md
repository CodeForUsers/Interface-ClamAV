# Barra lateral, puertos de entrada e idiomas

Fecha: 2026-12-31

## Objetivo

Reorganizar ClamAV GUI en secciones claras, añadir el control de las reglas de entrada del cortafuegos de este equipo y dejar toda la aplicación en español, inglés, alemán y serbio en latino.

## Decisiones ya aprobadas

- El control de puertos usa el cortafuegos del sistema. No se limita a listar servicios que escuchan.
- Debe funcionar en Windows, macOS y Linux.
- Solo se gestionan reglas de entrada.
- La lista muestra las reglas: nombre, puerto o rango, protocolo, y si permiten o bloquean.
- La ventana usa una barra lateral con secciones.
- Leer reglas no pide administrador si el sistema lo permite. Añadir o quitar una regla pide confirmación y permiso de administrador.
- Las pruebas unitarias no modifican el cortafuegos real. En este Mac solo se comprobará la lectura.
- La aplicación tiene cuatro idiomas: español, inglés, alemán y serbio en escritura latina.
- Al abrir, usa el idioma del sistema si es uno de esos cuatro. Si no, empieza en español.
- En Ajustes se puede cambiar el idioma. El cambio se aplica a la ventana y se guarda.
- El README y el instalador siguen en español.

## Ventana

La identidad visual actual se mantiene: colores y tipografía. Cambia el orden. Los textos visibles salen en el idioma activo.

La ventana tiene:

- Una cabecera siempre visible, con el nombre de la aplicación y el estado del motor.
- Una barra lateral fija con cinco secciones: Escaneo, Cuarentena, Puertos, Protección y Ajustes.
- Un área de trabajo que muestra solo la sección elegida.

Reparto:

- Escaneo: destino, límite por archivo, exclusiones, acción, Escanear, Detener, tabla de amenazas y registro.
- Cuarentena: lista de archivos aislados, con Restaurar y Eliminar.
- Puertos: lista de reglas de entrada y las acciones Añadir regla y Quitar regla.
- Protección: vigilar carpeta, dejar de vigilar, escaneo programado, estado de `clamonacc` en Linux, y Buscar rootkits y Auditar sistema cuando esas herramientas existan.
- Ajustes: idioma, actualizar firmas, firmas extra, reglas YARA, abrir datos, historial y Acerca de.

El pie deja de acumular esas acciones. Cada acción conserva su nombre actual y su comportamiento actual, salvo el cambio de sitio.

La sección activa se marca en la barra. Al abrir la ventana, la sección inicial es Escaneo.

## Sección Puertos

La lista muestra solo reglas de entrada del cortafuegos de este equipo.

Columnas:

- Nombre
- Puerto o rango
- Protocolo: TCP o UDP
- Acción: Permitir o Bloquear

Si el sistema no ofrece un cortafuegos que la aplicación sepa leer, la sección lo dice y no muestra una lista inventada.

Añadir regla pide:

- Nombre, obligatorio
- Puerto inicial y puerto final. Si el usuario indica un solo puerto, el rango es ese puerto.
- Protocolo: TCP, UDP o ambos
- Acción: Permitir o Bloquear

Si el protocolo es ambos, la aplicación crea una regla TCP y otra UDP con el mismo nombre, puertos y acción. La lista las muestra como dos filas, porque el cortafuegos las trata por separado.

Antes de crear o borrar una regla, la ventana pide confirmación. El texto de confirmación dice qué puerto y qué acción se van a aplicar. Si el protocolo es ambos, la confirmación nombra las dos reglas.

La aplicación no abre ni cierra puertos por su cuenta, no cambia reglas de salida y no apaga el cortafuegos.

## Cortafuegos por sistema

Windows: Firewall de Windows, mediante `netsh advfirewall`.

macOS: filtro de paquetes `pf`. El cortafuegos de aplicaciones de macOS no gestiona números de puerto, así que no se usa para esta sección. La lista muestra las reglas de entrada que `pf` permita leer. Las reglas nuevas se escriben en un ancla propia de la aplicación, para no reescribir el resto de la configuración de `pf`. Quitar una regla solo está disponible para las reglas de esa ancla. Una regla del sistema que la aplicación no creó se muestra, y el botón Quitar permanece desactivado para esa fila.

Linux: `ufw` si está instalado y activo. Si no, `firewalld` si está instalado y en ejecución. Si no hay ninguno de los dos, la sección dice que no hay un cortafuegos compatible. No se usa `nftables` ni `iptables` directamente en esta versión.

La lectura y la escritura lanzan el ejecutable del sistema con argumentos separados. No se usa `cmd.exe`, `bash` ni una cadena de shell. El nombre que escribe el usuario se valida y se pasa como argumento; no se interpola en un comando.

## Permisos

Leer la lista no pide administrador cuando el sistema entrega esa lectura sin privilegios. Si la lectura exige privilegios, la sección lo dice y ofrece reintentar con permiso de administrador.

Añadir o quitar una regla pide permiso de administrador después de la confirmación.

- Windows: el proceso de escritura se eleva. Si la elevación se cancela, no se cambia nada.
- macOS y Linux: la escritura se lanza con el mecanismo de autorización del sistema. Si el usuario cancela, no se cambia nada.

Si el permiso se concede y el comando termina bien, la lista se vuelve a leer. Si el comando falla, la lista se queda como estaba y la ventana muestra el error.

## Validación y errores

No se ejecuta ningún cambio si:

- El nombre está vacío
- El puerto no es un entero entre 1 y 65535
- El puerto final es menor que el inicial
- El protocolo o la acción no son uno de los valores de la lista

Mensajes en el idioma activo, en la propia sección:

- Cortafuegos apagado
- Herramienta ausente
- Lectura sin permiso
- Permiso de administrador cancelado
- El comando falló, con el texto que devolvió el sistema

## Idiomas

Los idiomas disponibles son español (`es`), inglés (`en`), alemán (`de`) y serbio en latino (`sr-Latn`).

Al arrancar, la aplicación lee el idioma guardado. Si no hay uno guardado, usa el idioma del sistema cuando sea español, inglés, alemán o serbio. Un sistema en serbio abre en serbio latino, que es la única escritura de serbio de esta aplicación. Cualquier otro idioma del sistema empieza en español.

El selector de Ajustes muestra los cuatro idiomas con su nombre en ese idioma: Español, English, Deutsch, Srpski. Al elegir uno, la ventana se actualiza sin reiniciar y la elección se guarda en el directorio de datos de la aplicación.

Se traducen todos los textos visibles que genera la aplicación:

- Barra lateral, cabecera y secciones
- Botones, etiquetas, casillas y tablas
- Diálogos, confirmaciones y avisos de la bandeja
- Estados y mensajes de error propios
- Los mensajes propios del modo `--scan`

No se traducen los nombres de archivo, las rutas, la salida de ClamAV ni la salida del cortafuegos. Esos textos se muestran como llegan.

Las claves de traducción viven en archivos de recursos, uno por idioma. Ningún texto visible de la interfaz queda escrito solo dentro del código Java.

## Componentes

- `FirewallBackend`: interfaz para leer reglas de entrada, añadir una regla y quitar una regla.
- `WindowsFirewall`, `MacPacketFilter`, `LinuxFirewall`: una implementación por sistema.
- `FirewallRule`: nombre, puerto inicial, puerto final, protocolo y acción.
- `PortRuleForm`: valida el formulario antes de pedir confirmación.
- `MainFrame`: solo cambia de sección y muestra el resultado. La lectura y la escritura no viven dentro del código de la ventana.
- `Messages`: carga el idioma activo y devuelve cada texto por su clave.
- `LanguageStore`: guarda y lee el idioma elegido.

La detección del sistema elige la implementación. Las pruebas pueden inyectar un backend falso.

## Pruebas

Pruebas unitarias, sin tocar el cortafuegos real:

- Validación del formulario: nombre vacío, puerto 0, puerto 65536, rango invertido y un rango válido.
- Análisis de una salida de ejemplo de cada backend, con al menos una regla que permite y otra que bloquea.
- Protocolo ambos: el formulario válido produce una regla TCP y una regla UDP.
- Un backend falso: añadir y quitar actualizan la lista; un fallo deja la lista anterior.
- En el backend de macOS, una regla ajena al ancla de la aplicación no se puede quitar.
- Los cuatro idiomas tienen exactamente las mismas claves, y ninguna traducción está vacía.
- Sin idioma guardado, un sistema en alemán abre en alemán, un sistema en serbio abre en serbio latino y un sistema en francés abre en español.
- Un idioma guardado prevalece sobre el idioma del sistema.

Comprobación manual en este Mac, solo lectura: abrir la sección Puertos y confirmar que el mensaje o la lista coinciden con lo que el sistema permite leer sin modificar reglas.

No se añade ni se borra una regla real durante el desarrollo, salvo petición expresa.

Comando de prueba: `mvn -q test`.

## Fuera de alcance

- Reglas de salida
- Apagar o encender el cortafuegos
- Abrir puertos en otro equipo
- Listar los 65535 puertos
- Controlar procesos que escuchan
- Cambiar la identidad visual
- Traducir el README o el instalador
- Reconstruir el instalador
- Hacer commit, salvo que se pida

## Restricciones que siguen vigentes

- Java 21
- Sin shell
- Textos visibles en el idioma activo: español, inglés, alemán o serbio latino
- La aplicación no incluye ni descarga ClamAV ni el cortafuegos
- El repositorio sigue privado
