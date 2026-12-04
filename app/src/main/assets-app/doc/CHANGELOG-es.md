******

### Historial de Versiones

******

# v6.8.1

###### 2026/12/23 - Versión final; el proyecto ya no se mantiene

* `Sugerencia` AutoJs6 anunció el fin definitivo de su mantenimiento el 2/12/2026, y 6.8.1 es la última versión; el código fuente, la documentación y las discusiones anteriores siguen en GitHub, y los repositorios se archivarán como de solo lectura en 12/2026
* `Sugerencia` El dominio autojs6.com dejará de pertenecer al proyecto cuando caduque el 23/3/2027, y la documentación en línea y los enlaces cortos de las versiones anteriores dejarán de funcionar entonces; usa las direcciones de GitHub, la nueva dirección de la documentación es https://supermonster003.github.io/AutoJs6-Documentation/
* `Sugerencia` Los plugins Pinyin4j 1.4.0 y Java Libraries 1.0.0 requieren AutoJs6 6.8.1; tras actualizar, los scripts pueden volver a usar directamente sus clases Java (como net.sourceforge.pinyin4j.PinyinHelper, org.apache.commons.lang3.StringUtils) con la misma escritura que antes de 6.8.0, y las aplicaciones empaquetadas también pueden incluir estas clases
* `Sugerencia` Las aplicaciones empaquetadas ya no incluyen las funciones que solo usa AutoJs6; los módulos que requieren plugins, como camera, gallery y terminal, no están disponibles en las aplicaciones empaquetadas, y al llamarlos se produce el error PACKAGED_APP_UNAVAILABLE
* `Nuevo` Diálogo "Se necesita un plugin", para enumerar los plugins que faltan cuando un script falla por falta de plugins; al tocar "Instalar" se abre el asistente de instalación de plugins con esos plugins seleccionados (cuando el script se ejecuta en segundo plano, se envía una notificación en su lugar y el registro muestra un enlace de instalación)
* `Nuevo` Las listas de plugins del centro de plugins y de la pestaña Plugins de la página principal permiten filtrar por categoría, con una fila de etiquetas sobre la lista que muestra cada categoría con su número de plugins, y que se puede combinar con la búsqueda, el filtro y la ordenación (AutoJs4 Runtime pasa a "Entornos de ejecución de scripts", y Bundled Libraries y Java Libraries a la nueva categoría "Bibliotecas de scripts")
* `Nuevo` Las listas de plugins del centro de plugins, de la pestaña Plugins de la página principal y del asistente de instalación de plugins se muestran en varias columnas, y las del centro de plugins y la pestaña Plugins también pueden dividirse en paneles, cada uno con su propia categoría, filtro, orden y búsqueda (de forma predeterminada las columnas se ajustan automáticamente al ancho de la lista, y también se pueden ajustar por separado en vertical y en horizontal; en columnas estrechas los botones pasan al menú "Más" y el estado se indica con el color del nombre y un icono) (acceso: menú del centro de plugins > Vista multicolumna)
* `Nuevo` El centro de plugins puede actualizar de una vez todos los plugins que tienen actualización: encima de la lista se muestran cuántos plugins se pueden actualizar y su tamaño total, al tocar "Actualizar todo" se abre una lista de verificación, y tras confirmar, los plugins marcados se descargan e instalan uno tras otro (la actualización se puede detener a mitad y los paquetes ya descargados se conservan; los plugins desactivados siguen desactivados tras la actualización)
* `Nuevo` La lista de plugins del centro de plugins y de la pestaña Plugins de la página principal admite selección múltiple con pulsación larga, para activar, desactivar, actualizar, instalar, desinstalar y ocultar en lote los plugins seleccionados, así como mostrar u ocultar su icono en el lanzador (cada acción solo se aplica a los plugins a los que corresponde, y al terminar un mensaje indica cuántos se procesaron y cuántos se omitieron)
* `Nuevo` Interruptor "Descargar de antemano los paquetes de actualización" y opción "Caché de paquetes" en la página de ajustes globales del centro de plugins: el primero descarga de antemano las nuevas versiones de los plugins con la comprobación diaria de actualizaciones en una red sin límite de datos, y la segunda permite ver y liberar los paquetes de instalación descargados (la descarga anticipada requiere que "Comprobar actualizaciones de plugins automáticamente" esté activado) (acceso: menú del centro de plugins > Ajustes globales)
* `Nuevo` La página de configuración de un plugin en el centro de plugins añade "Abrir la configuración del plugin", "Historial de lanzamientos" y "Sobre el plugin y el desarrollador", que sirven, respectivamente, para abrir la página de configuración propia del plugin (como el puerto y el token de MCP Server), ver los cambios de cada versión, y ver la información del desarrollador y abrir la página del proyecto; los plugins de terceros pueden declarar su página de configuración en el manifiesto (consulta Documentación del proyecto > [Entrada de la página de configuración del plugin](https://supermonster003.github.io/AutoJs6-Documentation/#/plugins?id=%e6%8f%92%e4%bb%b6%e8%ae%be%e7%bd%ae%e9%a1%b5%e5%85%a5%e5%8f%a3))
* `Nuevo` Opción "Elegir la ABI para descargar e instalar" en el menú del diálogo de detalles de un plugin, para elegir a mano la versión ABI del plugin que se descarga (los elementos que no corresponden aparecen en gris con el motivo); la ABI elegida se recuerda para cada plugin y la usan las actualizaciones posteriores, y se puede volver a "Automático" (acceso: centro de plugins > detalles del plugin > menú > Elegir la ABI para descargar e instalar)
* `Nuevo` Los scripts pueden volver a usar directamente las clases Java exportadas por los plugins oficiales, con la misma escritura que antes de 6.8.0 (por ahora Pinyin4j del plugin Pinyin4j 1.4.0 o posterior, y Apache Commons Lang3, Commons IO y Jackson del plugin Java Libraries 1.0.0 o posterior); cuando el plugin no está instalado o activado, o cuando se usa una biblioteca Java que AutoJs6 ya no incluye desde 6.8.0, el mensaje de error va seguido de las instrucciones de instalación o del módulo que la reemplaza
* `Nuevo` Las aplicaciones empaquetadas pueden incluir los paquetes Java de los plugins oficiales que usan los scripts (por ahora los de los plugins Pinyin4j y Java Libraries), por lo que el dispositivo que ejecuta la aplicación empaquetada ya no necesita instalar esos plugins (el dispositivo que empaqueta debe tener instalados y activados los plugins correspondientes; si no se pueden incluir, el diálogo "Compilación realizada correctamente" indica el motivo)
* `Nuevo` Módulo alarms para crear, modificar, eliminar y consultar alarmas, controlar las alarmas que están sonando, usar temporizadores y un cronómetro, y vincular scripts a las alarmas o escuchar eventos de alarmas en los scripts (requiere 3-Chime Alarm; los temporizadores y el cronómetro requieren 1.1.0 o posterior)
* `Nuevo` El módulo alarms admite días festivos y desafíos para descartar: alarms.holidays consulta los días festivos y los días laborables de recuperación, y las alarmas pueden saltarse los festivos o sonar solo en días laborables; al crear una alarma se puede exigir resolver cálculos, agitar el teléfono o escribir un texto antes de poder descartarla (los festivos requieren 3-Chime Alarm 1.2.0, y los desafíos para descartar, 1.3.0 o posterior)
* `Nuevo` alarms.system, para configurar alarmas y temporizadores mediante la aplicación de reloj del sistema, abrir la lista de alarmas o temporizadores, descartar o posponer una alarma que está sonando y consultar la próxima alarma del sistema (no requiere plugin; el resultado real depende de la aplicación de reloj del sistema)
* `Nuevo` Módulo camera para listar las cámaras, mostrar la vista previa en la interfaz o en ventanas flotantes, analizar fotograma a fotograma (los fotogramas se pueden pasar directamente a módulos como ocr y barcode para su reconocimiento), tomar fotos y controlar el flash, el zoom, la exposición y el enfoque (requiere 3-Prism Camera) (consulta: Ejemplos > 3-Prism Camera)
* `Nuevo` Módulos video y audio (también disponibles como $video / $audio) para procesar vídeo y audio: recortar, concatenar, cambiar la velocidad, transcodificar, capturar fotogramas, crear GIF, subtítulos, mezclar, etc., también disponibles en los scripts de Node.js y Bun (requiere 3-Slate Studio; en los scripts de Bun hay que activar "Vídeo y audio de Bun" en los ajustes del plugin Bun Runtime) (consulta: Ejemplos > 3-Slate Studio)
* `Nuevo` video.record y audio.record para grabar la pantalla (con el micrófono o el sonido que reproduce el dispositivo, si se desea) y grabar audio; el archivo se guarda en la ruta de destino solo al detener la grabación y no queda ningún archivo si se cancela o falla, igual que con el módulo recorder de los scripts de Node.js y Bun (no requiere plugin; antes de grabar la pantalla hay que llamar a images.requestScreenCapture)
* `Nuevo` Módulo xlsx (también disponible como $xlsx) para leer, escribir, convertir, combinar, dividir y cifrar archivos de hoja de cálculo xlsx/xlsm/xls/csv/tsv/ods, editar hojas de cálculo celda a celda, generar informes rellenando una plantilla con datos, añadir gráficos, representar hojas de cálculo como imágenes y mostrar hojas de cálculo en un visor (requiere 3-Tally Sheet; las plantillas, los gráficos, las imágenes y ods requieren 1.1.0 o posterior) (consulta: Ejemplos > 3-Tally Sheet)
* `Nuevo` Módulo pdf (también disponible como $pdf) para leer la información, el texto y el índice de archivos PDF, renderizar páginas como imágenes, combinar, dividir y reordenar páginas, crear PDF a partir de imágenes, texto o HTML, cifrar, rellenar formularios, añadir marcas de agua y números de página, comprimir, cambiar las propiedades del documento y convertir documentos escaneados en PDF con búsqueda de texto (requiere 3-Paper PDF; los formularios, las marcas de agua, la compresión y los PDF con búsqueda de texto requieren 1.1.0 o posterior, y los PDF con búsqueda de texto también requieren un plugin de OCR) (consulta: Ejemplos > 3-Paper PDF)
* `Nuevo` Las aplicaciones empaquetadas admiten los módulos xlsx y pdf, que requieren el plugin 3-Tally Sheet o 3-Paper PDF en tiempo de ejecución (el permiso necesario se añade automáticamente al empaquetar; los proyectos de Node.js deben declarar la capacidad files y los proyectos de Bun deben declarar xlsx.control o pdf.control en hostCapabilities)
* `Nuevo` La página "Construir APK" añade las opciones "Idiomas que se conservan" y "Servicios del sistema", para conservar solo algunos idiomas de la interfaz y reducir el tamaño, o para no declarar el servicio de accesibilidad o el servicio de escucha de notificaciones, de modo que la aplicación empaquetada no aparezca en las listas correspondientes del sistema (requiere el plugin APK Builder Template 1.3.0 o posterior)
* `Nuevo` El menú de la página de configuración del proyecto añade "Usar claves canónicas", que cambia de una vez las claves de alias de project.json (por ejemplo package, version_code, splashText) por sus claves canónicas, sin cambiar ningún ajuste (consulta Documentación del proyecto > [Usar claves canónicas](https://supermonster003.github.io/AutoJs6-Documentation/#/projectConfig?id=%e6%94%b9%e7%94%a8%e8%a7%84%e8%8c%83%e9%94%ae%e5%90%8d)) _[`issue #598`](https://github.com/SuperMonster003/AutoJs6/issues/598)_
* `Nuevo` Los plugins oficiales pueden abrir el código que generan en el editor de AutoJs6 como un script nuevo sin guardar, que se guarda cuando el usuario lo confirma
* `Nuevo` La exportación, la importación y las copias periódicas de la página "Administrar la configuración de AutoJs6" admiten la configuración de los plugins oficiales; los plugins que contienen claves o tokens están desmarcados por defecto y se guardan cifrados, y settings.categories y settings.export también pueden listar y exportar la configuración de los plugins (requiere compatibilidad del plugin, empezando por 3-Macaw Speech 1.5.0, MCP Server 1.3.0 y 3-Stove Agent 1.4.0 o posterior) (consulta Documentación del proyecto > [Ajustes](https://supermonster003.github.io/AutoJs6-Documentation/#/settings))
* `Nuevo` Paquetes complementarios (archivos .aj6pack), que reúnen en un solo archivo plugins oficiales, la configuración, el perfil de permisos y los scripts del directorio de trabajo, para que en un dispositivo con AutoJs6 recién instalado se instalen los plugins, se importe la configuración, se soliciten los permisos y se escriban los archivos de una sola vez (las credenciales se guardan cifradas, y el paquete se comprueba y se confirma antes de aplicarlo) (acceso: Ajustes > Administrar la configuración de AutoJs6 > Exportar un paquete complementario / Aplicar un paquete complementario) (consulta Documentación del proyecto > [Companion Pack](https://supermonster003.github.io/AutoJs6-Documentation/#/companionPack))
* `Nuevo` Los paquetes complementarios se pueden desplegar desde un ordenador mediante adb en uno o varios dispositivos: con la línea de comandos autojs6-companion para ordenador (paquete npm), un solo comando instala AutoJs6 y los plugins, concede los permisos, importa la configuración y escribe los archivos, normalmente sin tocar el dispositivo (requiere la depuración USB activada) (consulta Documentación del proyecto > [Companion Pack](https://supermonster003.github.io/AutoJs6-Documentation/#/companionPack?id=从电脑部署))
* `Nuevo` Opción "Borrar la caché del centro de plugins" en la página "Opciones del desarrollador", para borrar el índice en línea, la información de los plugins instalados, los paquetes de instalación descargados y la caché de iconos (acceso: Ajustes > Desarrollador > Opciones del desarrollador > Caché y restablecimiento)
* `Nuevo` Opción "Área de captura de pantalla" en la página de ajustes, para elegir una sola aplicación o toda la pantalla en el diálogo de permiso de captura de pantalla en Android 14 o posterior (toda la pantalla por defecto; al capturar una sola aplicación, las coordenadas de la captura pueden diferir de las de la pantalla) (acceso: Ajustes > Script en ejecución) _[`issue #591`](https://github.com/SuperMonster003/AutoJs6/issues/591)_
* `Nuevo` La notificación del "Servicio de captura de pantalla en primer plano" indica quién está capturando (nombre del archivo del script, título de la página web, nombre del cliente MCP o del plugin) y añade un botón "Detener" para terminar todas las sesiones de captura de pantalla (útil en sistemas como HyperOS que no ofrecen forma de detener la captura de pantalla) _[`issue #601`](https://github.com/SuperMonster003/AutoJs6/issues/601)_
* `Nuevo` Opción "Reiniciar si deja de responder" en la página de ajustes, para reiniciar AutoJs6 automáticamente cuando su hilo principal deja de responder durante el tiempo elegido (por ejemplo, por un script en un bucle infinito en el hilo de la interfaz), y opción "Informes de bloqueo" en las opciones del desarrollador para ver los informes escritos (60 segundos por defecto; como máximo 2 reinicios automáticos en 10 minutos) (acceso: Ajustes > Script en ejecución)
* `Nuevo` Depuración de scripts de AutoJs6 (incluido TypeScript) y de Node.js con VS Code y otros depuradores compatibles con el protocolo Debug Adapter Protocol (DAP) mediante el plugin 3-Probe Debugger, con puntos de interrupción, puntos de registro, puntos de interrupción de datos, ejecución paso a paso, pila de llamadas y vista de variables; los scripts pueden saber con el módulo debugging si están siendo depurados (los puntos de interrupción de datos requieren el plugin 1.1.0 o posterior; depurar en VS Code requiere el plugin de VSCode 1.3.0 o posterior; depurar scripts de Node.js también requiere el plugin Node.js Runtime 2.2.0 o posterior) (consulta: Ejemplos > 3-Probe Debugger) _[`issue #62`](https://github.com/SuperMonster003/AutoJs6/issues/62)_
* `Nuevo` Interruptor "Servicio de depuración" en el panel lateral, para iniciar el servicio de depuración del plugin 3-Probe Debugger al que se conectan los depuradores, y "Ejecutar con depuración" en el gestor de archivos y el editor, para que un script espere a que se conecte un depurador antes de ejecutarse (requiere el plugin 3-Probe Debugger)
* `Nuevo` Un panel de depuración en la parte inferior del editor de código durante la depuración, con cuatro páginas, "Variables", "Observación", "Pila de llamadas" y "Puntos de interrupción", que admite puntos de interrupción condicionales, puntos de registro y puntos de interrupción de datos (pausa cuando cambia el valor); los puntos de interrupción y las expresiones de observación se guardan con el archivo, y los puntos de interrupción de los hilos secundarios y de los callbacks de temporizadores también detienen la ejecución (con el motor Ace, poner un punto de interrupción con una pulsación larga en el número de línea requiere el plugin Ace Editor 2.51.0 o posterior)
* `Nuevo` El módulo speech puede cargar de antemano y conservar los motores de voz (speech.prepare y la opción keepLoaded), ejecutar sesiones de activación en segundo plano, leer y escribir la palabra de activación permanente (speech.resident) y asignar a una palabra de activación permanente la acción de ejecutar un script, y los resultados del reconocimiento pueden incluir marcas de tiempo de cada palabra para crear subtítulos (requiere 3-Macaw Speech 1.6.0 o posterior; las marcas de tiempo requieren 1.7.0 o posterior) (consulta Documentación del proyecto > [Voz](https://supermonster003.github.io/AutoJs6-Documentation/#/speech))
* `Nuevo` Opción autoYield del método speech.wake para ceder el micrófono mientras otra aplicación (una grabadora, la entrada de voz de un teclado, etc.) graba y reanudar cuando termina; métodos pause/resume de las sesiones de activación, y métodos pause/resume y propiedad paused del objeto speech.resident para pausar la detección de la palabra de activación y liberar el micrófono; opción autoYield del método speech.resident.set para elegir si la palabra de activación permanente cede el micrófono cuando otra aplicación graba; cuando otra aplicación está grabando y el plugin no puede abrir el micrófono o solo recibe silencio, el código de error es MICROPHONE_BUSY (requiere 3-Macaw Speech 1.7.0 o posterior) (consulta: Documentación del proyecto > [Voz](https://supermonster003.github.io/AutoJs6-Documentation/#/speech))
* `Nuevo` Favoritos y elementos recientes en el gestor de archivos, para tener a mano directorios y archivos frecuentes y mostrar los archivos y directorios abiertos recientemente; las entradas se pueden arrastrar para reordenarlas, fijar y quitar, y se puede elegir si al tocar una entrada esta se abre directamente o se va a la ubicación del archivo (los directorios recientes requieren "Registrar carpetas") (acceso: menú de ruta > Favoritos / Recientes, Ajustes > Explorador de archivos)
* `Nuevo` La lista de archivos del gestor de archivos puede mostrarse en varias columnas, y la página principal de archivos también puede dividirse en paneles, cada uno con su propio directorio e historial atrás / adelante, con copia y traslado directos de archivos entre paneles (de forma predeterminada las columnas se ajustan automáticamente al ancho de la lista, y el número de columnas y de paneles también se puede ajustar por separado en vertical y en horizontal) (acceso: menú de ruta > Vista multicolumna, Ajustes > Explorador de archivos > Vista multicolumna)
* `Nuevo` Las listas de la página principal de archivos del gestor de archivos, del centro de plugins y de la pestaña Plugins de la página principal se ajustan pellizcando: juntar los dedos añade una columna y separarlos quita una (en modo dividido, se añaden o quitan paneles), y mientras se pellizca, una barra flotante en la parte inferior permite cambiar el modo de visualización y ajustar el número
* `Nuevo` Página "Personalizar elementos del menú" del gestor de archivos, para ordenar, mostrar u ocultar y agrupar los elementos de los menús de archivos y carpetas (mantener pulsado y arrastrar para reordenar; la disposición predeterminada se restablece con un toque) (acceso: menú de archivo / carpeta > Más > Personalizar elementos del menú, Ajustes > Explorador de archivos > Personalizar elementos del menú)
* `Nuevo` Un menú de primer nivel para cada plugin en los menús de archivos y carpetas, que agrupa las acciones del plugin (como el menú "AutoJs4", que solo aparece con el plugin AutoJs4 Runtime instalado); "Historial de versiones", "Enviar" y "Abierto por otras aplicaciones" pasan a "Más", y desaparece el elemento "Instalar AutoJs4 Runtime" (el plugin se instala desde el centro de plugins)
* `Nuevo` El gestor de archivos permite abrir archivos de hoja de cálculo xlsx/xlsm/xls/csv/tsv/ods mediante el plugin 3-Tally Sheet y usar las herramientas de hoja de cálculo con los archivos ods (sin el plugin, un aviso ofrece instalarlo desde el centro de plugins; ods requiere 3-Tally Sheet 1.1.0 o posterior)
* `Nuevo` El gestor de archivos permite abrir archivos PDF mediante el plugin 3-Paper PDF, y "Crear PDF con búsqueda de texto" en el menú de un archivo PDF aplica el reconocimiento de texto a un PDF escaneado y guarda en la misma carpeta una copia con búsqueda de texto (sin el plugin, un aviso ofrece instalarlo desde el centro de plugins; "Crear PDF con búsqueda de texto" requiere 3-Paper PDF 1.1.0 o posterior y un plugin de OCR)
* `Corrección` Problema por el que, en algunos diálogos, el subrayado de un campo de entrada que mostraba un error se quedaba en el color del tema en lugar del color de error de su etiqueta
* `Corrección` Problema por el que "Copia de accesos directos" ocupaba el lugar de "Complementos" en el menú de accesos directos del icono de la aplicación; se restaura el acceso al Centro de plugins con un estilo uniforme de icono y texto
* `Corrección` Problema por el que, con el tema claro, los elementos no disponibles del menú de la barra de herramientas tenían el mismo color que los disponibles y eran difíciles de distinguir
* `Corrección` Problema por el que, con el modo nocturno en "Seguir el sistema", si el tema claro u oscuro del sistema se cambiaba mientras AutoJs6 no se estaba ejecutando, al abrirlo después algunos iconos y colores del centro de plugins y de otras pantallas mantenían el tema anterior
* `Corrección` Problema por el que, en los diseños de derecha a izquierda, los títulos de categoría de la página de configuración y de páginas similares se alineaban a la izquierda al mostrar texto escrito de izquierda a derecha, al contrario que los elementos de configuración
* `Corrección` Problema por el que iniciar un script mediante un Intent con una ruta local sin el prefijo file:// mostraba "No se puede procesar el archivo", y las opciones de app.startActivity / app.intent se ignoraban cuando eran cadenas concatenadas en tiempo de ejecución, por lo que la aplicación de destino no iba a la página indicada _[`issue #587`](https://github.com/SuperMonster003/AutoJs6/issues/587)_
* `Corrección` Problema por el que los listeners de eventos de tecla, toque, notificación, etc. del módulo events se ejecutaban en el hilo de UI, por lo que llamar a click en ellos dejaba la aplicación sin responder y llamar a métodos como findOne producía un error _[`issue #590`](https://github.com/SuperMonster003/AutoJs6/issues/590)_
* `Corrección` Problema por el que AutoJs6 fallaba, y con ello se desactivaba también el servicio de accesibilidad, cuando una función JS pasada como interfaz Java (como el listener de view.setOnClickListener) lanzaba una excepción en el hilo de UI (ahora solo termina el script que falló)
* `Corrección` Problema por el que currentPackage / currentActivity / currentComponent seguían devolviendo durante un tiempo la aplicación anterior tras volver al launcher o volver a una aplicación desde las aplicaciones recientes, y lanzaban una excepción que interrumpía el script después de que el servicio de usuario de Shizuku terminara inesperadamente (consulta Documentación del proyecto > [Aplicación en primer plano](https://supermonster003.github.io/AutoJs6-Documentation/#/automator?id=%e5%89%8d%e5%8f%b0%e5%ba%94%e7%94%a8%e7%9a%84%e5%88%a4%e5%ae%9a-foreground-app)) _[`issue #585`](https://github.com/SuperMonster003/AutoJs6/issues/585)_
* `Corrección` Problema por el que los temporizadores setTimeout / setInterval no se ejecutaban nunca cuando un listener era lento (por ejemplo, el listener del evento output de un proceso de shell.spawn que no deja de escribir)
* `Corrección` Problema por el que varios scripts o motores que capturaban la pantalla a la vez se interrumpían entre sí, por lo que las capturas fallaban y el diálogo de permiso aparecía una y otra vez; captureScreen esperaba mucho tiempo y devolvía un fotograma antiguo después de iniciarse otra duplicación o grabación de pantalla; y la captura de pantalla asíncrona provocaba ocasionalmente el cierre inesperado de AutoJs6 _[`issue #551`](https://github.com/SuperMonster003/AutoJs6/issues/551)_
* `Corrección` Problema por el que hasService de shizuku.state podía quedarse en false aunque Shizuku estuviera en ejecución y autorizado, y los comandos de shizuku ejecutados antes de que Shizuku se conectara indicaban por error "No hay permiso para acceder a Shizuku" (ahora esperan la conexión y, si sigue sin conectarse, indican "Shizuku no se está ejecutando o aún no está conectado")
* `Corrección` Problema por el que, tras conceder "Acceso a las estadísticas de uso" con un comando de adb, el panel lateral y el Asistente de permisos seguían mostrándolo como no concedido, y auto.setFlags con useUsageStats seguía indicando que faltaba el permiso
* `Corrección` Problema por el que el módulo http seguía conectándose como antes tras activar, desactivar o cambiar el proxy del sistema, y client.proxy establecido en null no seguía el proxy del sistema
* `Corrección` Problema por el que el motor Rhino podía lanzar una excepción al leer la pila de llamadas de un objeto Error (como new Error().stack) en una función async
* `Corrección` Problema por el que los archivos de código fuente guardados en el editor mientras se ejecutaba un proyecto Node.js se restauraban, al terminar la ejecución, al contenido que tenían al inicio de esta
* `Corrección` Problema por el que, en el centro de plugins, desplazar la lista o cambiar de pestaña de la página principal empezando sobre un icono de plugin activaba por error una pulsación larga; las opciones del menú del botón flotante de la página principal no se podían tocar si se volvía a abrir mientras se cerraba; cambiar a la pestaña Plugins justo al abrir la página principal podía cerrar AutoJs6 inesperadamente; el icono de "Centro de plugins" del menú del botón flotante era demasiado pequeño; y tras recrearse la página, mantener pulsado el botón flotante en otras pestañas seguía abriendo el centro de plugins
* `Corrección` Problema por el que, una vez cargada la lista de plugins, el aviso de lista vacía del centro de plugins y de la pestaña Plugins de la página principal a veces seguía superpuesto a la lista de plugins ya mostrada
* `Corrección` Problema por el que la página principal se redibujaba continuamente mientras se mostraba el mensaje de bienvenida, lo que aumentaba el consumo de batería
* `Corrección` Problema por el que no se guardaba el estado de activación de un plugin recién instalado o recién activado con su interruptor en el centro de plugins si AutoJs6 se cerraba justo después, y un plugin activado se desactivaba de forma permanente cuando su firma no se podía leer momentáneamente (por ejemplo, durante una reinstalación)
* `Corrección` Problema por el que, tras un fallo momentáneo del centro de plugins al conectar con un plugin, las llamadas de scripts a ese plugin seguían indicando que no estaba habilitado en el centro de plugins o indicaban por error que faltaba el plugin (ahora primero se vuelve a conectar con el plugin y, si sigue sin poder conectarse, el plugin aparece en la lista como "Desactivado temporalmente" con el motivo, para distinguirlo de una desactivación manual)
* `Corrección` Problema por el que el centro de plugins ofrecía actualizaciones de plugins que requieren una versión más reciente de AutoJs6, tras las cuales el plugin no se podía activar (ahora estas actualizaciones no se ofrecen hasta que la versión de AutoJs6 cumpla el requisito, y antes de instalar se indica la versión requerida)
* `Corrección` Problema por el que, en emuladores x86_64 con traducción ARM (como MuMu Player), plugins como OpenCV, ImageQuant y 3-Block Compose elegían las bibliotecas nativas según la ABI del dispositivo en lugar de la del proceso de AutoJs6 y no se podían cargar (los teléfonos normales no se ven afectados)
* `Corrección` El asistente de instalación de plugins marcaba como cancelado un plugin que sí se había instalado cuando se tocaba "Detener la instalación" justo al terminar su instalación
* `Corrección` Problema por el que, cuando otra aplicación del dispositivo estaba registrada como instalador de APK (como MT Manager), se mostraba un selector de aplicaciones antes de instalar un plugin o un APK (ahora la instalación pasa directamente al instalador del sistema)
* `Corrección` Problema por el que los detalles de actualización de plugins no se mostraban en el idioma de la aplicación, y el historial de lanzamientos aparecía vacío u omitía versiones
* `Corrección` Problema por el que, si se desactivaba el interruptor de Servidor MCP antes de que el servicio terminara de iniciarse, todos los intentos posteriores de activarlo fallaban, y el interruptor se desactivaba después de que el sistema detuviera a la fuerza el plugin MCP Server (ahora el plugin se despierta y se vuelve a conectar automáticamente, y si por el momento no se puede recuperar se muestran el motivo y los ajustes recomendados)
* `Corrección` Problema por el que, si nunca se había cambiado el interruptor de MCP Server en el centro de plugins, al abrir la configuración de MCP Server desde el panel lateral se abría la página de configuración del plugin del centro de plugins en lugar de la página de configuración propia del plugin _[`MCP Server #3`](https://github.com/SuperMonster003/AutoJs6-Plugin-MCP-Server/issues/3)_
* `Corrección` Problema por el que, cuando el sistema bloqueaba la conexión entre AutoJs6 y los plugins oficiales (como las restricciones de inicio asociado y de segundo plano de vivo / ColorOS / Flyme y sistemas similares), el interruptor de Servidor MCP y el centro de plugins solo mostraban avisos genéricos o en inglés, y había que tocar "Activar" dos veces (ahora se muestra "Conexión bloqueada por el sistema" con los elementos que hay que permitir en los ajustes del sistema, y se puede abrir directamente la página de ajustes correspondiente) _[`MCP Server #3`](https://github.com/SuperMonster003/AutoJs6-Plugin-MCP-Server/issues/3)_
* `Corrección` Problema por el que, cuando un plugin de accesibilidad complementario (como 3-Adapt A11y) estaba configurado para seguir a AutoJs6, su servicio de accesibilidad se desactivaba después de que el sistema detuviera a la fuerza el plugin y había que volver a activarlo manualmente (ahora AutoJs6 lo vuelve a activar con su propio permiso de Root, "Escribir la configuración de seguridad" o Shizuku)
* `Corrección` Problema por el que la conexión entre AutoJs6 y un plugin nunca se liberaba después de que 3-Stove Agent se desconectara antes de completar la conexión, de salir antes de tiempo al examinar un archivo comprimido, de cancelar un empaquetado o de que una operación que llamaba al plugin se cancelara justo durante la conexión
* `Corrección` Problema por el que, cuando el directorio de scripts configurado en el plugin 3-Stove Agent no cumplía los requisitos, la primera conexión solo informaba de un tiempo de espera agotado sin indicar el motivo, y los scripts que llaman a plugins de IA y las tareas de 3-Stove Agent esperaban a que se agotara todo el tiempo de espera de la solicitud antes de fallar cuando no se podía conectar con el plugin (ahora el motivo se indica de inmediato, y ai.agent.status también indica por qué no se pudo conectar) _[`issue #589`](https://github.com/SuperMonster003/AutoJs6/issues/589)_
* `Corrección` Problema por el que, si el sistema pausaba el proceso del plugin APK Builder durante el empaquetado de una aplicación, el diálogo de empaquetado se quedaba detenido sin ningún aviso, y cancelar durante el paso de firma se trataba como un empaquetado fallido (requiere el plugin APK Builder Template 1.3.0 o posterior)
* `Corrección` Problema por el que, cuando el editor de código usaba el motor Ace, una respuesta lenta del motor hacía que se guardara o ejecutara el texto anterior a los cambios, y tras actualizar el plugin Ace Editor con AutoJs6 en ejecución, cada vez que se abría un archivo el motor se cargaba dos veces y la pantalla parpadeaba en blanco
* `Corrección` Problema por el que, en Android 7.x, tocar el área de texto no mostraba el teclado en pantalla cuando el editor de código usaba el motor JsDroidEditor, y guardar un script fallaba con fchmod EPERM y no se podía usar "Guardar como" en el almacenamiento externo
* `Corrección` La aplicación se cerraba inesperadamente al pasar a segundo plano o abrir otra página, como la página de registros, cuando el editor de código tenía muchos cambios sin guardar
* `Corrección` Problema por el que, cuando el editor de código usaba el motor JsDroidEditor, "Embellecer el código" siempre indicaba que el formateo había fallado, y el formateo partía los separadores numéricos, los literales BigInt y los miembros privados de clase, lo que provocaba errores de sintaxis (ahora, si el formateo falla, se indica el motivo y el código se mantiene sin cambios)
* `Corrección` Problema por el que "Copiar" en la página de registros bloqueaba la interfaz cuando había muchos registros y en algunos dispositivos no copiaba nada (ahora copia la parte más reciente que cabe en el portapapeles e indica cuántas entradas se copiaron, y también se puede optar por "Compartir" o "Exportar como archivo")
* `Corrección` Problema por el que, en Android 17 y posteriores, el interruptor del modo servidor se desactivaba por sí solo nada más activarlo, el modo servidor no se podía activar cuando fallaba el inicio de la detección en la red local, y la dirección mostrada no se actualizaba tras cambiar de red (ahora, si falta el permiso "Red local", se muestra una explicación, y cuando no se puede activar se indica el motivo) _[`issue #600`](https://github.com/SuperMonster003/AutoJs6/issues/600)_
* `Corrección` Problema por el que AutoJs6 daba por inactivo el plugin de VSCode o de JetBrains y cortaba la conexión al transferir muchos datos con él, los proyectos sin packageName u otros campos no se podían ejecutar desde el plugin de VSCode, y el entorno de ejecución (runtime) no se podía liberar al terminar la ejecución (ahora el motivo por el que falla la extracción de un proyecto se muestra en la salida de VSCode) _[`issue #597`](https://github.com/SuperMonster003/AutoJs6/issues/597)_
* `Corrección` Problema por el que algunos textos de la interfaz en varios idiomas estaban mal traducidos o sin traducir
* `Corrección` Problema por el que, con "Fuente de la documentación" establecida en "Documentos en línea", las páginas de documentación distintas de la portada mostraban un error 404
* `Corrección` Problema por el que, en Android 7.0, la documentación en línea no se cargaba, y los scripts fallaban en la validación del certificado al acceder a direcciones HTTPS de github.io y autojs6.com
* `Corrección` Problema por el que las opciones de inicio de project.json escritas como hideLogs, hideSplash, etc. tenían el efecto contrario en las aplicaciones empaquetadas, y su valor se invertía cada vez que se guardaba la configuración del proyecto; los valores ya invertidos no se restauran automáticamente, así que revísalos una vez o usa en su lugar logsVisible y claves similares _[`issue #596`](https://github.com/SuperMonster003/AutoJs6/issues/596)_
* `Corrección` Problema por el que, cuando project.json tenía errores de formato que no se podían reparar automáticamente, las opciones escritas con algunos nombres de clave, comillas simples, escapes, valores sin comillas, comentarios o comas sobrantes se ignoraban y tomaban su valor predeterminado, y las claves del mismo nombre en node, bun o agent se leían por error como configuración del proyecto (consulta Documentación del proyecto > [Nombres de claves y reglas de lectura](https://supermonster003.github.io/AutoJs6-Documentation/#/projectConfig?id=%e9%94%ae%e5%90%8d%e4%b8%8e%e8%af%bb%e5%8f%96%e8%a7%84%e5%88%99))
* `Corrección` Tras guardar en la página de configuración del proyecto, la carpeta del proyecto se mostraba como un archivo de tipo desconocido (icono de interrogación con tamaño y sin los botones "Ejecutar" y "Editar") al volver el gestor de archivos a la carpeta superior del proyecto
* `Corrección` Problema por el que, tras cambiar el idioma de la interfaz, las acciones de plugins de los menús del gestor de archivos seguían mostrando su nombre en el idioma anterior, y estas acciones no se ejecutaban al tocarlas mientras se actualizaba la lista de plugins
* `Corrección` "Copiar a" del gestor de archivos copiaba sin fin un directorio dentro de sí mismo o de uno de sus subdirectorios (ahora un aviso indica que no es posible, también al mover)
* `Corrección` Problema por el que, durante la selección múltiple en el gestor de archivos y el centro de plugins, los avisos que aparecen en la parte inferior tapaban la barra de selección múltiple y no se podían tocar sus botones
* `Corrección` Problema por el que la posición de desplazamiento de la lista del gestor de archivos quedaba desajustada al volver a un directorio anterior, al entrar o salir del modo dividido o al recrearse la página, y las categorías plegadas se volvían a desplegar
* `Corrección` Problema por el que, tras elegir Shizuku en el gestor de archivos, el editor de código y otros lugares, no se daba ninguna explicación al denegar el permiso en el diálogo de autorización, y volver a elegirlo no tenía ningún efecto tras denegarlo marcando que no se volviera a preguntar
* `Corrección` La página del gestor de archivos solo sugería usar Shizuku o Root, sin la causa del fallo, cuando fallaba la lectura de un directorio restringido como Android/data con Shizuku o Root
* `Corrección` El cursor y los tiradores de selección de los campos de texto abiertos después (como los de las interfaces de scripts) tomaban el color del tema en cuanto este se había aplicado a los de otro campo de texto (Android 10 y versiones posteriores)
* `Corrección` Problema por el que, cuando el project.json de una aplicación empaquetada no incluía los permisos necesarios para el servicio de primer plano, la captura de pantalla o el inicio al arrancar, activar "Servicio de primer plano" provocaba un cierre inesperado, la captura de pantalla solo fallaba después de aceptar la autorización, o la aplicación no se ejecutaba al arrancar sin ningún aviso (ahora estos permisos se conservan siempre al empaquetar y, si faltan, se indica directamente el motivo; las aplicaciones ya empaquetadas deben empaquetarse de nuevo con el plugin APK Builder Template 1.3.0 o posterior) _[`issue #594`](https://github.com/SuperMonster003/AutoJs6/issues/594)_
* `Corrección` Problema por el que las aplicaciones empaquetadas no veían otras aplicaciones en Android 11 y posteriores, app.launch / launchApp devolvían false para aplicaciones instaladas, y app.launchApp no iniciaba la que tiene punto de entrada de inicio cuando varias aplicaciones compartían el mismo nombre (las aplicaciones ya empaquetadas deben empaquetarse de nuevo con el plugin APK Builder Template 1.3.0 o posterior) (consulta Documentación del proyecto > [app.launchApp](https://supermonster003.github.io/AutoJs6-Documentation/#/app?id=app-launchapp-appname))
* `Corrección` Problema por el que, en las aplicaciones empaquetadas, el aviso de servicio de accesibilidad desactivado pedía elegir AutoJs6 en lugar de la propia aplicación empaquetada, no se leía useFeatures y por tanto no se podía usar continuation, y la aplicación se cerraba en cuanto aparecía la solicitud de acceso al almacenamiento con "El inicio requiere acceso al almacenamiento compartido" activado (las aplicaciones ya empaquetadas deben empaquetarse de nuevo con el plugin APK Builder Template 1.3.0 o posterior) (consulta Documentación del proyecto > [auto.waitFor](https://supermonster003.github.io/AutoJs6-Documentation/#/automator?id=auto-waitfor))
* `Mejora` El primer acceso a paquetes y clases Java tras cargar dex / jar / aar en tiempo de ejecución, y la primera creación de objetos de clases Java generadas en tiempo de ejecución, como JavaAdapter, tardan notablemente menos
* `Mejora` Las sesiones de captura de pantalla se comparten dentro del proceso de AutoJs6: las capturas de pantalla de los scripts, los scripts hijos, los scripts de Node.js y Bun, las páginas web, MCP Server, etc. comparten una sola autorización y ya no se interrumpen entre sí, e images.getScreenCaptureOptions indica si la sesión se comparte y cuántos participantes tiene (se puede desactivar en los ajustes) (acceso: Ajustes > Script en ejecución > Uso compartido de la sesión de captura de pantalla)
* `Mejora` Cuando varios scripts comparten la sesión de captura de pantalla, solo se permite una grabación de pantalla a la vez: si otro script empieza a grabar, recibe un error que indica quién está grabando, y durante la grabación captureScreen de los demás scripts devuelve la imagen que se está grabando
* `Mejora` images.captureScreen es más rápido: con la imagen estática devuelve el último fotograma casi de inmediato, varios scripts que capturan la pantalla a la vez ya no hacen cola, y cuando no hay imagen nueva (por ejemplo, con la pantalla apagada) devuelve antes la captura anterior; lo mismo se aplica a las capturas de los scripts de Node.js y Bun
* `Mejora` Cuando la solicitud automática de captura de pantalla de images.captureScreen se deniega o agota el tiempo de espera, el diálogo de autorización ya no aparece una y otra vez durante la misma ejecución, sino que se lanza una excepción que indica el motivo (una llamada explícita a images.requestScreenCapture vuelve a solicitarla) _[`issue #601`](https://github.com/SuperMonster003/AutoJs6/issues/601)_
* `Mejora` Cuando el script principal de un proyecto no está en la raíz del proyecto, los módulos cargados con require mediante rutas relativas desde el script principal se buscan primero en la raíz del proyecto y, si no se encuentran, en el directorio del script principal
* `Mejora` app.launch / launchPackage / launchApp muestran una advertencia en la consola cuando el inicio falla o el sistema puede bloquearlo, con el motivo y qué hacer (por ejemplo, si falta el permiso "Mostrar sobre otras aplicaciones"), sin cambiar el valor de retorno (consulta Documentación del proyecto > [Fallos de inicio o interfaz que no se abre](https://supermonster003.github.io/AutoJs6-Documentation/#/app?id=%e5%90%af%e5%8a%a8%e5%a4%b1%e8%b4%a5%e6%88%96%e7%95%8c%e9%9d%a2%e6%9c%aa%e6%89%93%e5%bc%80-launch-failures))
* `Mejora` client.proxy del módulo http admite cadenas como "host:port", "socks5://host:port" o "direct", la nueva opción de solicitud proxy se aplica solo a la solicitud actual, y un valor incorrecto produce un error que enumera las formas aceptadas (consulta Documentación del proyecto > [HttpRequestBuilderOptions](https://supermonster003.github.io/AutoJs6-Documentation/#/httpRequestBuilderOptionsType?id=p-proxy))
* `Mejora` Las opciones targetBytes y quality de gallery.convert se pueden usar con la salida PNG para obtener un PNG comprimido con pérdida (requiere 3-Maple Image 3.5.0 o posterior)
* `Mejora` Descargas de plugins más fiables: si no se puede conectar con raw.githubusercontent.com, la lista de plugins se obtiene del espejo de jsDelivr; las descargas interrumpidas se reintentan automáticamente y se reanudan desde donde se detuvieron; y si siguen fallando, se muestran los detalles del fallo y se puede copiar el enlace de descarga o descargar con el navegador o con el gestor de descargas del sistema
* `Mejora` El centro de plugins instala y actualiza los plugins con descargas en segundo plano: el progreso se muestra en el elemento de la lista, se pueden descargar varios plugins a la vez y salir del centro de plugins no interrumpe la descarga; antes de instalar se comprueban el tamaño, el nombre del paquete, la versión y la firma del paquete de instalación, y los paquetes verificados se conservan, de modo que tras una cancelación o un fallo se pueden volver a instalar sin descargarlos de nuevo
* `Mejora` Elementos de la lista del centro de plugins más compactos: a la derecha se muestran siempre dos botones, la acción principal (botón de instalación o interruptor de activación) y "Más"; el color del nombre del plugin indica estados como recién instalado, fallo de activación o desactivado; y al tocar cualquier otro punto del elemento se ven los detalles
* `Mejora` En el centro de plugins, los plugins con SDK antiguo instalados en el dispositivo pero no incluidos en el índice de plugins (como los plugins de la época de Auto.js Pro) muestran ahora "[ Plugin con SDK antiguo ]" en lugar de la descripción, en vez de "[ Descripción Desconocida ]"
* `Mejora` Cambios en la página de configuración de un plugin del centro de plugins: los plugins sin entrada en el lanzador no pueden activar "Mostrar icono en el lanzador", "Ocultar plugin" pasa a ser el interruptor "Mostrar plugin", se reordenan los grupos, y "Protección avanzada" de 3-Adapt A11y solo aparece en Android 17 y posteriores
* `Mejora` La página de instrucciones de uso de un plugin permite copiar por separado el contenido, el Markdown o los bloques de código elegidos, y la página del historial de lanzamientos lleva el nombre del plugin como subtítulo y, sin conexión, muestra el historial de lanzamientos incluido en el plugin
* `Mejora` Cuando el complemento TypeScript Engine se niega a compilar (por ejemplo, con un WebView del sistema demasiado antiguo), la primera línea de la consola y el toast muestran ahora el motivo que da el complemento en lugar de indicar siempre que el complemento compilador de TypeScript no está disponible
* `Mejora` El interruptor de descripciones de plugins del asistente de instalación de plugins está activado por defecto y recuerda la elección, se pueden marcar otros plugins con cualquier configuración predefinida, y tras un ajuste manual se muestra "Personalizado"
* `Mejora` El menú del centro de plugins y el asistente de instalación de plugins incluyen la opción "Actualizar de 6.7 a 6.8", para abrir la guía de actualización de la documentación del proyecto (funciones que ahora ofrecen los plugins y los plugins correspondientes, significado de los errores habituales, qué hacer si falla la instalación de un plugin, etc.)
* `Mejora` Las descargas interrumpidas de modelos de generación de código y de fuentes del editor se reintentan automáticamente y se reanudan desde donde se detuvieron, y si una dirección de descarga falla se usa la siguiente
* `Mejora` Los botones, casillas, botones de opción, campos de texto y enlaces de los diálogos que no tienen un color propio siguen el color del tema (antes eran siempre azules) y se ajustan automáticamente al fondo del diálogo para que se vean bien (los diálogos que los scripts crean con el módulo dialogs no cambian)
* `Mejora` La página de ajustes añade la categoría "Desarrollador", que muestra la entrada "Opciones del desarrollador" antes oculta; las opciones del desarrollador se reorganizan, "Ajustes del servicio de IA" y "Ajustes de correo" pasan a configurarse en la propia interfaz de los plugins 3-Stone AI y 3-Stamp Mail, y "Token de GitHub" se mueve a Configuración del centro de plugins > Fuente de plugins en línea
* `Mejora` El botón "Comentarios" de la página "Acerca de" pasa a ser "GitHub" (abre la página del proyecto); la explicación que aparece al mantener pulsado el ajuste "Sobre la aplicación y el desarrollador" ya no tiene el botón "Unirse al grupo", y esa explicación y la del ajuste "Fuente de la documentación" indican que AutoJs6 ya no recibe mantenimiento
* `Mejora` La lista "Licencias" de la página "Acerca de" incluye ahora todas las bibliotecas de código abierto que AutoJs6 usa realmente y sus licencias (21 elementos existentes y 43 nuevos)
* `Mejora` Los ajustes restringidos de accesibilidad se pueden desbloquear automáticamente mediante Shizuku o Root, el administrador del servicio de accesibilidad solo los resalta cuando la restricción está confirmada, y si no se pueden desbloquear se explica cómo hacerlo manualmente
* `Mejora` auto(mode) (por ejemplo auto("fast")) se asegura, como auto(), de que el servicio de accesibilidad esté activado: si no lo está y no se puede activar automáticamente, abre los ajustes de accesibilidad y detiene el script (consulta Documentación del proyecto > [auto](https://supermonster003.github.io/AutoJs6-Documentation/#/automator?id=auto-mode))
* `Mejora` Los registros de la página de registros siguen disponibles después de reiniciar la aplicación o de que el sistema la cierre, la página conserva la posición de desplazamiento y el tamaño del texto al recrearse, y al mantener pulsada una entrada se pueden seleccionar varias para copiarlas o compartirlas
* `Mejora` La advertencia de los registros de que el entorno de ejecución (runtime) de un script no se liberó indica ahora la ubicación de la página de diagnóstico de memoria, que se abre al tocarla
* `Mejora` El modo cliente y el modo servidor reconocen el plugin AutoJs6 para JetBrains (para IntelliJ IDEA, WebStorm, etc.): los avisos y los administradores muestran el nombre y la versión del IDE, y se informa al IDE del inicio y el fin de los scripts, de modo que el botón de detener del IDE puede detener el script
* `Mejora` Al empaquetar una aplicación, si el proyecto o la ubicación de salida está en el almacenamiento compartido y AutoJs6 no tiene el permiso "Acceso a todos los archivos", se muestra un diálogo explicativo desde el que se puede conceder directamente
* `Mejora` Cuando en la página "Construir APK" solo se elige "V1" como esquema de firma, el diálogo de fallo del empaquetado explica el motivo (las aplicaciones firmadas solo con V1 no se pueden instalar en Android 11 y posteriores) y sugiere elegir un esquema que incluya V2
* `Mejora` Las aplicaciones empaquetadas ya no declaran las páginas y entradas del propio AutoJs6 (página principal, ajustes, editor, centro de plugins, widgets de la pantalla de inicio, plugin de Tasker, etc.), app.startActivity y métodos similares solo pueden abrir la página de configuración y la página de registros de la propia aplicación empaquetada, y el análisis de diseño ya no ofrece "Generar código"
* `Mejora` Las aplicaciones empaquetadas ya no incluyen el compilador DEX: los jar y aar del proyecto se convierten a DEX al empaquetar, y los jar que solo se obtienen en tiempo de ejecución necesitan la opción "Compilación DEX en tiempo de ejecución" de la página "Construir APK"
* `Mejora` Las aplicaciones empaquetadas ya no incluyen la interfaz, los paquetes complementarios, el gestor de archivos, el centro de plugins, el código de empaquetado y compilación ni las bibliotecas relacionadas que solo usa AutoJs6, ni el código cliente de los plugins Python, Lua, QuickJS, AutoJs4, Java y Kotlin Runtime; junto con la retirada del compilador DEX integrado, ocupan en total unos 17 MB menos; cuando un script usa estas funciones o bibliotecas, el error explica que solo están disponibles en AutoJs6 (consulta Documentación del proyecto > [Páginas y clases de AutoJs6 que no están en las aplicaciones empaquetadas](https://supermonster003.github.io/AutoJs6-Documentation/#/qa?id=%e6%89%93%e5%8c%85%e5%ba%94%e7%94%a8%e4%b8%ad%e6%b2%a1%e6%9c%89%e7%9a%84-autojs6-%e9%a1%b5%e9%9d%a2%e4%b8%8e%e7%b1%bb)) (consulta Documentación del proyecto > [Bibliotecas que no incluyen las aplicaciones empaquetadas](https://supermonster003.github.io/AutoJs6-Documentation/#/scriptingJava?id=%e6%89%93%e5%8c%85%e5%ba%94%e7%94%a8%e4%b8%8d%e5%8c%85%e5%90%ab%e7%9a%84%e5%ba%93))
* `Mejora` En las aplicaciones empaquetadas no están disponibles camera, gallery, terminal, yolo, installer, plugins.tools ni las partes de alarms, video, audio, files.batchRename y ai.agent que necesitan un plugin: las consultas de estado indican que no están disponibles y las demás llamadas lanzan un error con el código PACKAGED_APP_UNAVAILABLE (alarms.system, video.record y audio.record siguen disponibles) (consulta Documentación del proyecto > [Páginas y clases de AutoJs6 que no están en las aplicaciones empaquetadas](https://supermonster003.github.io/AutoJs6-Documentation/#/qa?id=%e6%89%93%e5%8c%85%e5%ba%94%e7%94%a8%e4%b8%ad%e6%b2%a1%e6%9c%89%e7%9a%84-autojs6-%e9%a1%b5%e9%9d%a2%e4%b8%8e%e7%b1%bb))
* `Mejora` Se elimina de la página de configuración del proyecto la casilla "Modo estable", que no tenía efecto, y el project.json de los 3 proyectos de "Diseño" de los ejemplos usa claves canónicas (by [X-SCI-TECH](https://github.com/X-SCI-TECH)) _[`issue #598`](https://github.com/SuperMonster003/AutoJs6/issues/598)_ _[`pr #599`](https://github.com/SuperMonster003/AutoJs6/pull/599)_
* `Mejora` La página de configuración del proyecto permite editar directamente más elementos (tipo de proyecto, opciones de ejecución, lema de la pantalla de inicio y "Opciones de construcción del APK", plegadas por defecto), y su menú añade "Editar project.json", tras lo cual la página vuelve a leer el archivo al regresar del editor
* `Mejora` Al guardar project.json, la página de configuración del proyecto y la página de empaquetado conservan las claves que la página no gestiona y su posición original, y arm64 en abis se reconoce como arm64-v8a
* `Mejora` El directorio de trabajo de scripts predeterminado se crea automáticamente cuando se tiene acceso al almacenamiento, en lugar de mostrar "El directorio no existe"; sin ese acceso, el gestor de archivos explica el permiso necesario y ofrece un botón "Conceder permiso"
* `Mejora` El diálogo "Acceso a directorios" del gestor de archivos pasa a ser una lista de opciones con iconos, cada una con su uso y su estado, y las opciones no disponibles aparecen atenuadas con el motivo
* `Mejora` El menú de ruta del gestor de archivos se reorganiza: los botones se reparten en dos filas con textos más cortos, Android/data y otros elementos pasan a "Más", plegado por defecto, el menú sigue abierto al abrir un diálogo o la página de ajustes, y en pantallas anchas se muestra al final de la barra de ruta
* `Mejora` Mantener pulsado cualquier segmento de la barra de ruta en la parte superior del gestor de archivos copia la ruta completa desde la raíz hasta ese segmento
* `Mejora` "Copias de edición" del gestor de archivos pasa a llamarse "Copias de edición privilegiada" y explica su función (copias guardadas automáticamente antes de editar con Shizuku / Root), y el elemento aparece atenuado con el motivo cuando no hay autorización
* `Mejora` Cambios en los botones de las filas del gestor de archivos: al tocar un paquete de instalación, una imagen o un archivo de audio o vídeo se muestra su información, y para verlo o reproducirlo se usan los botones de la fila; las filas de imagen añaden "Editar", las filas de carpeta de proyecto añaden "Ejecutar" y "Editar", y las filas de archivo ya no muestran el icono del plugin
* `Mejora` Cuando una acción de plugin o una operación con archivos comprimidos falla en el gestor de archivos, el mensaje se muestra en el idioma de la interfaz y explica el motivo y qué hacer, en lugar de un error interno en inglés; si una carpeta de un archivo comprimido no se puede leer, el archivo comprimido se puede volver a abrir directamente
* `Dependencia` CircularReveal localizado versión 2.0.1
* `Dependencia` commonmark-java localizado versión 0.9.0
* `Dependencia` EasyWindow (for Toaster) localizado versión 10.3
* `Dependencia` Toaster localizado versión 12.6
* `Dependencia` Añadido SLF4J API versión 1.7.21

# v6.8.0

###### 2026/11/03 - Algunas funciones pasan a complementos; actualiza con precaución

* `Sugerencia` Algunas funciones integradas pasan a complementos independientes (como OCR, reconocimiento de códigos de barras, OpenCV, OpenCC, Pinyin, MediaInfo, terminal y documentación del proyecto sin conexión); instala y activa los complementos correspondientes en el Centro de complementos antes de usarlas
* `Sugerencia` Promise y parte de la sintaxis del motor Rhino siguen ahora la especificación ECMAScript (por ejemplo, las devoluciones de llamada de Promise se ejecutan como microtareas y reasignar una variable const lanza TypeError); los scripts que dependen del comportamiento anterior pueden requerir ajustes
* `Sugerencia` El control console y la consola flotante muestran los registros del script actual; los registros globales se consultan mediante globalconsole o la página de registros
* `Sugerencia` El SDK de destino de las aplicaciones empaquetadas cambia de 29 a 37; el acceso al almacenamiento compartido y a la red local requiere los permisos exigidos por el sistema
* `Sugerencia` Al usar images u otras funciones que dependen de OpenCV en aplicaciones empaquetadas, selecciona el complemento OpenCV al empaquetar
* `Nuevo` Asistente de configuración para completar sucesivamente la solicitud de permisos y la instalación de complementos en el primer uso, accesible desde el mensaje de bienvenida de la página principal tras el primer inicio (acceso: Ajustes > Configuración > Asistente de configuración)
* `Nuevo` Asistente de instalación de complementos para seleccionar complementos oficiales por categoría e instalarlos por lotes, con instalación silenciosa mediante 3-Setup Installer cuando hay autorización de Shizuku/Root/Dhizuku (acceso: Asistente de configuración/menú del botón flotante de la pestaña Complementos/menú "+" del Centro de complementos)
* `Nuevo` Asistente de permisos para seleccionar los permisos necesarios y solicitarlos sucesivamente, con perfiles integrados "Estándar"/"Mínimo"/"Todos" y perfiles personalizados (acceso: Asistente de configuración/botón del título del grupo "Permisos" en el panel lateral)
* `Nuevo` El motor Rhino admite la sintaxis class, incluidos campos, bloques estáticos, miembros privados, herencia de tipos integrados como Error/Array/Map y extensión de clases e interfaces de Java (consulta Documentación del proyecto > [Sintaxis de clases](https://supermonster003.github.io/AutoJs6-Documentation/#/classSyntax))
* `Nuevo` El motor Rhino admite async/await, incluidas funciones async, funciones flecha async, métodos async, generadores async y for await (consulta Documentación del proyecto > [async/await y continuaciones](https://supermonster003.github.io/AutoJs6-Documentation/#/asyncAwait))
* `Nuevo` Complementos Node.js Runtime y Bun Runtime para ejecutar scripts y proyectos de Node.js y Bun, con acceso a la mayoría de las capacidades de scripting de AutoJs6, como automatización, imágenes, interfaz y archivos
* `Nuevo` Complementos Python Runtime, Lua Runtime y QuickJS Runtime para ejecutar scripts de Python, Lua y QuickJS (JavaScript)
* `Nuevo` Complementos Java Runtime y Kotlin Runtime para compilar y ejecutar código Java/Kotlin (Java requiere Android 7+, Kotlin requiere Android 8+)
* `Nuevo` Complemento TypeScript Engine para compilar y ejecutar archivos y proyectos TypeScript, con comprobación de tipos y diseños TSX en modo UI; las tareas programadas, los accesos directos y la página de registros también pueden ejecutar TypeScript
* `Nuevo` Módulo ai para llamar a modelos locales o en línea mediante complementos proveedores de IA (como 3-Stone AI), con salida en streaming, sesiones persistentes y resultados JSON estructurados (consulta: Ejemplos > ai)
* `Nuevo` API de scripts ai.agent para iniciar y controlar tareas de 3-Stove Agent (incluidos el modo de planificación y las tareas en segundo plano); los scripts también pueden registrarse para que el agente los llame (requiere 3-Stove Agent) (consulta: Ejemplos > agent)
* `Nuevo` Complemento MCP Server para acceder a scripts, archivos y operaciones del dispositivo de AutoJs6 mediante clientes MCP (acceso: panel lateral/Centro de complementos)
* `Nuevo` Módulo compose para construir interfaces, ventanas flotantes y diálogos con Jetpack Compose; el editor de código puede abrir las interfaces en el diseñador visual de 3-Block Compose para editarlas (requiere 3-Block Compose) (consulta: Ejemplos > 3-Block Compose)
* `Nuevo` Módulo speech para reconocimiento de voz sin conexión, detección de palabras de activación, síntesis de voz, reconocimiento de hablantes y análisis de audio (requiere 3-Macaw Speech) (consulta: Ejemplos > 3-Macaw Speech)
* `Nuevo` Complemento 3-Shell Terminal para usar una terminal dentro de la aplicación; los scripts pueden gestionar sesiones de terminal mediante el objeto global terminal (acceso: panel lateral/barra de herramientas del proyecto/menú de carpetas del gestor de archivos) (consulta: Ejemplos > Terminal)
* `Nuevo` Módulo installer para instalar, actualizar y desinstalar aplicaciones, con operaciones silenciosas mediante Shizuku/Root/Dhizuku (requiere 3-Setup Installer) (consulta Documentación del proyecto > [Instalador](https://supermonster003.github.io/AutoJs6-Documentation/#/installer))
* `Nuevo` Módulo mail para enviar, recibir y buscar correos, descargar adjuntos y vigilar la llegada de correos nuevos (requiere 3-Stamp Mail) (consulta Documentación del proyecto > [Correo](https://supermonster003.github.io/AutoJs6-Documentation/#/mail))
* `Nuevo` Módulo epub para leer el contenido de libros electrónicos y abrir el lector (requiere 3-Folio EPUB) (consulta Documentación del proyecto > [Libros electrónicos](https://supermonster003.github.io/AutoJs6-Documentation/#/epub))
* `Nuevo` Módulo gallery para seleccionar, ver, editar y convertir imágenes (requiere 3-Maple Image) (consulta Documentación del proyecto > [Galería](https://supermonster003.github.io/AutoJs6-Documentation/#/gallery))
* `Nuevo` Objeto global imgui para construir ventanas flotantes e interfaces a pantalla completa con Dear ImGui (requiere el complemento ImGui)
* `Nuevo` Módulo yolo para la detección de objetos mediante el complemento YOLO (consulta Documentación del proyecto > [YOLO](https://supermonster003.github.io/AutoJs6-Documentation/#/yolo))
* `Nuevo` Método files.batchRename para renombrar archivos por lotes según reglas como buscar y reemplazar, expresiones regulares, contadores y fechas, con vista previa y deshacer (requiere Batch Rename) (consulta Documentación del proyecto > [Archivos](https://supermonster003.github.io/AutoJs6-Documentation/#/files))
* `Nuevo` Módulo plugins.tools para listar y llamar a las herramientas que ofrecen los complementos (requiere un complemento que ofrezca herramientas) (consulta Documentación del proyecto > [Complementos](https://supermonster003.github.io/AutoJs6-Documentation/#/plugins))
* `Nuevo` Métodos images.quantize/quantizeToFile y opción de cuantización de images.save y métodos similares para comprimir imágenes PNG (requiere Image Quantization)
* `Nuevo` Módulo flow y método global waitAsync para encadenar esperas y operaciones, con ramas, bucles, tiempos de espera, reintentos y cancelación (consulta Documentación del proyecto > [Flujo](https://supermonster003.github.io/AutoJs6-Documentation/#/flow))
* `Nuevo` Métodos de automatización como smartClick/scrollUntil/typeInto/launchAndWait y métodos de espera como waitForIdle/waitForToast para pulsar controles, desplazarse hasta encontrar, introducir texto y cambiar de aplicación (con soporte para cadenas Flow)
* `Nuevo` El método select admite sintaxis de selectores en cadena que combina atributos, expresiones regulares y condiciones booleanas
* `Nuevo` Métodos como isStale/waitUntilGone/toJSON/first/last/clickEach para UiObject y colecciones de controles, para esperar estados de nodos, serializar y operar control por control
* `Nuevo` Métodos auto.findWindows/explain/dump para obtener ventanas por condiciones, diagnosticar selectores y volcar árboles de nodos
* `Nuevo` Métodos shell.spawn/shizuku.spawn para ejecutar comandos como procesos y leer su salida en tiempo real, con escritura de entrada, pseudoterminales y finalización de procesos (la opción adb y shizuku.spawn requieren Shizuku; la opción root requiere acceso Root)
* `Nuevo` El constructor Shell admite el objeto de opciones { cmd, root, adb, pty, env, cwd } y añade métodos como $shell.setDefaultOptions/checkAccess (compatible con Auto.js Pro)
* `Nuevo` Módulo settings para leer, modificar y exportar por categorías los ajustes de la aplicación (Ref to [Auto.js Pro](https://g.pro.autojs.org/)) (consulta Documentación del proyecto > [Ajustes](https://supermonster003.github.io/AutoJs6-Documentation/#/settings))
* `Nuevo` Módulo work_manager para gestionar tareas programadas y tareas de difusión (Ref to [Auto.js Pro](https://g.pro.autojs.org/)) (consulta: Documentación del proyecto > [Work Manager](https://supermonster003.github.io/AutoJs6-Documentation/#/workManager))
* `Nuevo` Módulo power_manager para consultar y solicitar la exclusión de la optimización de batería (Ref to [Auto.js Pro](https://g.pro.autojs.org/)) (consulta: Documentación del proyecto > [Power Manager](https://supermonster003.github.io/AutoJs6-Documentation/#/powerManager))
* `Nuevo` Módulo memory para leer desde scripts los diagnósticos de memoria de AutoJs6, como instantáneas de memoria, entornos de ejecución de scripts no liberados y volcados de montón hprof (consulta Documentación del proyecto > [Memoria](https://supermonster003.github.io/AutoJs6-Documentation/#/memory)) _[`issue #452`](https://github.com/SuperMonster003/AutoJs6/issues/452)_
* `Nuevo` Módulo tts para convertir texto en voz (consulta: Documentación del proyecto > [Texto a voz](https://supermonster003.github.io/AutoJs6-Documentation/#/tts))
* `Nuevo` Objeto global pangu para ajustar y comprobar el espaciado entre texto chino y occidental (consulta: Documentación del proyecto > [Espaciado de texto](https://supermonster003.github.io/AutoJs6-Documentation/#/pangu))
* `Nuevo` Métodos como distance/blend/contrast/harmony y objeto colors.theme en el módulo colors, para cálculos de color, generación de paletas, conversión a los espacios de color OKLab/OKLCH y cambio del color del tema de la aplicación (consulta: Ejemplos > Imágenes y colores)
* `Nuevo` Métodos images.countPointsByColor/getMeanColor para contar píxeles del color indicado y obtener el color medio
* `Nuevo` Método device.getMarketName y propiedad device.pageSize (getter) para obtener el nombre comercial del dispositivo y el tamaño de página de memoria del sistema _[`issue #513`](https://github.com/SuperMonster003/AutoJs6/issues/513)_
* `Nuevo` Métodos console.setTimeVisible/setTimeFormat/setColorful/setAvoidStatusBar/setInputVisible y sus opciones correspondientes en console.build
* `Nuevo` Métodos runtime.loadAar/loadJarWithR8 para cargar archivos AAR dinámicamente y cargar archivos JAR mediante el complemento R8 Compiler (este último es experimental)
* `Nuevo` Los diseños de UI admiten recursos del directorio res del proyecto, como cadenas, colores, estilos e imágenes, y eligen directorios con calificadores según el modo nocturno, el idioma, la orientación de la pantalla y más (consulta Documentación del proyecto > [Interfaz de usuario](https://supermonster003.github.io/AutoJs6-Documentation/#/ui))
* `Nuevo` Los diseños XML nativos de Android admiten más atributos de controles, diseños ConstraintLayout/CoordinatorLayout y componentes Material (consulta Documentación del proyecto > [Atributos XML de Android](https://supermonster003.github.io/AutoJs6-Documentation/#/uiAndroidAttributes))
* `Nuevo` Método ui.useAndroidLayout para activar los controles de diseño nativos de Android
* `Nuevo` Control globalconsole en modo UI para mostrar registros globales; los controles console admiten configuración de título, estilo y campo de entrada
* `Nuevo` Los detectores de eventos del modo UI admiten la suspensión de corrutinas (como dialogs.confirm(...).await()), lo que requiere activar la función continuation en el proyecto de script (consulta Documentación del proyecto > [Continuaciones](https://supermonster003.github.io/AutoJs6-Documentation/#/continuation))
* `Nuevo` Las devoluciones de llamada de base de datos del módulo sqlite admiten el método onDowngrade para gestionar la reducción de versión de la base de datos (consulta Documentación del proyecto > [SQLite](https://supermonster003.github.io/AutoJs6-Documentation/#/sqlite))
* `Nuevo` Página "Gestionar ajustes de AutoJs6" para exportar/importar ajustes por categorías, restaurar los valores predeterminados y deshacer la última operación, con credenciales cifradas y copias de seguridad automáticas (acceso: Ajustes > Configuración > Gestionar ajustes de AutoJs6)
* `Nuevo` Copia de seguridad de accesos directos para archivar automáticamente los accesos directos de la pantalla de inicio, con exportación/importación y restauración por lotes (acceso: Ajustes > Configuración > Copia de seguridad de accesos directos)
* `Nuevo` Administrador del servicio de accesibilidad con inicio y parada, limpieza de caché, autodiagnóstico, supervisión de eventos y copia de diagnósticos (acceso: entrada del servicio de accesibilidad en el panel lateral)
* `Nuevo` El gestor de archivos admite la selección múltiple y la copia/movimiento/eliminación por lotes, con una nueva barra de ruta para saltar a carpetas superiores, retroceder/avanzar y cambiar a la tarjeta SD
* `Nuevo` El gestor de archivos permite explorar carpetas restringidas y editar sus archivos mediante Shizuku o Root (requiere la autorización correspondiente; las ubicaciones accesibles dependen del sistema)
* `Nuevo` Opción "Ejecutar en ventana flotante" en el menú de scripts del administrador de archivos, con barra flotante para iniciar/detener scripts, editar archivos y consultar registros
* `Nuevo` El gestor de archivos permite explorar archivos comprimidos, previsualizar archivos Markdown/HTML, ver imágenes, reproducir audio/vídeo y abrir libros electrónicos mediante los complementos correspondientes
* `Nuevo` El gestor de archivos permite ver la información y el manifiesto de paquetes de instalación como APK/APKS/XAPK/AAB
* `Nuevo` El gestor de archivos permite renombrar por lotes archivos y carpetas mediante el complemento Batch Rename, con vista previa de los nuevos nombres, deshacer e historial de cambios de nombre (acceso: barra de selección múltiple/menú de carpetas/menú "Más" del diálogo de cambio de nombre)
* `Nuevo` Opciones "Ejecutar con AutoJs4" y "Ejecutar con AutoJs4 y comparar" en el menú de scripts del gestor de archivos, para ejecutar scripts con el motor AutoJs4 y comparar los resultados (requiere AutoJs4 Runtime)
* `Nuevo` El editor de código admite el editor Ace mediante el complemento Ace Editor, con autocompletado, sugerencias de parámetros, documentación emergente, diagnósticos y panel de atajos, y el motor del editor se elige en los ajustes
* `Nuevo` El editor de código permite previsualizar el diseño de los scripts en modo ui dentro del editor y saltar al código fuente al tocar un control en la vista previa (acceso: interruptor "Vista previa" de la barra de herramientas)
* `Nuevo` El editor admite un panel inferior de registros, inicio/parada de scripts y salto al código fuente de marcos de pila (by [M17764017422](https://github.com/M17764017422)) _[`pr #502`](https://github.com/SuperMonster003/AutoJs6/pull/502)_
* `Nuevo` El editor de código admite una página de ajustes propia, el modo inmersivo a pantalla completa y la conversión de codificación de archivos, con una barra de información que muestra la posición del cursor y la codificación
* `Nuevo` El análisis de diseño añade una barra de búsqueda y "Copiar como selector", permite guardar árboles de nodos para analizarlos sin conexión, y "Generar código" admite más modos de espera, acciones y el estilo Flow
* `Nuevo` Los colores del tema admiten bibliotecas de colores propias, que pueden crearse, clonarse, importarse/exportarse y editarse
* `Nuevo` Bibliotecas de colores inteligentes que cambian el color del tema automáticamente según estados como el modo nocturno, la franja horaria, el amanecer/atardecer y el nivel de batería, con ajustes predefinidos como "Seguir el fondo de pantalla"
* `Nuevo` El historial de versiones admite vistas previas, comparación de diferencias, instantáneas manuales y versiones fijadas, y la papelera admite restauración por lotes y vista previa del contenido, ambos con políticas de retención configurables
* `Nuevo` Las tareas programadas admiten programación mensual/anual/cuenta atrás y condiciones de finalización de repeticiones _[`issue #294`](https://github.com/SuperMonster003/AutoJs6/issues/294)_ _[`issue #537`](https://github.com/SuperMonster003/AutoJs6/issues/537)_
* `Nuevo` Las carpetas de proyecto permiten crear tareas programadas y tareas de difusión, y las tareas de difusión añaden el tipo "Al llegar un correo" (requiere 3-Stamp Mail)
* `Nuevo` Herramienta "Selector de color de pantalla" en el panel lateral (requiere 3-Color Picker)
* `Nuevo` Página "Diagnóstico de memoria" en las opciones de desarrollador para ver el uso de memoria y los scripts finalizados que no se han liberado, con exportación de volcados de montón hprof (acceso: Opciones de desarrollador > Diagnóstico de memoria)
* `Nuevo` Las opciones de desarrollador permiten ver los registros de salida de procesos (Android 11+) y añaden el interruptor "Permitir que los scripts de Node.js usen Inspector" para depurar scripts de Node.js con puntos de interrupción
* `Nuevo` Página de gestión de modelos de generación de código, con importación local, descarga bajo demanda, gestión de varias versiones y actualización de modelos oficiales (acceso: Ajustes > Servicio de accesibilidad > Modelos de generación de código)
* `Nuevo` Las aplicaciones empaquetadas admiten proyectos y scripts de Node.js, que requieren el complemento Node.js Runtime en tiempo de ejecución
* `Nuevo` Las aplicaciones empaquetadas admiten compilar proyectos TypeScript durante el empaquetado, con cifrado opcional del resultado compilado
* `Nuevo` La configuración de aplicaciones empaquetadas permite mostrar u ocultar registros y configurar accesos directos del lanzador _[`issue #550`](https://github.com/SuperMonster003/AutoJs6/issues/550)_
* `Nuevo` La conexión del complemento VSCode admite escaneo QR, confirmación de emparejamiento y detección en la red local (requiere el complemento VSCode 1.1.0+)
* `Nuevo` Gestión remota de archivos y ejecución de scripts en el dispositivo desde la extensión de VSCode (requiere la extensión de VSCode 1.1.0+)
* `Nuevo` Gestor de conexiones para los modos cliente y servidor, con reconexión automática tras desconexiones inesperadas en modo cliente
* `Corrección` La memoria no se liberaba al terminar los scripts o cerrar algunas páginas, por lo que su uso crecía con cada ejecución (por ejemplo, en scripts que usan threads.start, temporizadores, WebSocket, controles webview o runtime.loadDex) _[`issue #548`](https://github.com/SuperMonster003/AutoJs6/issues/548)_
* `Corrección` AutoJs6 y las aplicaciones empaquetadas se cerraban al iniciarse, o no podían abrir datos como el historial de versiones y la papelera, cuando encontraban datos escritos por una versión más reciente (por ejemplo, tras instalar una versión anterior)
* `Corrección` En Android 14+, solicitar captura de pantalla podía bloquear la aplicación por errores al iniciar el servicio en primer plano _[`issue #516`](https://github.com/SuperMonster003/AutoJs6/issues/516)_
* `Corrección` images.captureScreen lanzaba SecurityException en Android 14+ después de girar la pantalla o cuando la imagen permanecía estática
* `Corrección` Las llamadas repetidas a OCR desde varios hilos o archivos podían solicitar repetidamente el permiso de captura de pantalla _[`issue #551`](https://github.com/SuperMonster003/AutoJs6/issues/551)_
* `Corrección` El servicio del complemento Paddle OCR no se recuperaba tras una desconexión ni se activaba automáticamente cuando no estaba en ejecución _[`issue #515`](https://github.com/SuperMonster003/AutoJs6/issues/515)_ _[`issue #525`](https://github.com/SuperMonster003/AutoJs6/issues/525)_ _[`issue #517`](https://github.com/SuperMonster003/AutoJs6/issues/517)_
* `Corrección` En algunos sistemas (como ColorOS) no era posible conectar con complementos que no estaban en ejecución y había que activarlos manualmente en el Centro de complementos
* `Corrección` Las aplicaciones empaquetadas podían cerrarse al usar Paddle OCR y Rapid OCR sucesivamente, y OCR no estaba disponible al seleccionar varias versiones del complemento Paddle OCR
* `Corrección` app.isInstalled/kill y otros métodos no podían utilizar correctamente parámetros de nombre de paquete _[`issue #495`](https://github.com/SuperMonster003/AutoJs6/issues/495)_
* `Corrección` dialogs.multiChoice convertía incorrectamente los resultados de selección múltiple en cadenas _[`issue #518`](https://github.com/SuperMonster003/AutoJs6/issues/518)_
* `Corrección` Las declaraciones const del cuerpo de un bucle no se reasignaban en cada iteración (por ejemplo, `const item = list[i]` en un bucle for/while conservaba siempre el primer valor)
* `Corrección` Comportamientos incorrectos de los ámbitos, la conversión de argumentos y algunos métodos integrados (como Object.fromEntries y Object.defineProperty) del motor Rhino _[`Rhino #2518`](https://github.com/mozilla/rhino/issues/2518)_
* `Corrección` Las expresiones regulares con escapes de propiedades Unicode lanzaban excepciones en Android 7.x
* `Corrección` runtime.loadJar no podía cargar archivos class compilados con versiones más recientes de Java, y runtime.loadDex/loadJar podían fallar en Android 7.x
* `Corrección` await dentro de corrutinas no lanzaba errores ante un rechazo, los scripts terminaban al volver a suspenderse tras reanudarse y el método wait de Promise bloqueaba indefinidamente el hilo del script
* `Corrección` Las llamadas a métodos relacionados con shell podían bloquearse en dispositivos sin acceso Root
* `Corrección` La aplicación podía cerrarse si un diálogo de script se cerraba al terminar su hilo o si se detenía un script mientras un hilo secundario procesaba imágenes
* `Corrección` Ocasionalmente los scripts no terminaban automáticamente tras finalizar sus hilos secundarios o temporizadores, y aparecían errores ocasionales al detener scripts con temporizadores setInterval
* `Corrección` ui.run, threads.disposable, los diálogos bloqueantes, los gestos y métodos similares a veces volvían antes de tiempo o se bloqueaban indefinidamente al esperar resultados de otros hilos
* `Corrección` La posición y el tamaño de la consola flotante dependían del orden de las llamadas, y arrastrar su barra de título podía dejar de funcionar
* `Corrección` console.log y métodos similares mostraban los valores de cadena dentro de objetos o arreglos sin comillas simples, a diferencia del formato de Auto.js 4
* `Corrección` La opción insecure de las solicitudes http podía hacer que solicitudes posteriores omitieran la validación de certificados, y la configuración de seguridad de red podía bloquear inesperadamente las solicitudes HTTP en las versiones publicadas
* `Corrección` Leer el cuerpo de la respuesta en las devoluciones then de las Promise devueltas por http.getAsync y métodos similares lanzaba NetworkOnMainThreadException
* `Corrección` No se podía abrir el selector de archivos de los controles WebView en modo UI
* `Corrección` Las expresiones de las plantillas de elementos de los controles list/grid en modo UI no podían acceder al elemento actual, por lo que los elementos de la lista aparecían vacíos
* `Corrección` Atributos como la alineación de RelativeLayout, paddingHorizontal/paddingVertical y scrollbars no tenían efecto o impedían cargar el diseño, y los scripts de UI podían cerrarse inesperadamente en pantalla dividida
* `Corrección` Los argumentos de expresión regular de los selectores, los selectores contains y los límites de número de resultados funcionaban mal, y las excepciones lanzadas por los métodos globales de selectores no podían capturarse con try/catch
* `Corrección` UiObject#child/parent y métodos similares podían entrar en recursión infinita, UiObject#clickBounds podía finalizar inesperadamente el bucle de eventos del script y, con findOnUiThread activado, la búsqueda de controles podía esperar indefinidamente
* `Corrección` Tras reiniciar el servicio de accesibilidad, las consultas de selectores devolvían resultados vacíos y las devoluciones de llamada de eventos dejaban de funcionar, y el estado y el inicio/parada del servicio no coincidían con el interruptor del panel lateral
* `Corrección` El servicio de accesibilidad podía interrumpirse inesperadamente al realizar operaciones consecutivas como back _[`issue #527`](https://github.com/SuperMonster003/AutoJs6/issues/527)_
* `Corrección` Las acciones globales de automator podían lanzar NullPointerException en la primera llamada, y las coordenadas verticales de los gestos se escalaban incorrectamente
* `Corrección` El observador de notificaciones notificaba las notificaciones del sistema como mensajes emergentes y omitía eventos de notificación
* `Corrección` currentPackage/currentActivity podían devolver el paquete y la Activity de una ventana ya cerrada (como la interfaz del sistema o el lanzador) (by [DeanTMaxim](https://github.com/DeanTMaxim)) _[`issue #570`](https://github.com/SuperMonster003/AutoJs6/issues/570)_ _[`pr #571`](https://github.com/SuperMonster003/AutoJs6/pull/571)_
* `Corrección` Algunos métodos de images podían liberar imágenes antes de tiempo, perder memoria nativa o cerrar la aplicación con argumentos no válidos
* `Corrección` Resultados de coincidencia, precisión de coordenadas y ordenación incorrectos en images.findImage/matchTemplate/matchFeatures, y resultados erróneos de images.invert/clip y métodos similares
* `Corrección` El algoritmo hs de colors.isSimilar/images.detectColor devolvía resultados erróneos, y colors.rgb/rgba no procesaban correctamente componentes decimales o porcentuales
* `Corrección` Al ejecutar scripts mediante URI externos, en segundo plano o desde Tasker se perdía la ruta o la extensión original, o el script no se ejecutaba _[`issue #545`](https://github.com/SuperMonster003/AutoJs6/issues/545)_ _[`issue #501`](https://github.com/SuperMonster003/AutoJs6/issues/501)_
* `Corrección` Los scripts iniciados mediante intents con rutas /sdcard no se encontraban en dispositivos sin el enlace /sdcard (como Fire OS) (by [djbclark](https://github.com/djbclark)) _[`pr #558`](https://github.com/SuperMonster003/AutoJs6/pull/558)_
* `Corrección` Los archivos auto ejecutados desde el gestor de archivos, tareas programadas o intents externos se ejecutaban como scripts de JavaScript
* `Corrección` Los proyectos de script no se ejecutaban desde la entrada indicada en project.json, y los scripts con BOM no se leían con su codificación real
* `Corrección` La importación desde URI externos podía escribir fuera de la carpeta de destino o sobrescribir archivos con el mismo nombre por un tratamiento incorrecto del nombre de archivo
* `Corrección` El gestor de archivos mostraba los fallos de lectura como carpetas vacías, parpadeaba o restablecía la posición de desplazamiento al volver a una página y dejaba elementos con fondo gris
* `Corrección` Al restaurar desde el historial de versiones o la papelera podía perderse el contenido existente, el historial de versiones no seguía a los archivos movidos y ninguno de los dos era accesible en entornos multiusuario
* `Corrección` El editor de código podía perder el cursor, la selección o el contenido no guardado al recrearse la página, y el teclado en pantalla tapaba el área de contenido
* `Corrección` Los controles del panel lateral se recortaban en pantallas estrechas, y la aplicación podía cerrarse al cerrar la página principal o con gestos de varios dedos
* `Corrección` Un valor guardado no válido de "Mantener la pantalla encendida en primer plano" en el panel lateral podía cerrar la página principal (by [djbclark](https://github.com/djbclark)) _[`pr #557`](https://github.com/SuperMonster003/AutoJs6/pull/557)_
* `Corrección` El menú del botón flotante mostraba un nombre de paquete y una información de Activity incorrectos para la aplicación reciente _[`issue #529`](https://github.com/SuperMonster003/AutoJs6/issues/529)_
* `Corrección` El diálogo "Ejecutar script" del botón flotante podía no restaurarse después de minimizarlo (corrección tentativa) _[`issue #500`](https://github.com/SuperMonster003/AutoJs6/issues/500)_
* `Corrección` Al actualizar, el Centro de complementos podía perder complementos instalados, mostrar una lista vacía o instalar una variante incorrecta (como elegir paquetes x86_64 en dispositivos x86)
* `Corrección` Los complementos no podían activarse tras su autorización o un fallo temporal de conexión, y el complemento Offline Docs no podía volver a activarse después de desactivarlo
* `Corrección` Las funciones relacionadas con Shizuku indicaban que el servicio Shizuku no estaba disponible en el primer uso tras actualizar AutoJs6
* `Corrección` Los comandos iniciados mediante Shizuku (como la escucha de las teclas de volumen) seguían ejecutándose en segundo plano y se acumulaban después de forzar la detención de AutoJs6 _[`issue #474`](https://github.com/SuperMonster003/AutoJs6/issues/474)_
* `Corrección` No se podía crear RootAutomator con solo el acceso de Shizuku, y el proceso de escucha de eventos de entrada no terminaba al acabar la grabación de un script
* `Corrección` El interruptor "Controlar la ejecución de scripts con la tecla 'Subir volumen'" de los ajustes requería reiniciar la aplicación para aplicarse
* `Corrección` Cancelar el empaquetado de un APK notificaba un fallo de compilación, y la verificación del certificado de firma y la detección de firmas en Android 9-11 funcionaban mal
* `Corrección` Las aplicaciones empaquetadas sin componentes de ejecución podían cerrarse por la falta de bibliotecas nativas de shell, y los scripts de UI empaquetados mostraban ocasionalmente una página en blanco y se cerraban al iniciarse
* `Corrección` No se podía continuar con la confirmación de la instalación al instalar APK en segundo plano
* `Corrección` Los archivos eliminados permanecían en el dispositivo al guardar proyectos desde la extensión de VSCode _[`vscode-ext issue #29`](https://github.com/SuperMonster003/AutoJs6-VSCode-Extension/issues/29)_
* `Corrección` Recibir archivos de proyecto desde VSCode podía agotar la memoria por el tratamiento de registros _[`issue #523`](https://github.com/SuperMonster003/AutoJs6/issues/523)_
* `Corrección` Las conexiones obsoletas de la extensión de VSCode bloqueaban el envío de registros, por lo que las conexiones nuevas no recibían registros _[`issue #385`](https://github.com/SuperMonster003/AutoJs6/issues/385)_
* `Corrección` La búsqueda de actualizaciones no elegía los paquetes de instalación según la prioridad de ABI del dispositivo
* `Corrección` La conversión de coordenadas de pantalla (cXy/cYx/setScaleBases) era incorrecta, y device.width/height aparecían intercambiados en dispositivos cuya orientación natural es horizontal
* `Corrección` Los bloqueos de activación de device.keepAwake/keepScreenOn/keepScreenDim sin tiempo de espera no se liberaban al terminar el script
* `Corrección` Las rutas de dependencias de módulos, del SDK y de las plantillas de empaquetado se resolvían mal al compilar el proyecto con IntelliJ IDEA/Gradle
* `Mejora` Inicialización diferida de componentes no esenciales para acelerar el inicio
* `Mejora` Al iniciar ya no se muestran automáticamente solicitudes de permisos; si falta el acceso a todos los archivos, aparece un aviso en la página principal con autorización directa
* `Mejora` Adaptación de la aplicación y de las aplicaciones empaquetadas a Android 17 y a dispositivos con páginas de memoria de 16 KB
* `Mejora` Reducción de dependencias, recursos de idioma y recursos de imagen en el paquete de instalación para disminuir su tamaño
* `Mejora` Mejor visualización multilingüe de la interfaz, los mensajes de excepción y los mensajes de error del motor
* `Mejora` La búsqueda de actualizaciones obtiene la información de versiones y paquetes de instalación mediante la API REST de GitHub
* `Mejora` La aplicación incluye el historial de versiones en chino simplificado e inglés; los demás idiomas se obtienen en línea y se almacenan en caché
* `Mejora` Documentación del proyecto sin conexión convertida en complemento (Offline Docs) para instalarla y actualizarla de forma independiente
* `Mejora` Plantilla de empaquetado convertida en complemento (APK Builder Template), con verificación de compatibilidad de la plantilla al empaquetar
* `Mejora` Funciones ML Kit OCR/ML Kit Barcode/Rapid OCR/OpenCV/Image Quantization convertidas en complementos
* `Mejora` Funciones OpenCC/Pinyin/Pinyin4j/MediaInfo convertidas en complementos
* `Mejora` La instalación de APK usa ahora el diálogo de instalación del complemento 3-Setup Installer y recurre al instalador del sistema si el complemento no está disponible; los contenedores de APK divididos como APKS/XAPK requieren el complemento
* `Mejora` Mejoras en la instalación y actualización en línea, la selección de variantes, la ordenación, los ajustes de complementos y el historial de versiones del Centro de complementos, con una carga y actualización de la lista más fluidas
* `Mejora` Los complementos oficiales se activan de forma predeterminada tras instalarse y siguen el color del tema, el modo nocturno y el idioma de AutoJs6
* `Mejora` El Centro de complementos fija temporalmente arriba los complementos recién instalados y los marca como "Recién instalado" o "Error al activar"
* `Mejora` El menú del botón flotante de la pestaña Complementos muestra primero el asistente de instalación y las bibliotecas de complementos, y una pulsación larga en el botón flotante abre el Centro de complementos
* `Mejora` Sincronización del motor Rhino con el proyecto original, con nuevas funciones como new.target y la conversión Base64/Hex de Uint8Array, un inicio de scripts más rápido y mejor compatibilidad
* `Mejora` La desestructuración, la propagación, el encadenamiento opcional, Proxy/Reflect, BigInt y las declaraciones de funciones de bloque del motor Rhino siguen ahora la especificación ECMAScript
* `Mejora` La Promise global es ahora la implementación integrada de Rhino, con los nuevos métodos Promise.any/withResolvers/try, y los rechazos no gestionados se muestran como errores en la consola
* `Mejora` Se eliminan las copias integradas de las clases de compatibilidad com.stardust; los nombres de clase con el prefijo com.stardust se asignan ahora a las implementaciones de AutoJs6 del mismo nombre (consulta Documentación del proyecto > [Entorno de ejecución AutoJs4](https://supermonster003.github.io/AutoJs6-Documentation/#/autojs4Runtime))
* `Mejora` Los registros en archivos utilizan una implementación integrada que conserva las opciones documentadas y los formatos PatternLayout habituales; las demás API de Log4j dejan de estar disponibles
* `Mejora` ocr elige automáticamente los motores instalados en el orden ML Kit/Paddle/Rapid de forma predeterminada, y el motor Paddle admite elegir complementos por idioma (profile) y la opción useCls para clasificar la dirección del texto
* `Mejora` Los módulos pinyin/pinyin4j/opencc admiten diccionarios de pronunciación personalizados, varios sistemas de romanización, conversión por lotes y conversión encadenada
* `Mejora` images.matchTemplate/matchFeatures y métodos relacionados admiten más argumentos, y la búsqueda de colores en varios puntos, la coincidencia de plantillas y la coincidencia de características son más rápidas y precisas
* `Mejora` images.captureScreen actualiza los fotogramas a tiempo cuando la pantalla está estática, e images.requestScreenCapture solo solicita compartir la pantalla completa, para que en Android 14+ las capturas coincidan con las coordenadas de la pantalla
* `Mejora` runtime.loadJar admite cargar archivos JAR mediante el complemento DEX Compiler (experimental, desactivado de forma predeterminada)
* `Mejora` El método KeyCode mejora la compatibilidad de argumentos y permite enviar códigos de tecla con el acceso de Shizuku _[`issue #492`](https://github.com/SuperMonster003/AutoJs6/issues/492)_
* `Mejora` La función shell admite la opción adb para ejecutar comandos mediante Shizuku (compatible con Auto.js Pro)
* `Mejora` El servicio de accesibilidad puede activarse automáticamente mediante Shizuku
* `Mejora` device.getAndroidId admite el argumento useSystemId para obtener el valor del sistema mediante Shizuku/Root en Android 8.0+
* `Mejora` Se restauran los métodos console.rawInput/input para leer texto o evaluar expresiones mediante la barra de entrada de la consola
* `Mejora` Menú de operaciones unificado en la consola flotante para tamaño, hora, colores, fuente y transparencia
* `Mejora` media.playMusic admite reproducción en primer plano, foco de audio y controles en la barra de notificaciones
* `Mejora` Los atributos que no pueden aplicarse en los diseños XML nativos de Android se omiten con una advertencia en la consola en lugar de impedir la carga de todo el diseño
* `Mejora` Colores del tema y diseño de menús unificados en el editor de código, apertura de archivos más rápida, y el botón de ejecución pasa a ser un botón de detención tras ejecutar un script
* `Mejora` Vista previa de archivos y accesos a acciones de complementos unificados en el gestor de archivos, conservando la posición de desplazamiento al actualizar la lista
* `Mejora` El historial de versiones evita instantáneas duplicadas, y al restaurar desde la papelera a una ruta nueva el historial de versiones se traslada con el archivo
* `Mejora` La vista de jerarquía del análisis de diseño admite resúmenes de atributos, resaltado del elemento superior y selección de controles superiores nivel a nivel
* `Mejora` El grupo "Conectar al ordenador" del panel lateral pasa a llamarse "Conexión remota"
* `Mejora` El botón flotante y las ventanas relacionadas siguen el idioma y el modo nocturno de la aplicación
* `Mejora` Los fondos de ventana claro y oscuro de la biblioteca de colores predeterminada se combinan en un único elemento "Color de fondo" con opciones de seguimiento o inversión automáticos, conservando la elección hecha antes de la actualización
* `Mejora` Comprobación de latido y validación de la longitud de los datos en las conexiones de la extensión de VSCode _[`issue #333`](https://github.com/SuperMonster003/AutoJs6/issues/333)_ _[`issue #523`](https://github.com/SuperMonster003/AutoJs6/issues/523)_
* `Mejora` Los archivos guardados desde la extensión de VSCode pueden conservar su estructura de carpetas relativa en el directorio de trabajo _[`vscode-ext issue #37`](https://github.com/SuperMonster003/AutoJs6-VSCode-Extension/issues/37)_
* `Mejora` Nuevos ejemplos de código de 3-Block Compose, voz, flujos de automatización, interacción con la consola y operaciones con libros electrónicos
* `Mejora` Las compilaciones de Gradle buscan dinámicamente versiones compatibles de Kotlin/KSP/AGP/R8, y los datos de compatibilidad de plataformas se trasladan al proyecto AutoJs6-Gradle-Platform-Versions
* `Dependencia` Modularizado Android AXML
* `Dependencia` Modularizado Android ARSC Editor
* `Dependencia` Modularizado APK Signer
* `Dependencia` Modularizado APK Verifier
* `Dependencia` Modularizado ARSCLib versión 1.3.8
* `Dependencia` Modularizado Image Quantization versión 2.17.0
* `Dependencia` Modularizado OpenCV versión 4.8.0
* `Dependencia` Añadido juniversalchardet versión 2.0.4
* `Dependencia` Añadido AndroidX AsyncLayoutInflater versión 1.1.0
* `Dependencia` Añadido AndroidX Test Ext JUnit versión 1.3.0
* `Dependencia` Añadido ZXing Android Embedded versión 4.3.0
* `Dependencia` Añadido Android Hidden API Bypass versión 6.1
* `Dependencia` Añadido NDK versión 28.2.13676358 y CMake versión 3.22.1
* `Dependencia` Reemplazado Desugar JDK Libs versión 2.1.5 por Desugar JDK Libs NIO versión 2.1.5
* `Dependencia` Actualizado Android SDK versión 36 -> 37
* `Dependencia` Actualizado Gradle 9 versión 9.4.0 -> 9.7.1
* `Dependencia` Actualizado AndroidX Lifecycle versión 2.6.2 -> 2.9.4
* `Dependencia` Actualizado AndroidX SavedState versión 1.2.1 -> 1.3.2
* `Dependencia` Actualizado AndroidX Emoji2 versión 1.3.0 -> 1.4.0
* `Dependencia` Actualizado AndroidX Window versión 1.0.0 -> 1.5.0
* `Dependencia` Actualización de Rhino 2.0.0-SNAPSHOT (instantánea del proyecto original 2025/12/22 -> 2026/10/31)
* `Dependencia` Eliminado Android Annotations versión 4.8.0
* `Dependencia` Eliminado Android dx versión 1.14
* `Dependencia` Eliminado AndroidX AppCompat (Legacy) versión 1.0.2
* `Dependencia` Eliminado AndroidX MultiDex versión 2.0.1
* `Dependencia` Eliminado Apache Commons Lang3 versión 3.18.0
* `Dependencia` Eliminado APK Parser (módulo local)
* `Dependencia` Eliminado Commons IO versión 2.8.0
* `Dependencia` Eliminado Flexmark Java HTML to Markdown versión 0.64.8
* `Dependencia` Eliminado GitHub API versión 1.306
* `Dependencia` Eliminado Glide KSP versión 5.0.5
* `Dependencia` Eliminado ICU4J versión 77.1
* `Dependencia` Eliminado Jackson DataBind versión 2.13.4.2
* `Dependencia` Eliminado Jaredrummler Android Device Names versión 2.1.1
* `Dependencia` Eliminado JavaMail for Android (biblioteca local)
* `Dependencia` Eliminado JCIP Annotations versión 1.0
* `Dependencia` Eliminado Jieba Analysis versión 1.0.3-SNAPSHOT (modified)
* `Dependencia` Eliminado JUnit Jupiter versión 5.13.4
* `Dependencia` Eliminado Log4j versión 1.2.17
* `Dependencia` Eliminado Android Logging Log4j versión 1.0.3
* `Dependencia` Eliminado MLKit Barcode Scanning versión 17.3.0
* `Dependencia` Eliminado MLKit Text Recognition Chinese versión 16.0.1
* `Dependencia` Eliminado OpenCC versión 1.2.2
* `Dependencia` Eliminado Pinyin4j versión 2.5.1
* `Dependencia` Eliminado Rapid OCR (biblioteca local)
* `Dependencia` Eliminado Retrofit2 Converter Gson versión 3.0.0
* `Dependencia` Eliminado Retrofit2 Kotlin Coroutines Adapter versión 0.9.2
* `Dependencia` Eliminado Spongy Castle Prov versión 1.58.0.0
* `Dependencia` Eliminado Tiny Sign versión 0.9

# v6.7.0

###### 2026/03/14

* `Nuevo` Funcion Centro de plugins, compatible con operaciones como instalar/desinstalar/actualizar plugins (entrada: boton del cajon de inicio/pestana de inicio)
* `Nuevo` Los accesos directos del lanzador en la pagina de configuracion agregan la opcion "Plugins", para saltar a la pagina del Centro de plugins mediante un acceso directo
* `Nuevo` Funcion Historial de versiones, compatible con ver/restaurar versiones historicas de archivos editables (entrada: boton del cajon de inicio/menu del administrador de archivos/menu del editor de codigo)
* `Nuevo` Menú "Teclado multifunción" > "Ajustes de símbolos" en el editor, con edición de símbolos y creación/importación/exportación por nivel de configuración
* `Nuevo` Funcion Papelera, compatible con ver/restaurar archivos/carpetas eliminados (entrada: boton del cajon de inicio)
* `Nuevo` Plugin Paddle OCR (PP-OCRv5), para reconocimiento optico de caracteres
* `Nuevo` Modulo cvt, para conversion de unidades de datos (consulte Documentacion del proyecto > [Conversion de unidades](https://supermonster003.github.io/AutoJs6-Documentation/#/cvt))
* `Nuevo` Metodo cvt.bytes, para conversion de unidades de datos de bytes (consulte Documentacion del proyecto > [Conversion de unidades](https://supermonster003.github.io/AutoJs6-Documentation/#/cvt))
* `Nuevo` Modulo fmt, para formateo de datos (consulte Documentacion del proyecto > [Formateo](https://supermonster003.github.io/AutoJs6-Documentation/#/fmt))
* `Nuevo` Metodo fmt.bytes, para formateo de datos de bytes (consulte Documentacion del proyecto > [Formateo](https://supermonster003.github.io/AutoJs6-Documentation/#/fmt))
* `Nuevo` Modulo zip, para operaciones de compresion y descompresion de archivos (Ref to [Auto.js Pro](https://g.pro.autojs.org/)) (consulte Documentacion del proyecto > [Zip](https://supermonster003.github.io/AutoJs6-Documentation/#/zip))
* `Nuevo` Modulo mediainfo, para ver informacion detallada de archivos multimedia (consulte Documentacion del proyecto > [Informacion multimedia](https://supermonster003.github.io/AutoJs6-Documentation/#/mediainfo))
* `Nuevo` Metodo s13n.bytes, para estandarizar datos de bytes (consulte Documentacion del proyecto > [Estandarizacion](https://supermonster003.github.io/AutoJs6-Documentation/#/s13n))
* `Nuevo` Metodo app.isDualInstalled, para detectar si una aplicacion dual esta instalada (requiere permisos de Shizuku o Root) _[`issue #450`](https://github.com/SuperMonster003/AutoJs6/issues/450)_
* `Nuevo` Metodo device.getSharedDeviceId, para obtener un ID de dispositivo compartido y unificado entre aplicaciones _[`issue #455`](https://github.com/SuperMonster003/AutoJs6/issues/455)_
* `Nuevo` Metodo device.setPointerLocation y otros metodos de la serie Toggleable, para establecer u obtener la opcion del sistema de ubicacion del puntero _[`issue #381`](https://github.com/SuperMonster003/AutoJs6/issues/381)_
* `Nuevo` El metodo dialogs.build admite parametros de opcion textAllCaps/(positive/negative/neutral)TextAllCaps, para controlar si el texto de los botones se muestra completamente en mayusculas
* `Nuevo` Metodo images.loadAsync, para obtener recursos de imagen de red de forma asincrona _[`issue #327`](https://github.com/SuperMonster003/AutoJs6/issues/327)_
* `Nuevo` Metodo ui.getNavigationBarHeight/propiedad navigationBarHeight (getter), para obtener la altura de la barra de navegacion _[`issue #456`](https://github.com/SuperMonster003/AutoJs6/issues/456)_
* `Nuevo` Método ui.getVisible(Status/Navigation)BarHeight/propiedad visible(Status/Navigation)BarHeight (getter) para obtener la altura visible de las barras de estado o navegación _[`issue #456`](https://github.com/SuperMonster003/AutoJs6/issues/456)_
* `Nuevo` Métodos http.put/del(ete)/head para enviar distintos tipos de solicitudes HTTP
* `Nuevo` Metodos como http.getAsync/postAsync/requestAsync, para enviar solicitudes de red de forma asincrona _[`issue #423`](https://github.com/SuperMonster003/AutoJs6/issues/423)_
* `Nuevo` El objeto body obtenido por los metodos relacionados con solicitudes del modulo http agrega metodos como stream/saveToFile/close _[`issue #452`](https://github.com/SuperMonster003/AutoJs6/issues/452)_
* `Nuevo` Los metodos relacionados con solicitudes del modulo http admiten parametros de opcion de control de cache (cacheBody/bodyCacheThresholdBytes)
* `Nuevo` Los metodos relacionados con solicitudes del modulo http admiten parametros de opcion inseguros (isInsecure/insecure), para ignorar excepciones relacionadas con certificados _[`issue #417`](https://github.com/SuperMonster003/AutoJs6/issues/417)_
* `Nuevo` Los metodos relacionados con solicitudes del modulo http admiten la opcion options.client, para configurar OkHttpClient.Builder (como followRedirects, etc.) _[`issue #454`](https://github.com/SuperMonster003/AutoJs6/issues/454)_
* `Nuevo` Propiedad auto.state (getter) y propiedad shizuku.state (getter), para obtener el estado del servicio de accesibilidad y del servicio Shizuku
* `Nuevo` Metodo UiObject#isShifted, para detectar cambios de posicion de controles _[`issue #469`](https://github.com/SuperMonster003/AutoJs6/issues/469)_
* `Nuevo` Metodo UiObject#snapshot, para capturar el estado actual de un control _[`issue #469`](https://github.com/SuperMonster003/AutoJs6/issues/469)_
* `Nuevo` Los selectores de la serie equivalente (UiSelector#id/text/...) y de la serie contiene (UiSelector#xxxContains) admiten parametros de expresion regular
* `Nuevo` Los parametros de expresion regular de los selectores admiten banderas (i, m, s, u)
* `Nuevo` Metodos runtime.(set/is)JavaPrimitiveWrap, para establecer u obtener la estrategia de envoltura de tipos primitivos de Java _[`issue #435`](https://github.com/SuperMonster003/AutoJs6/issues/435)_
* `Nuevo` Métodos autojs.restart/exit para reiniciar o salir de AutoJs6 y ejecutar un script indicado tras reiniciar _[`issue #460`](https://github.com/SuperMonster003/AutoJs6/issues/460)_
* `Nuevo` Metodo engines.myEngine().getStartTime(), para obtener la marca de tiempo de inicio del motor de scripts _[`issue #449`](https://github.com/SuperMonster003/AutoJs6/issues/449)_
* `Nuevo` Metodo global crash, para probar la pagina de informe de fallos
* `Nuevo` Metodo global structuredClone, para copia profunda de objetos JavaScript (consulte [MDN](https://developer.mozilla.org/zh-CN/docs/Web/API/Window/structuredClone))
* `Nuevo` Las expresiones regulares admiten sintaxis de lookbehind _[`issue #464`](https://github.com/SuperMonster003/AutoJs6/issues/464)_
* `Nuevo` El administrador de archivos agrega elementos de menu "Mover a" y "Copiar a", con soporte para abortar operaciones y mostrar estado de progreso
* `Nuevo` El cajon de inicio agrega la herramienta "Ubicacion del puntero"
* `Nuevo` El cajon de inicio agrega el interruptor "Acceso a todos los archivos"
* `Nuevo` Interruptor "Mostrar interfaz desde segundo plano" en el panel lateral (para dispositivos Xiaomi/Vivo)
* `Nuevo` La pagina de configuracion agrega la opcion "Envoltura de tipos primitivos de Java" _[`issue #435`](https://github.com/SuperMonster003/AutoJs6/issues/435)_
* `Nuevo` La pagina de configuracion agrega la opcion "Motor de programacion de tareas", con soporte para AlarmManager/WorkManager/JobScheduler _[`issue #457`](https://github.com/SuperMonster003/AutoJs6/issues/457)_ _[`issue #434`](https://github.com/SuperMonster003/AutoJs6/issues/434)_ _[`issue #449`](https://github.com/SuperMonster003/AutoJs6/issues/449)_ _[`issue #388`](https://github.com/SuperMonster003/AutoJs6/issues/388)_ _[`issue #378`](https://github.com/SuperMonster003/AutoJs6/issues/378)_ _[`issue #163`](https://github.com/SuperMonster003/AutoJs6/issues/163)_ _[`issue #53`](https://github.com/SuperMonster003/AutoJs6/issues/53)_ _[`issue #21`](https://github.com/SuperMonster003/AutoJs6/issues/21)_
* `Nuevo` La pagina de configuracion agrega la opcion "Icono del lanzador de aplicaciones", con soporte para iconos adaptativos/iconos con fondo transparente _[`issue #405`](https://github.com/SuperMonster003/AutoJs6/issues/405)_
* `Nuevo` Opción "Estrategia de reinicio" en los ajustes para configurar si el botón del panel lateral utiliza reinicio rápido
* `Nuevo` La pagina de configuracion agrega la opcion "Retraso en la solicitud de permiso de captura de pantalla", para evitar que la ventana de solicitud de permiso bloquee la pantalla
* `Nuevo` Las aplicaciones empaquetadas admiten inicio automatico al arrancar y agregan un interruptor en la pagina de configuracion
* `Nuevo` Las aplicaciones empaquetadas admiten accesos directos de aplicacion (pagina de registros/pagina de configuracion)
* `Nuevo` La pagina de configuracion de empaquetado agrega botones de deshacer/rehacer/guardar
* `Nuevo` La configuración de aplicaciones empaquetadas admite creación/modificación/eliminación/importación/exportación de perfiles _[`issue #483`](https://github.com/SuperMonster003/AutoJs6/issues/483)_
* `Nuevo` Herramienta Scrapers (run-scrapers.mjs) para actualizar automáticamente datos de construcción Gradle y datos comunes y plantillas README
* `Nuevo` Herramienta Gradle Wrapper switcher (gradle-wrapper-switcher), para cambiar la version principal local de Gradle (como Gradle 8.x y Gradle 9.x)
* `Corrección` Error en la restriccion de cantidad y tipos de parametros del metodo notice _[`issue #462`](https://github.com/SuperMonster003/AutoJs6/issues/462)_
* `Corrección` Problema por el que la propiedad ui.R (getter) no podia usarse correctamente
* `Corrección` Problema por el que las excepciones generadas en parametros de callback del metodo ui.post podian fallar en silencio
* `Corrección` Problema por el que metodos globales como isJavaClass/isJavaPackage eran invalidos
* `Corrección` Problema por el que el parametro timeout del metodo timers.keepAlive no funcionaba
* `Corrección` Problema por el que los metodos floaty.window/rawWindow no podian aceptar parametros de tipo cadena _[`issue #467`](https://github.com/SuperMonster003/AutoJs6/issues/467)_
* `Corrección` Problema por el que floaty.rawWindow mostraba algunos controles de forma anomala debido a que se pasaba un contexto incorrecto
* `Corrección` Problema por el que el metodo util.isString no era valido
* `Corrección` Problema por el que util.class[Name]/getClass[Name] podia devolver resultados incorrectos
* `Corrección` Problema por el que util.java.array no podia usar correctamente parametros de tipo como Boolean
* `Corrección` Problema por el que el objeto devuelto por threads.disposable() podia ser encapsulado inesperadamente al acceder a datos _[`issue #435`](https://github.com/SuperMonster003/AutoJs6/issues/435)_
* `Corrección` Problema por el que, al llamar varias veces al metodo console.build, las opciones de estilo de la ventana flotante de registros no se restablecian correctamente
* `Corrección` Problema por el que las opciones (title/content)BackgroundColor del metodo console.build sobrescribian opciones de transparencia o tintado _[`issue #458`](https://github.com/SuperMonster003/AutoJs6/issues/458)_
* `Corrección` En modo servidor, recrear la Activity al girar la pantalla o cambiar el idioma impedía mostrar registros en la consola VSCode _[`issue #385`](https://github.com/SuperMonster003/AutoJs6/issues/385)_
* `Corrección` Problema por el que metodos como console/toast podian perder ceros finales al mostrar Java Double
* `Corrección` Problema por el que no era posible usar metodos como console/toast para mostrar el tipo de datos BigInt
* `Corrección` toast podía causar fugas de memoria al mantener una referencia fuerte a Toast
* `Corrección` Problema por el que algunos objetos globales podian perder propiedades y metodos del prototipo de JavaScript
* `Corrección` Problema por el que el objeto this podia apuntar incorrectamente al usar expresiones JavaScript como valores de atributos en sintaxis XML
* `Corrección` Problema por el que el parametro de opcion linkify del metodo dialogs.build no funcionaba
* `Corrección` Problema por el que el metodo dialogs.build podia dañar los datos originales del parametro objeto
* `Corrección` Calculo incorrecto de la tasa de fotogramas interna del metodo setMaxFps del control de elemento canvas
* `Corrección` Calculo incorrecto del ancho al concatenar verticalmente con el metodo images.concat
* `Corrección` Problema por el que cancelar la autorizacion del metodo images.requestScreenCapture podia provocar un fallo de la aplicacion
* `Corrección` Problema por el que las capturas obtenidas por el metodo images.captureScreen podian tener orientacion incorrecta o relleno de bordes negros _[`issue #337`](https://github.com/SuperMonster003/AutoJs6/issues/337)_
* `Corrección` Problema por el que el valor 1 se interpretaba erroneamente como porcentaje al usar parametros de region en algunos metodos de images
* `Corrección` Problema por el que la funcion de la marca oneShot fallaba cuando ocurrian excepciones en algunos metodos relacionados con images _[`issue #372`](https://github.com/SuperMonster003/AutoJs6/issues/372)_
* `Corrección` Algunos métodos images podían provocar fugas de memoria _[`issue #372`](https://github.com/SuperMonster003/AutoJs6/issues/372)_
* `Corrección` Problema por el que images.save y el metodo ImageWrapper#saveTo no podian escribir correctamente archivos cuando la ruta proporcionada no existia
* `Corrección` Problema por el que el metodo ImageWrapper#recycle no reciclaba correctamente recursos de imagen
* `Corrección` Problema por el que algunos metodos sobrecargados de ocr podian no funcionar correctamente
* `Corrección` Problema por el que los resultados obtenidos por el metodo ocr.detect podian no coincidir con ocr.mode _[`issue #468`](https://github.com/SuperMonster003/AutoJs6/issues/468)_
* `Corrección` ML Kit OCR no se inicializaba correctamente en algunos dispositivos (corrección tentativa) _[`issue #8`](https://github.com/SuperMonster003/AutoJs6/issues/8#issuecomment-3117061768)_
* `Corrección` Problema por el que los eventos del servicio de accesibilidad registrados con auto.registerEvent podian ser eliminados por error por otros scripts _[`issue #466`](https://github.com/SuperMonster003/AutoJs6/issues/466)_ _[`issue #343`](https://github.com/SuperMonster003/AutoJs6/issues/343#issuecomment-3263953918)_
* `Corrección` Problema por el que el metodo UiObject#child podia lanzar ArrayIndexOutOfBoundsException en Android 10 _[`issue #416`](https://github.com/SuperMonster003/AutoJs6/issues/416)_
* `Corrección` El contexto Rhino podía ser inconsistente al llamar a métodos de módulos integrados
* `Corrección` Problema por el que, tras crear muchas ventanas flotantes en un script, podian quedar ventanas residuales al salir del script
* `Corrección` Problema por el que los parametros de configuracion de project.json no se analizaban correctamente al ejecutar un proyecto
* `Corrección` Problema por el que el parametro excludedDirs de project.json podia hacer fallar el analisis del archivo de configuracion al empaquetar un proyecto _[`issue #428`](https://github.com/SuperMonster003/AutoJs6/issues/428)_
* `Corrección` Problema por el que las aplicaciones empaquetadas no podian usar correctamente las funciones Paddle OCR y Rapid OCR
* `Corrección` Problema por el que el valor de la clave key en el archivo de configuracion project.json de aplicaciones empaquetadas podia modificarse inesperadamente
* `Corrección` Problema por el que al desplazarse por la lista de "Permisos requeridos" en la pagina de configuracion de empaquetado podia parpadear el icono de las casillas
* `Corrección` Problema por el que la funcion de empaquetado podia no funcionar correctamente en Android 7.x
* `Corrección` Problema por el que los nombres originales de las claves podian modificarse al guardar el archivo de configuracion de un proyecto de script
* `Corrección` Problema por el que numeros grandes en version de compilacion o tiempo de compilacion dentro del archivo de configuracion del proyecto de script podian provocar un fallo de la aplicacion
* `Corrección` Problema por el que obtener o reconstruir ImageReader con frecuencia podia provocar un fallo de la aplicacion al no haber fotogramas disponibles temporalmente en el buffer
* `Corrección` Problema por el que el observador de eventos de entrada InputEventObserver podia causar una ralentizacion evidente al iniciar la aplicacion
* `Corrección` Problema por el que el proceso de servicio de usuario Shizuku no terminaba correctamente y se acumulaban procesos _[`issue #474`](https://github.com/SuperMonster003/AutoJs6/issues/474)_
* `Corrección` Problema por el que, en la pagina de historial de versiones, algunos sistemas mostraban datos estadisticos incompletos debido a diferencias de fuente
* `Corrección` Problema por el que, en algunos dispositivos, los botones funcionales del administrador de archivos no activaban correctamente los eventos de clic (correccion tentativa) _[`issue #465`](https://github.com/SuperMonster003/AutoJs6/issues/465)_
* `Corrección` Problema por el que la aplicacion podia fallar al pulsar el boton atras o cambiar de pestana despues de mostrar resultados de busqueda del administrador de archivos
* `Corrección` Problema por el que la interfaz no se actualizaba automaticamente tras eliminar carpetas de proyecto en el administrador de archivos
* `Corrección` Problema por el que las lineas en blanco del editor de codigo mostraban caracteres de cuadro en algunos dispositivos (correccion tentativa)
* `Corrección` Problema por el que el teclado virtual podia tapar el contenido de texto en el editor de codigo
* `Corrección` Problema por el que el editor de codigo seguia permitiendo editar contenido en modo de solo lectura
* `Corrección` Problema por el que tocar el area del titulo o algunos elementos del menu en modo de solo lectura hacia fallar la aplicacion en el editor de codigo
* `Corrección` Problema por el que cargar archivos grandes en el editor de codigo podia provocar un fallo de la aplicacion (correccion tentativa)
* `Corrección` Inicializacion anomala del estado de los botones funcionales cuando el editor de codigo abria automaticamente un archivo nuevo
* `Corrección` Problema por el que poner la aplicacion en segundo plano mientras se editaba un archivo en el editor de codigo podia provocar un fallo
* `Corrección` Problema por el que, en Android 15+, al pulsar el boton fx en el editor de codigo no se mostraba el panel rapido de funciones de modulo (correccion tentativa)
* `Corrección` Problema por el que ErrorDialogActivity podia no iniciarse correctamente o desaparecer automaticamente en poco tiempo _[`issue #479`](https://github.com/SuperMonster003/AutoJs6/issues/479)_ _[`issue #471`](https://github.com/SuperMonster003/AutoJs6/issues/471)_ _[`issue #414`](https://github.com/SuperMonster003/AutoJs6/issues/414)_ _[`issue #340`](https://github.com/SuperMonster003/AutoJs6/issues/340#issuecomment-2973485826)_
* `Corrección` Tipos de parametros aceptados incorrectos en el constructor Canvas _[`issue #402`](https://github.com/SuperMonster003/AutoJs6/issues/402)_
* `Corrección` Problema por el que la funcion de copiar informacion detallada no funcionaba en la pagina de informe de fallos
* `Corrección` Problema por el que la logica personalizada de retroceso dejaba de funcionar en Android 16+, causando un comportamiento anomalo del boton atras
* `Corrección` Problema por el que la aplicacion podia fallar cuando los elementos de la lista del panel de tareas cambiaban con frecuencia
* `Corrección` Problema por el que el color del primer plano de la barra de navegacion podia comportarse de forma anomala con el modo nocturno al usar navegacion gestual de "tres botones"
* `Corrección` Problema por el que el cuadro de dialogo de informacion de tipo de archivo APK podia no obtener el nombre de la aplicacion ni la informacion del SDK
* `Corrección` Problema por el que, en modo cliente, al desconectar y volver a conectar en poco tiempo tras una conexion, aparecia un tiempo de espera de handshake y resultaba dificil reconectar
* `Corrección` Problema por el que, en modo cliente, operaciones como rotar la pantalla o cambiar el idioma, que recreaban la Activity, hacian que AutoJs6 reconstruyera siempre la conexion
* `Corrección` Problema por el que, al conectarse al plugin de VSCode de varias formas al mismo tiempo, la cantidad de registros impresos podia multiplicarse
* `Corrección` Problema por el que la generacion de codigo en la pagina de analisis de diseño podia fallar con controles de coleccion (correccion tentativa) _[`issue #328`](https://github.com/SuperMonster003/AutoJs6/issues/328)_
* `Corrección` Problema por el que el interruptor "Usar la tecla 'Bajar volumen' para controlar la grabacion" no funcionaba en la pagina de configuracion _[`issue #480`](https://github.com/SuperMonster003/AutoJs6/issues/480)_
* `Corrección` Problema por el que el interruptor "Mostrar sobre otras aplicaciones" en dispositivos Xiaomi podia abrir una pagina de configuracion incorrecta
* `Corrección` Las coordenadas del código generado al grabar scripts podían no coincidir con los píxeles reales de la pantalla _[`issue #480`](https://github.com/SuperMonster003/AutoJs6/issues/480)_
* `Corrección` Problema por el que la primera accion en los archivos de codigo generados por grabacion de scripts (como tocar o deslizar) siempre era ignorada
* `Corrección` Problema por el que operar archivos en segundo plano desde el dialogo flotante "Ejecutar script" podia provocar un fallo de la aplicacion
* `Corrección` Problema por el que el estado del boton flotante podia restablecerse al volver a entrar en la pagina principal tras finalizar el ciclo de vida de la Activity principal
* `Corrección` Problema por el que, despues de cancelar el proceso de descarga de actualizaciones, los paquetes de red seguian descargandose en segundo plano (correccion tentativa)
* `Corrección` Problema por el que la tarea Rebuild Project no podia completarse correctamente cuando se habilitaba la opcion isCleanup[Paddle/Rapid]Ocr en las herramientas de compilacion
* `Mejora` Funciones relacionadas con Paddle OCR (PP-OCRv3) modularizado _[`issue #334`](https://github.com/SuperMonster003/AutoJs6/issues/334)_ _[`issue #331`](https://github.com/SuperMonster003/AutoJs6/issues/331)_ _[`issue #325`](https://github.com/SuperMonster003/AutoJs6/issues/325)_
* `Mejora` Mejora de compatibilidad del metodo runtime.loadJar (by [LYS86](https://github.com/LYS86)) _[`pr #475`](https://github.com/SuperMonster003/AutoJs6/pull/475)_
* `Mejora` Mejora de cierta compatibilidad del metodo ui.getStatusBarHeight/propiedad statusBarHeight (getter)
* `Mejora` Metodos como console.log admiten mostrar informacion detallada al imprimir objetos globales (images, app, ocr, etc.)
* `Mejora` Los métodos de consola omiten parte de los datos gigantes según los límites para reducir el tiempo de impresión
* `Mejora` El valor inicial de la cuenta atrás de la consola flotante aumenta de 6 a 9 segundos
* `Mejora` La implementación de la consola flotante utiliza procesamiento sin bloqueos y colas para mejorar la eficiencia y el éxito de la configuración
* `Mejora` Las API de color de fondo de la consola flotante (transparencia/tinte/color base) se ajustan mejor a las pautas Android _[`issue #458`](https://github.com/SuperMonster003/AutoJs6/issues/458)_
* `Mejora` El metodo dialogs.build admite parametros de opcion nativos de MaterialDialog.Builder
* `Mejora` El metodo dialogs.build admite coincidencia flexible de cadenas para los parametros de opcion animation/linkify
* `Mejora` Mejoradas la estabilidad y coherencia de las propiedades device.rotation/orientation/width/height al obtener orientación y dimensiones de pantalla
* `Mejora` Mejora de eficiencia de ejecucion y compatibilidad de metodos como app.launchDual/startDualActivity
* `Mejora` android.graphics.Paint#setColor admite analizar correctamente parametros de color como ColorInt/ColorHex/ColorName
* `Mejora` Los mensajes de excepcion de tipos de argumentos en metodos relacionados con modulos integrados agregan informacion resumida de tipos
* `Mejora` Los módulos integrados (dayjs/cheerio/i18n) utilizan carga diferida global en lugar de ejecución como scripts
* `Mejora` Se optimiza el momento de cierre del menu al tocar elementos tras expandir el boton flotante del administrador de archivos
* `Mejora` El administrador de archivos/panel de tareas admite mostrar informacion estadistica de cantidad de archivos/tareas
* `Mejora` Cuando falla el guardado en el editor de codigo, se guarda automaticamente como borrador y admite guardar como archivo nuevo
* `Mejora` Mejora de cierta fluidez al cargar archivos grandes en el editor de codigo
* `Mejora` La funcion "Buscar/Reemplazar" del editor de codigo admite persistencia de estado y visualizacion en tiempo real del recuento de resultados
* `Mejora` Cuando el editor de codigo solicita guardar, se asegura de guardar correctamente antes de salir para reducir la tasa de fallos de guardado
* `Mejora` El estado del boton Guardar del editor de codigo coincide mejor con la logica subjetiva del usuario
* `Mejora` El editor de codigo admite pulsacion larga en teclas como "-", "=", "(", "[", "{", "<"
* `Mejora` El cuadro de dialogo del proceso de empaquetado agrega un boton "Abortar"
* `Mejora` Se mejora la forma de visualizacion del cuadro de dialogo del proceso de empaquetado y se agregan estadisticas de tiempo consumido
* `Mejora` Al instalar aplicaciones empaquetadas con una nueva configuracion, se sobrescriben las configuraciones relacionadas de la aplicacion antigua
* `Mejora` La pagina de configuracion de empaquetado marca por defecto los permisos necesarios (WAKE_LOCK/INTERNET/WRITE_EXTERNAL_STORAGE/...) _[`issue #397`](https://github.com/SuperMonster003/AutoJs6/issues/397)_
* `Mejora` La pagina de configuracion de empaquetado admite lectura y configuracion de mas opciones (mostrar registros al iniciar/mostrar pantalla de inicio al iniciar/texto del lema de la pantalla de inicio/...)
* `Mejora` La pagina de configuracion de aplicaciones empaquetadas agrega un interruptor de servicio en primer plano _[`issue #406`](https://github.com/SuperMonster003/AutoJs6/issues/406)_
* `Mejora` Al guardar el archivo de configuracion del proyecto de script se agrega deteccion de conflictos de nombres de claves para evitar ambigüedad
* `Mejora` La pagina de informe de fallos admite pellizcar con dos dedos para ajustar el tamaño de fuente y agrega botones de funciones comunes
* `Mejora` Los iconos del lanzador de aplicaciones admiten caracteristicas de iconos adaptativos _[`issue #405`](https://github.com/SuperMonster003/AutoJs6/issues/405)_
* `Mejora` Cuando el motor Rhino falla al analizar firmas genericas, retrocede a tipos reflejados sin procesar para mejorar la disponibilidad de metodos reflectivos en versiones bajas de Android
* `Mejora` Los elementos de tipo interruptor en el cajon de inicio agregan separadores, admiten tocar el area del titulo para mostrar un cuadro de dialogo de detalles y, cuando corresponde, acceso rapido a ajustes del sistema
* `Mejora` Al iniciar o reiniciar AutoJs6, se puede tocar el area del titulo de "Modo cliente" en el cajon de inicio para abortar un intento de conexion en curso
* `Mejora` El modo cliente admite establecer conexion usando direcciones IPv6 y nombres de dominio
* `Mejora` El modo cliente admite avisos de deteccion para direcciones IPv4 de uso especial (loopback/broadcast/multicast/reservada/...)
* `Mejora` El modo cliente admite mostrar y gestionar el estado de la conexion (corregir direccion/abortar conexion)
* `Mejora` El modo servidor admite mostrar la cantidad de clientes conectados
* `Mejora` La lectura del permiso de notificaciones admite un mecanismo de reconexion automatica ([requestRebind](https://developer.android.com/reference/android/service/notification/NotificationListenerService#requestRebind(android.content.ComponentName))) para mejorar la estabilidad de funciones relacionadas con escucha de notificaciones
* `Mejora` El boton flotante mejora la seguridad al iniciar Activity desde segundo plano para evitar fallos de la aplicacion
* `Mejora` El cuadro de dialogo "Mas" del boton flotante usa carga asincrona de datos para mejorar la fluidez de visualizacion
* `Mejora` El cuadro de dialogo "Ejecutar script" del boton flotante agrega el elemento de menu "Inicio"
* `Mejora` El cuadro de dialogo "Ejecutar script" del boton flotante admite minimizacion y restauracion de estado, y hace el mayor esfuerzo por mantener la ventana residente o restaurarla automaticamente
* `Mejora` Se admite usar permisos de Shizuku para grabar scripts y reproducir grabaciones (la fluidez de reproduccion puede verse algo afectada) _[`issue #320`](https://github.com/SuperMonster003/AutoJs6/issues/320)_
* `Mejora` La pagina de configuracion de color de tema usa un metodo de posicionamiento rapido para localizar colores de tema y mejorar la eficiencia
* `Mejora` Se reemplaza [LocalBroadcastManager](https://developer.android.com/jetpack/androidx/releases/localbroadcastmanager), ya obsoleto, por [LiveData](https://developer.android.com/topic/libraries/architecture/livedata) y [SharedFlow](https://developer.android.com/kotlin/flow/stateflow-and-sharedflow)
* `Mejora` Los scripts de compilacion Gradle mejoran la eficiencia de extraccion de archivos en formato 7z
* `Mejora` Los scripts de compilacion Gradle admiten obtener la version detallada del IDE Android Studio (por ejemplo, "2025.1.4.7")
* `Mejora` Los scripts de compilacion Gradle admiten generar automaticamente los datos requeridos por la clase VersionCodesList para reducir la latencia de inicio de scripts
* `Mejora` Uso de [Version Catalogs](https://developer.android.com/build/migrate-to-catalogs) para gestionar centralizadamente versiones de dependencias y plugins de Gradle
* `Mejora` Scripts de compilacion Gradle modularizados, migrando la logica compartida a build-logic y abstraida como plugins de convencion
* `Mejora` Uso de plugins de convencion de Gradle para simplificar la logica de carga de bibliotecas AAR locales
* `Mejora` Se elimina la opcion de Gradle "android.enableJetifier=true" para adaptarse a Gradle 9
* `Mejora` Uso de [Toolchain](https://docs.gradle.org/current/userguide/toolchains.html) en lugar de sourceCompatibility/targetCompatibility para reducir diferencias del entorno de compilacion
* `Dependencia` Expandable Layout modularizado version 1.6.0
* `Dependencia` Expandable RecyclerView modularizado version 3.0.0-RC1
* `Dependencia` Modularizado RecyclerView Flexible Divider versión 1.4.0
* `Dependencia` Root Shell localizado version 1.6
* `Dependencia` Se agrega AndroidX Activity (KTX) version 1.12.2
* `Dependencia` Se agrega AndroidX Core (KTX) version 1.15.0
* `Dependencia` Se agrega AndroidX Work Runtime version 2.11.0
* `Dependencia` Se agrega AndroidX Interpolator version 1.0.0
* `Dependencia` Se agrega Room RxJava2 version 2.8.1
* `Dependencia` Actualizacion de Android SDK version 35 -> 36
* `Dependencia` Actualizacion de Gradle 8 version 8.14 -> 8.14.4
* `Dependencia` Actualizacion de Gradle 9 version 8.14 -> 9.4.0
* `Dependencia` Actualizacion de Rhino version 1.8.1-SNAPSHOT -> 2.0.0-SNAPSHOT
* `Dependencia` Actualizacion de Desugar JDK Libs version 2.0.4 -> 2.1.5
* `Dependencia` Actualizacion de Android Material version 1.12.0 -> 1.13.0
* `Dependencia` Actualizacion de AndroidX AppCompat version 1.7.0 -> 1.7.1
* `Dependencia` Actualizacion de AndroidX Room version 2.7.1 -> 2.7.2
* `Dependencia` Actualizacion de AndroidX WebKit version 1.13.0 -> 1.14.0
* `Dependencia` Actualizacion de Material Progressbar version 1.4.2 -> 1.6.1
* `Dependencia` Actualizado Apache Commons Lang3 versión 3.16.0 -> 3.18.0
* `Dependencia` Actualizacion de Retrofit2 Retrofit version 2.11.0 -> 2.12.0
* `Dependencia` Actualizacion de Retrofit2 Converter Gson version 2.11.0 -> 2.12.0
* `Dependencia` Actualizacion de Retrofit2 RxJava2 version 2.11.0 -> 2.12.0
* `Dependencia` Actualizacion de Joda Time version 2.12.7 -> 2.14.0
* `Dependencia` Actualizacion de Gson version 2.11.0 -> 2.13.1
* `Dependencia` Actualizacion de ARSCLib version 1.3.1 -> 1.3.5
* `Dependencia` Actualizacion de Jsoup version 1.19.1 -> 1.20.1
* `Dependencia` Actualizado JUnit Jupiter versión 5.10.3 -> 5.13.0
* `Dependencia` Actualizacion de OpenCC version 1.2.0 -> 1.2.2
* `Dependencia` Se elimina Android Support Annotation v7 version 28.0.0
* `Dependencia` Se elimina Android Support AppCompat v7 version 28.0.0
* `Dependencia` Se elimina Android Support RecyclerView v7 version 28.0.0

# v6.6.4

###### 2025/05/31

* `Sugerencia` Cambio de API: ui.(status/navigation)BarAppearanceLight[By] -> ui.(status/navigation)BarIconLight[By]
* `Nuevo` Métodos util.dpToPx/spToPx/pxToDp/pxToSp para conversión de unidades de píxeles
* `Corrección` Subtítulos que pueden mostrarse incompletos al rotar la pantalla a orientación horizontal
* `Corrección` Parte del contenido de algunas páginas oculto por la barra de navegación lateral al rotar la pantalla a horizontal
* `Corrección` Área de coloreado de fondo de la barra de estado incompleta en algunas páginas bajo Android 15 _[`issue #398`](https://github.com/SuperMonster003/AutoJs6/issues/398)_
* `Corrección` El editor de código podría escribir archivos con una codificación de confianza insuficiente causando errores de decodificación (arreglo tentativa)
* `Mejora` Mejorada la adaptación del diseño de Acerca de la aplicación y el desarrollador, eliminando categorías innecesarias
* `Mejora` La sección de compilación de README.md incluye cómo localizar la página de ajustes _[`issue #404`](https://github.com/SuperMonster003/AutoJs6/issues/404)_
* `Dependencia` Añadido AndroidX ConstraintLayout versión 2.2.1

# v6.6.3

###### 2025/05/27

* `Nuevo` Historial de versiones para consultar registros multilingües y estadísticas
* `Nuevo` Método timers.keepAlive (ahora global) para mantener activo el script
* `Nuevo` Métodos de escucha de eventos como engines.on('start/stop/error', callback) para eventos globales del motor
* `Nuevo` Método images.detectMultiColors para verificación de colores multipunto _[`issue #374`](https://github.com/SuperMonster003/AutoJs6/issues/374)_
* `Nuevo` Métodos images.matchFeatures/detectAndComputeFeatures: búsqueda de imágenes a resolución completa (Ref a [Auto.js Pro](https://g.pro.autojs.org/)) _[`issue #366`](https://github.com/SuperMonster003/AutoJs6/issues/366)_
* `Nuevo` Método images.compressToBytes para comprimir una imagen y generar un arreglo de bytes
* `Nuevo` Método images.downsample para reducir la resolución y devolver un nuevo objeto ImageWrapper
* `Nuevo` Método ui.keepScreenOn para mantener la pantalla encendida cuando la página UI está en foco
* `Nuevo` Propiedad ui.root (getter) para obtener el nodo "contenedor raíz del contenido de la ventana" del layout UI
* `Nuevo` El elemento webview admite diseños web basados en JsBridge (Ref to [Auto.js Pro](https://g.pro.autojs.org/)) (consulta: Ejemplos > Diseño > HTML interactivo/Vue2 + Vant (SFC)) _[`issue #281`](https://github.com/SuperMonster003/AutoJs6/issues/281)_
* `Nuevo` El inspector de diseño permite ocultar controles (por [TonyJiangWJ](https://github.com/TonyJiangWJ)) _[`pr #371`](https://github.com/SuperMonster003/AutoJs6/pull/371)_ _[`issue #355`](https://github.com/SuperMonster003/AutoJs6/issues/355)_
* `Corrección` El contenido de la documentación en línea en la pestaña Documentos y la actividad Documentos podía quedar cubierto por la barra de navegación del sistema
* `Corrección` En algunas páginas, al pulsar botones de la Toolbar se podía activar por error el evento de clic en el título
* `Corrección` En algunos dispositivos, las líneas en blanco del editor de código mostraban cuadros; corrección provisional
* `Corrección` El cuadro de diálogo del selector de colores en los ajustes de color de tema podía apilarse infinitamente
* `Corrección` El color de fondo de la barra de estado en algunas páginas de Android 15 no seguía el color de tema de forma dinámica
* `Corrección` La tecla de subir volumen no detenía todos los scripts cuando el servicio de accesibilidad estaba desactivado
* `Corrección` Superposición del teclado IME al editar contenido de difusión personalizado en la página de tareas programadas
* `Corrección` Los controles dentro de elementos webview no podían activar correctamente el teclado en pantalla
* `Corrección` El diálogo de información de APK podía no obtener el nombre de la app ni la información del SDK
* `Corrección` El ejemplo del administrador de archivos podía no cargar automáticamente el contenido de subcarpetas al acceder a un directorio de proyecto
* `Corrección` El contenido superior en modo UI de Android 15 quedaba cubierto por la barra de estado
* `Corrección` El módulo dialogs no podía usar la propiedad customView _[`issue #364`](https://github.com/SuperMonster003/AutoJs6/issues/364)_
* `Corrección` El parámetro de expresión de dialogs.input podía no devolver el resultado de ejecución
* `Corrección` El uso de JavaAdapter provocaba desbordamiento de pila de ClassLoader _[`issue #376`](https://github.com/SuperMonster003/AutoJs6/issues/376)_
* `Corrección` console.setContentTextColor hacía perder el color de texto por defecto _[`issue #346`](https://github.com/SuperMonster003/AutoJs6/issues/346)_
* `Corrección` console.setContentBackgroundColor no aceptaba nombres de color _[`issue #384`](https://github.com/SuperMonster003/AutoJs6/issues/384)_
* `Corrección` images.compress ahora ajusta la calidad de codificación en lugar de reducir píxeles
* `Corrección` El método images.resize no funcionaba correctamente
* `Corrección` engines.all podía lanzar ConcurrentModificationException _[`issue #394`](https://github.com/SuperMonster003/AutoJs6/issues/394)_
* `Corrección` Formato de fecha incorrecto en algunos idiomas de README.md
* `Corrección` La compilación Gradle podía fallar por longitud inválida de archivo de biblioteca _[`issue #389`](https://github.com/SuperMonster003/AutoJs6/issues/389)_
* `Mejora` Añadidos separadores degradados en el menú del inspector de diseño para agrupar funciones
* `Mejora` project.json admite la opción permissions para proyectos de scripts (por [wirsnow](https://github.com/wirsnow)) _[`pr #391`](https://github.com/SuperMonster003/AutoJs6/pull/391)_ _[`issue #362`](https://github.com/SuperMonster003/AutoJs6/issues/362)_
* `Mejora` Al empaquetar un solo archivo se leen y seleccionan automáticamente los permisos declarados por la app instalada _[`issue #362`](https://github.com/SuperMonster003/AutoJs6/issues/362)_
* `Mejora` Ampliado el soporte de adaptación del color de tema y más tipos de controles
* `Mejora` Adaptabilidad de la anchura del cajón en la pantalla principal para modo horizontal o pantallas ultra-anchas
* `Mejora` Nuevos diseños horizontal y de pantalla pequeña para las páginas Acerca de la app y Desarrollador
* `Mejora` Las páginas de ajustes ofrecen la opción "Usar valor predeterminado" en los diálogos
* `Mejora` El botón flotante del administrador de archivos se oculta automáticamente al pulsar fuera
* `Mejora` La carga asíncrona mejora la fluidez de la lista en el administrador de archivos
* `Mejora` El formateador de código admite operadores `??`, `?.`, `??=`
* `Mejora` El editor permite leer y escribir archivos GB18030, UTF-16 (LE/BE), Shift_JIS y otras codificaciones
* `Mejora` El editor de código ahora muestra información detallada del archivo (ruta/codificación/salto de línea/total de bytes y caracteres, etc.) _[`issue #395`](https://github.com/SuperMonster003/AutoJs6/issues/395)_
* `Mejora` Se añaden mensajes de error para acciones de intent (editar / ver / instalar / enviar / reproducir, etc.)
* `Mejora` El atributo url de webview admite rutas relativas
* `Mejora` El parámetro ruta de ImageWrapper#saveTo admite rutas relativas
* `Mejora` images.save permite comprimir archivos PNG al usar el parámetro quality _[`issue #367`](https://github.com/SuperMonster003/AutoJs6/issues/367)_
* `Mejora` Se permite limpiar registros de actualizaciones ignoradas y direcciones de conexión en modo cliente
* `Mejora` La información de actualización de versión se muestra en varios idiomas según el idioma actual
* `Mejora` Mejorado el contenido y formato de los mensajes de excepción de scripts en la consola
* `Mejora` El código de ejemplo puede restablecer carpetas a su contenido inicial
* `Mejora` Mayor eficiencia al comprobar la firma de APK
* `Mejora` Optimizada la eficiencia y presentación de diálogos de información de archivos APK y multimedia
* `Mejora` El script de compilación Gradle mejora su capacidad de adaptación de versiones _[`discussion #369`](https://github.com/SuperMonster003/AutoJs6/discussions/369)_
* `Dependencia` Incluido Material Dialogs versión 0.9.6.0 (modularizado)
* `Dependencia` Incluido Material Date Time Picker versión 4.2.3 (modularizado)
* `Dependencia` Incluido libimagequant versión 2.17.0 (localizado)
* `Dependencia` Incluido libpng versión 1.6.49 (localizado)
* `Dependencia` Añadido ICU4J versión 77.1
* `Dependencia` Añadido Jsoup versión 1.19.1
* `Dependencia` Añadido Material Progressbar versión 1.4.2
* `Dependencia` Añadido Flexmark Java HTML to Markdown versión 0.64.8
* `Dependencia` Actualizado Gradle 8.14-rc-1 -> 8.14
* `Dependencia` Actualizado AndroidX Room 2.7.0 -> 2.7.1

# v6.6.2

###### 2025/04/16

* `Nuevo` Métodos ui.statusBarAppearanceLight/statusBarAppearanceLightBy/navigationBarColor y otros para configurar estilos de las barras de estado y navegación
* `Nuevo` Atributo ui.statusBarHeight (getter), utilizado para obtener la altura de la barra de estado _[`issue #357`](https://github.com/SuperMonster003/AutoJs6/issues/357)_
* `Nuevo` Método images.flip para voltear imágenes _[`issue #349`](https://github.com/SuperMonster003/AutoJs6/issues/349)_
* `Nuevo` Se añadió la opción 'extensión de archivo' en la página de configuración
* `Nuevo` La página de colores del tema admite agrupación, localización, búsqueda, historial y mejoras de la paleta
* `Corrección` Problema en el que el color de fondo de la barra de estado de Android 15 no coincide con el color del tema
* `Corrección` Problema en el que el método plugins.load no carga correctamente los plugins _[`issue #290`](https://github.com/SuperMonster003/AutoJs6/issues/290)_
* `Corrección` Problema en el que la biblioteca dx no funciona correctamente en Android 7.x _[`issue #293`](https://github.com/SuperMonster003/AutoJs6/issues/293)_
* `Corrección` Problema en el que ScriptRuntime puede presentar un estado de sincronización anómalo al utilizar require para importar módulos integrados (solución tentativa) _[`issue #298`](https://github.com/SuperMonster003/AutoJs6/issues/298)_
* `Corrección` Problema en el que el módulo notice carece de métodos de extensión como getBuilder _[`issue #301`](https://github.com/SuperMonster003/AutoJs6/issues/301)_
* `Corrección` Problema en el que los métodos shizuku/shell no aceptan parámetros de tipo cadena _[`issue #310`](https://github.com/SuperMonster003/AutoJs6/issues/310)_
* `Corrección` Problema en el que el método colors.pixel no acepta parámetros con imágenes de un solo canal _[`issue #350`](https://github.com/SuperMonster003/AutoJs6/issues/350)_
* `Corrección` Problema en el que los métodos engines.execScript / execScriptFile asignan de forma anómala el directorio de trabajo predeterminado al ejecutar scripts _[`issue #358`](https://github.com/SuperMonster003/AutoJs6/issues/358)_ _[`issue #340`](https://github.com/SuperMonster003/AutoJs6/issues/340)_ _[`issue #339`](https://github.com/SuperMonster003/AutoJs6/issues/339)_
* `Corrección` Problema en el que floaty.window / floaty.rawWindow no puede ejecutarse en subprocesos
* `Corrección` floaty.getClip podía no obtener correctamente el contenido del portapapeles _[`issue #341`](https://github.com/SuperMonster003/AutoJs6/issues/341)_
* `Corrección` Problema en el que el retorno de ui.inflate pierde métodos de prototipo como attr, on y click
* `Corrección` Problema en el que se produce un enlace incorrecto del contexto de ámbito al utilizar la sintaxis XML para usar una expresión JavaScript como valor de atributo _[`issue #319`](https://github.com/SuperMonster003/AutoJs6/issues/319)_
* `Corrección` Las excepciones de algunos métodos no podían capturarse con bloques try/catch _[`issue #345`](https://github.com/SuperMonster003/AutoJs6/issues/345)_
* `Corrección` Problema en el que la generación de código en la página de análisis de layouts puede provocar que la aplicación se bloquee _[`issue #288`](https://github.com/SuperMonster003/AutoJs6/issues/288)_
* `Corrección` Problema en el que las aplicaciones empaquetadas no pueden utilizar correctamente el módulo shizuku _[`issue #227`](https://github.com/SuperMonster003/AutoJs6/issues/227)_ _[`issue #231`](https://github.com/SuperMonster003/AutoJs6/issues/231)_ _[`issue #284`](https://github.com/SuperMonster003/AutoJs6/issues/284)_ _[`issue #287`](https://github.com/SuperMonster003/AutoJs6/issues/287)_ _[`issue #304`](https://github.com/SuperMonster003/AutoJs6/issues/304)_
* `Corrección` Problema en el que el editor de código, al saltar al final de una línea, puede mover el cursor al inicio de la siguiente línea
* `Corrección` Problema en el que pulsaciones rápidas consecutivas en elementos tipo diálogo de la página de configuración pueden provocar que la aplicación se bloquee
* `Mejora` Optimización del tamaño del archivo APK en la plantilla de aplicaciones empaquetadas
* `Mejora` La aplicación (y las aplicaciones empaquetadas) ahora soportan más permisos _[`issue #338`](https://github.com/SuperMonster003/AutoJs6/issues/338)_
* `Mejora` La pagina de configuracion de empaquetado ahora admite opciones de biblioteca Pinyin
* `Mejora` Optimización del fondo de la barra de estado y del color del texto en la página principal de la aplicación empaquetada
* `Mejora` La página de configuración de la aplicación empaquetada añade interruptores para permisos especiales (acceso a todos los archivos y envío de notificaciones) _[`issue #354`](https://github.com/SuperMonster003/AutoJs6/issues/354)_
* `Mejora` Los textos e iconos de los controles cambian automáticamente a un color adecuado en función de la luminosidad del tema
* `Mejora` Mejora en la experiencia visual cuando el contraste entre el color del tema de un control y su fondo es bajo
* `Mejora` Mejora en la compatibilidad del control de entrada HEX en la paleta de colores al pegar valores desde el portapapeles
* `Mejora` La barra de navegación de la aplicación se configura para ser transparente o semi-transparente y así mejorar la experiencia visual
* `Mejora` El modo UI por defecto de la barra de estado y de la barra de navegación se establece en el color `md_grey_50` en modo claro
* `Mejora` El interruptor del servicio de accesibilidad en el cajón de la página principal ahora se sincroniza con el código del script
* `Mejora` La página de documentación de la página principal ahora soporta botones de búsqueda bidireccionales
* `Mejora` La pestaña 'Archivos' de la página principal permite cambiar la visibilidad del botón flotante mediante pulsación prolongada
* `Mejora` El título del editor de código ahora soporta el ajuste automático del tamaño de la fuente
* `Mejora` La visibilidad del botón flotante en la página de registros se vincula a las acciones de desplazamiento de la lista
* `Mejora` El archivo de configuración project.json del proyecto de script ahora soporta más opciones de empaquetado _[`issue #305`](https://github.com/SuperMonster003/AutoJs6/issues/305)_ _[`issue #306`](https://github.com/SuperMonster003/AutoJs6/issues/306)_
* `Mejora` El archivo project.json ahora admite coincidencia flexible de nombres de opción y compatibilidad con alias
* `Mejora` El diálogo de información de tipo de archivo APK ahora incluye el tamaño del archivo y la información del esquema de firma
* `Mejora` El diálogo de información de tipo de archivo APK ahora admite escuchas de clic para copiar texto y navegar a los detalles de la aplicación
* `Mejora` Intento de restaurar los paquetes con prefijo com.stardust para mejorar la compatibilidad del código _[`issue #290`](https://github.com/SuperMonster003/AutoJs6/issues/290)_
* `Mejora` Los métodos floaty.window / floaty.rawWindow ahora soportan la ejecución tanto en el hilo principal como en hilos secundarios
* `Mejora` El método global getClip ahora utiliza floaty.getClip según sea necesario para mejorar la compatibilidad
* `Mejora` Mejora en la compatibilidad de files.path y métodos relacionados al recibir rutas nulas
* `Mejora` Sincronización con la última versión oficial del motor Rhino y adaptación necesaria del código
* `Mejora` Mejoras en el README.md para documentar la construcción y ejecución del proyecto _[`issue #344`](https://github.com/SuperMonster003/AutoJs6/issues/344)_
* `Dependencia` Añadido Eclipse Paho Client Mqtt V3 versión 1.1.0 _[`issue #330`](https://github.com/SuperMonster003/AutoJs6/issues/330)_
* `Dependencia` Actualizado la versión de Android SDK de 34 a 35
* `Dependencia` Actualizado Gradle de 8.12 a 8.14-rc-1
* `Dependencia` Actualizado Rhino de 1.8.0-SNAPSHOT a 1.8.1-SNAPSHOT
* `Dependencia` Actualizado AndroidX RecyclerView versión 1.3.2 -> 1.4.0
* `Dependencia` Actualizado AndroidX Room de 2.6.1 a 2.7.0
* `Dependencia` Actualizado AndroidX WebKit de 1.12.1 a 1.13.0
* `Dependencia` Actualizado Pinyin4j de 2.5.0 a 2.5.1

# v6.6.1

###### 2025/01/01

* `Nuevo` Módulo Pinyin para la conversión de pinyin en chino (Consulte la documentación del proyecto > [Pinyin chino](https://supermonster003.github.io/AutoJs6-Documentation/#/pinyin))
* `Nuevo` Módulo Pinyin4j para la conversión de pinyin en chino (Consulte la documentación del proyecto > [Pinyin chino](https://supermonster003.github.io/AutoJs6-Documentation/#/pinyin4j))
* `Nuevo` Métodos UiObject#isSimilar y UiObjectCollection#isSimilar para comprobar similitud de controles o colecciones
* `Nuevo` Método global currentComponent para obtener el nombre del componente activo
* `Corrección` Problema donde no se podía compilar correctamente el proyecto en determinados entornos debido a una reversión a una versión anterior
* `Corrección` Excepción de "valor no primitivo" que puede ocurrir al llamar a métodos inexistentes
* `Corrección` Problema donde los accesos directos de scripts no se podían agregar correctamente en algunos dispositivos (arreglo tentativa) _[`issue #221`](https://github.com/SuperMonster003/AutoJs6/issues/221)_
* `Corrección` Restricción de tipo de parámetro incorrecta en los métodos automator.click/longClick _[`issue #275`](https://github.com/SuperMonster003/AutoJs6/issues/275)_
* `Corrección` Problema donde los selectores no admitían parámetros del tipo ConsString _[`issue #277`](https://github.com/SuperMonster003/AutoJs6/issues/277)_
* `Corrección` Problema donde las instancias de UiObjectCollection carecían de métodos y propiedades propios
* `Mejora` La pagina de configuracion de empaquetado ahora admite configuracion de firma, gestion de keystore y ajustes de permisos (by [luckyloogn](https://github.com/luckyloogn)) _[`pr #286`](https://github.com/SuperMonster003/AutoJs6/pull/286)_
* `Mejora` Convertir automáticamente chino simplificado a Pinyin (incluyendo caracteres con múltiples tonos) para los sufijos de nombres de paquetes generados al empaquetar archivos individuales
* `Mejora` Mejorada la precisión en la identificación del nombre del paquete y de la actividad actual de la ventana flotante (Prioridad: Shizuku > Root > A11Y)
* `Mejora` Mejorada la precisión en la identificación de currentPackage y currentActivity (Prioridad: Shizuku > Root > A11Y)
* `Mejora` Restaurada la selección de texto de entradas individuales del registro mediante doble pulsación o pulsación prolongada _[`issue #280`](https://github.com/SuperMonster003/AutoJs6/issues/280)_
* `Mejora` Recuperar la mayor cantidad de información crítica posible para proyectos de scripts cuando el archivo project.json está dañado
* `Mejora` Soporte para argumentos negativos en los métodos UiSelector#findOnce y UiSelector#find
* `Mejora` Mayor soporte para formas abreviadas de prefijos de nombres de paquetes en selectores relacionados con elementos UI y className (por ejemplo, RecyclerView, Snackbar, etc.)
* `Mejora` Se mejoró la adaptabilidad de los métodos app.startActivity/startDualActivity
* `Mejora` Sincronizar el código más reciente del upstream del motor Rhino y adaptarlo al proyecto existente
* `Dependencia` Agregado Pinyin4j versión 2.5.0
* `Dependencia` Agregado Jieba Analysis versión 1.0.3-SNAPSHOT (modificada)
* `Dependencia` Actualizar la versión de Gradle de 8.11.1 a 8.12

# v6.6.0

###### 2024/12/02 - Reescritura de módulos integrados, actualización con precaución

* `Sugerencia` Los módulos integrados se reescriben en Kotlin para mejorar la eficiencia de ejecución del script, pero se necesitan mejoras iterativas
* `Sugerencia` El archivo init.js integrado está vacío por defecto, lo que permite a los desarrolladores ampliar los módulos integrados o montar módulos externos.
* `Nuevo` Módulos axios/cheerio para solicitudes de red y análisis HTML (Ref to [AutoX](https://github.com/kkevsekk1/AutoX))
* `Nuevo` Módulo sqlite para operar bases de datos SQLite (Ref to [Auto.js Pro](https://g.pro.autojs.org/)) (consulta: Documentación del proyecto > [SQLite](https://supermonster003.github.io/AutoJs6-Documentation/#/sqlite))
* `Nuevo` Módulo MIME para procesamiento y análisis de cadenas de tipos MIME (Consulte la documentación del proyecto > [MIME](https://supermonster003.github.io/AutoJs6-Documentation/#/mime))
* `Nuevo` Módulo nanoid para generar identificadores de cadena (Ref to [ai/nanoid](https://github.com/ai/nanoid))
* `Nuevo` Módulo Sysprops para obtener datos de configuración del entorno de ejecución (Consulte la documentación del proyecto > [Propiedades del sistema](https://supermonster003.github.io/AutoJs6-Documentation/#/sysprops))
* `Nuevo` El módulo OCR admite el motor [Rapid OCR](https://github.com/RapidAI/RapidOCR)
* `Nuevo` El análisis de diseño admite el cambio de ventanas (Ref a [Auto.js Pro](https://g.pro.autojs.org/))
* `Nuevo` Método auto.clearCache para limpiar la caché de controles (Ref to [Auto.js Pro](https://g.pro.autojs.org/))
* `Nuevo` Método threads.pool para crear y utilizar grupos de hilos (Ref to [Auto.js Pro](https://g.pro.autojs.org/))
* `Nuevo` images.matchTemplate admite useTransparentMask para buscar imágenes con transparencia (Ref to [Auto.js Pro](https://g.pro.autojs.org/))
* `Nuevo` Método images.requestScreenCaptureAsync para solicitar captura asíncronamente en modo UI (Ref to [Auto.js Pro](https://g.pro.autojs.org/))
* `Nuevo` images.requestScreenCapture admite isAsync para obtener capturas de pantalla asíncronamente (Ref to [Auto.js Pro](https://g.pro.autojs.org/))
* `Nuevo` images.on('screen_capture', callback) y otros métodos permiten escuchar la disponibilidad de capturas de pantalla (Ref to [Auto.js Pro](https://g.pro.autojs.org/))
* `Nuevo` Método images.stopScreenCapture para liberar explícitamente recursos de la solicitud de captura (Ref to [Auto.js Pro](https://g.pro.autojs.org/))
* `Nuevo` Los métodos images.psnr/mse/ssim/mssim/hist/ncc y images.getSimilarity se utilizan para obtener métricas de similitud de imágenes
* `Nuevo` El método images.isGrayscale se utiliza para determinar si una imagen es en escala de grises
* `Nuevo` Método images.invert para invertir los colores de imágenes
* `Nuevo` Los métodos s13n.point/time se utilizan para estandarizar objetos de punto y objetos de duración (Consulte la documentación del proyecto > [Normalización](https://supermonster003.github.io/AutoJs6-Documentation/#/s13n))
* `Nuevo` Métodos de console relacionados con gravity (alineación), touchThrough (pulsación a través) y backgroundTint (tinte del fondo) (consulta: Documentación del proyecto > [Consola](https://supermonster003.github.io/AutoJs6-Documentation/#/console))
* `Nuevo` Métodos Mathx.randomInt/randomFloat para obtener enteros o números flotantes aleatorios dentro del intervalo indicado
* `Nuevo` Los métodos app.launchDual/startDualActivity se utilizan para manejar el lanzamiento dual de aplicaciones (Requiere permisos de Shizuku o Root) (Experimental)
* `Nuevo` El método app.kill se utiliza para detener forzosamente una aplicación (Requiere permisos de Shizuku o Root)
* `Nuevo` Método floaty.getClip para obtener el portapapeles mediante el enfoque de una ventana flotante
* `Corrección` Fuga de memoria en el View Binding de subclases de Fragment (por ejemplo, [DrawerFragment](https://github.com/SuperMonster003/AutoJs6/blob/17616504ab0bba93b30ab7abc67108ee5253f39a/app/src/main/java/org/autojs/autojs/ui/main/drawer/DrawerFragment.kt#L369) / [ExplorerFragment](https://github.com/SuperMonster003/AutoJs6/blob/17616504ab0bba93b30ab7abc67108ee5253f39a/app/src/main/java/org/autojs/autojs/ui/main/scripts/ExplorerFragment.kt#L48))
* `Corrección` Fuga de memoria de instancia en clases como [ScreenCapture](https://github.com/SuperMonster003/AutoJs6/blob/17616504ab0bba93b30ab7abc67108ee5253f39a/app/src/main/java/org/autojs/autojs/core/image/capture/ScreenCapturer.java#L70) / [ThemeColorPreference](https://github.com/SuperMonster003/AutoJs6/blob/10960ddbee71f75ef80907ad5b6ab42f3e1bf31e/app/src/main/java/org/autojs/autojs/ui/settings/ThemeColorPreference.kt#L21)
* `Corrección` Problema que causa que la aplicación se bloquee al solicitar permisos de captura de pantalla en Android 14 (por [chenguangming](https://github.com/chenguangming)) _[`pr #242`](https://github.com/SuperMonster003/AutoJs6/pull/242)_
* `Corrección` Problema que causa que la aplicación se bloquee al iniciar el servicio en primer plano en Android 14
* `Corrección` Problema con el botón de ejecución en el editor de código que no se enciende correctamente en Android 14
* `Corrección` Excepción 'FAILED ASSERTION' en la función de depuración del editor de código
* `Corrección` Problema con la imposibilidad de volver a depurar adecuadamente después de cerrar el editor durante el proceso de depuración del editor de código
* `Corrección` Problema de omisión potencial de caracteres finales al saltar al final de la línea en el editor de código
* `Corrección` La aplicación puede no funcionar correctamente después de empaquetar debido a la falta de archivos de biblioteca necesarios _[`issue #202`](https://github.com/SuperMonster003/AutoJs6/issues/202)_ _[`issue #223`](https://github.com/SuperMonster003/AutoJs6/issues/223)_ _[`pr #264`](https://github.com/SuperMonster003/AutoJs6/pull/264)_
* `Corrección` Problema con la aplicación empaquetada que no puede utilizar adecuadamente el módulo opencc
* `Corrección` Bloqueo de la aplicación cuando se edita el proyecto debido a recursos de icono especificados que faltan _[`issue #203`](https://github.com/SuperMonster003/AutoJs6/issues/203)_
* `Corrección` Incapacidad para usar parámetros adecuadamente para obtener recursos de captura de pantalla de orientación de pantalla especificada al solicitar permisos de captura de pantalla
* `Corrección` Problema con algunos dispositivos que no pueden agregar accesos directos de script correctamente (Reparación de prueba) _[`issue #221`](https://github.com/SuperMonster003/AutoJs6/issues/221)_
* `Corrección` Problema de retraso acumulativo en el envío de solicitudes con métodos relacionados con el envío de solicitudes en el módulo http _[`issue #192`](https://github.com/SuperMonster003/AutoJs6/issues/192)_
* `Corrección` El servicio Shizuku puede no funcionar correctamente antes de que AutoJs6 entre en la página de actividad principal (Reparación de prueba) _[`issue #255`](https://github.com/SuperMonster003/AutoJs6/issues/255)_
* `Corrección` El método random(min, max) puede tener resultados fuera de límites
* `Corrección` Problema donde el tipo de parámetro de resultado de los métodos pickup no puede pasar adecuadamente matrices vacías
* `Corrección` Problema donde el rectángulo de control obtenido por UiObject#bounds() puede ser modificado inadvertidamente, rompiendo su inmutabilidad
* `Corrección` El inicio automático del servicio de accesibilidad puede encontrar problemas de servicio anormales (Reparación de prueba)
* `Corrección` Problema con elementos de texto/botón/entrada donde el texto que contiene comillas dobles de ancho medio no puede ser analizado correctamente
* `Corrección` Problema con elementos de text/textswitcher donde la funcionalidad del atributo autoLink falla
* `Corrección` Problema con diferentes scripts que comparten erróneamente el mismo objeto ScriptRuntime
* `Corrección` Las variables globales HEIGHT y WIDTH perdían sus propiedades getter dinámicas
* `Corrección` Problema con un alto tiempo de inicio potencial causado por la carga de RootShell al iniciar un script
* `Corrección` Configurar el color de fondo de la consola flotante eliminaba el estilo rectangular con esquinas redondeadas
* `Corrección` Abrir la página de registros desde la actividad principal podía producir parpadeos
* `Corrección` Problema con el desencadenante de ViewPager al deslizar el control WebView a la izquierda o derecha en la página de documentos de la página principal
* `Corrección` Problema donde el administrador de archivos no puede reconocer extensiones de archivo que contienen letras mayúsculas
* `Corrección` El administrador de archivos puede no reconocer automáticamente el proyecto al ingresar por primera vez al directorio del proyecto
* `Corrección` Problema donde la página del administrador de archivos no puede refrescarse automáticamente después de eliminar la carpeta
* `Corrección` Problema con la clasificación de archivos y carpetas en el administrador de archivos donde los nombres de letra inicial ASCII se colocan detrás
* `Mejora` Se mejoro la experiencia del aviso al tocar el control "ABI no disponible" en la pagina de configuracion de empaquetado
* `Mejora` Al empaquetar un archivo individual se completa automáticamente un nombre de paquete normalizado y se avisa del filtrado de caracteres inválidos
* `Mejora` El paquete de archivo único admite la configuración automática del ícono y el incremento automático del número de versión y del nombre de versión basado en la misma aplicación de nombre de paquete instalada
* `Mejora` El archivo de configuración del paquete admite la opción abis/libs para especificar la arquitectura ABI incluidos por defecto y las bibliotecas
* `Mejora` Admite avisos de mensajes relevantes cuando las opciones abis/libs del archivo de configuración del paquete son inválidas o no están disponibles
* `Mejora` Admite el uso de Shizuku para controlar el interruptor de visualización 'Ubicación del puntero'
* `Mejora` Admite el uso de Shizuku para controlar los interruptores de permisos 'Medios de proyección' y 'Modificar configuraciones seguras'
* `Mejora` automator.gestureAsync/gesturesAsync admite parámetros de función de devolución de llamada
* `Mejora` El módulo tasks utiliza una forma síncrona para las operaciones de base de datos para evitar inconsistencias potenciales de acceso a datos
* `Mejora` El modo de ejecución de script admite parámetros de separación de modo con símbolo de tubería (por ejemplo, comenzando con `"ui|auto";`)
* `Mejora` El modo de ejecución de script admite comillas simples y comillas invertidas y permite omitir puntos y comas (por ejemplo, comenzando con `'ui';` o `'ui'`)
* `Mejora` El modo de ejecución de script admite la importación rápida de módulos de extensión integrados como axios, cheerio y dayjs (por ejemplo, comenzando con `"axios";`)
* `Mejora` El modo de ejecución de script admite parámetros de modo x o jsox para habilitar rápidamente los módulos de extensión de objetos integrados de JavaScript (por ejemplo, comenzando con `"x";`)
* `Mejora` Los atributos src y path de img admiten rutas relativas locales (por ejemplo, `<img src="a.png" />`)
* `Mejora` El editor de código admite la determinación inteligente de la ubicación de inserción al importar clases Java y nombres de paquetes
* `Mejora` El módulo images admite el uso de rutas directamente como parámetros de imagen
* `Mejora` importPackage admite parámetros de cadena
* `Mejora` La dirección IP en modo cliente admite detección inteligente al importar del portapapeles y conversión inteligente de la tecla de espacio
* `Mejora` El administrador de archivos admite la selección de prefijos predeterminados al crear nuevos archivos y genera automáticamente el sufijo numérico apropiado
* `Mejora` El administrador de archivos informa específicamente sobre el mensaje de excepción al ejecutar el proyecto _[`issue #268`](https://github.com/SuperMonster003/AutoJs6/issues/268)_
* `Mejora` El administrador de archivos admite más tipos y muestra símbolos de icono correspondientes (admite más de 800 tipos de archivos)
* `Mejora` Los tipos de archivos editables (jpg/doc/pdf/...) en el administrador de archivos han añadido botones de edición
* `Mejora` Los archivos APK en el administrador de archivos admiten la visualización de información básica, información de Manifesto y lista de permisos
* `Mejora` Los archivos de medios de audio/video en el administrador de archivos admiten la visualización de información básica e información de MediaInfo
* `Mejora` LeakCanary excluido de las versiones oficiales para reducir el tamaño del instalador
* `Mejora` Todos los comentarios en inglés en el código fuente del proyecto vienen acompañados de traducciones al chino simplificado para mejorar la legibilidad
* `Mejora` README y CHANGELOG admiten varios idiomas (Generado automáticamente por el script)
* `Mejora` Mejorar la adaptabilidad de la versión del script de construcción de Gradle
* `Dependencia` Incluir la versión 2.3.1 de MIME Util
* `Dependencia` Incluir la versión 12.6 de Toaster
* `Dependencia` Añadido EasyWindow (for Toaster) versión 10.3
* `Dependencia` Actualización de versión de Gradle de 8.5 a 8.11.1
* `Dependencia` Actualizar la versión 1.7.15-SNAPSHOT de Rhino -> 1.8.0-SNAPSHOT
* `Dependencia` Actualizar la versión 1.10.0 de Android Material -> 1.12.0
* `Dependencia` Actualizar la versión 1.7.0 de AndroidX Annotation -> 1.9.1
* `Dependencia` Actualizar la versión 1.6.1 de AndroidX AppCompat -> 1.7.0
* `Dependencia` Actualizar la versión 1.8.0 de AndroidX WebKit -> 1.12.1
* `Dependencia` Actualizado Apache Commons Lang3 versión 3.13.0 -> 3.16.0
* `Dependencia` Actualizar la versión 1.2.4 de ARSCLib -> 1.3.1
* `Dependencia` Actualizar la versión 2.10.1 de Gson -> 2.11.0
* `Dependencia` Actualizar la versión 2.13.3 de Jackson DataBind -> 2.13.4.2
* `Dependencia` Actualizar la versión 2.12.5 de Joda Time -> 2.12.7
* `Dependencia` Actualizar la versión 2.12 de LeakCanary -> 2.14
* `Dependencia` Actualizar la versión 17.2.0 de MLKit Barcode Scanning -> 17.3.0
* `Dependencia` Actualizar la versión 16.0.0 de MLKit Text Recognition Chinese -> 16.0.1
* `Dependencia` Actualizar la versión 2.9.0 de Retrofit2 Converter Gson -> 2.11.0
* `Dependencia` Actualizar la versión 2.9.0 de Retrofit2 Retrofit -> 2.11.0
* `Dependencia` Actualizar la versión 2.0.3 de Desugar JDK Libs -> 2.0.4
* `Dependencia` Actualizar la versión 1.5.2 de Test Runner -> 1.6.2
* `Dependencia` Actualizado JUnit Jupiter versión 5.10.0 -> 5.10.3
* `Dependencia` Degradar la versión 5.0.0-alpha.11 de OkHttp3 -> 4.12.0

# v6.5.0

###### 2023/12/02

* `Nuevo` Módulo opencc para convertir chino simplificado/tradicional y vocabulario regional (consulta: Documentación del proyecto > [Conversión de chino](https://supermonster003.github.io/AutoJs6-Documentation/#/opencc)) (Ref to [LZX284](https://github.com/SuperMonster003/AutoJs6/pull/187/files#diff-8cff73265af19c059547b76aca8882cbaa3209291406f52df1dafbbc78e80c46R268))
* `Nuevo` Métodos [plus](https://supermonster003.github.io/AutoJs6-Documentation/#/uiObjectType?id=m-plus) y [append](https://supermonster003.github.io/AutoJs6-Documentation/#/uiObjectType?id=m-append) agregados a UiSelector _[`issue #115`](https://github.com/SuperMonster003/AutoJs6/issues/115)_
* `Nuevo` La pagina de configuracion de empaquetado ahora admite filtrado de ABI y bibliotecas (Ref to [AutoX](https://github.com/kkevsekk1/AutoX)) _[`issue #189`](https://github.com/SuperMonster003/AutoJs6/issues/189)_
* `Corrección` Problema de tamaño anormalmente grande del archivo empaquetado (Ref a [AutoX](https://github.com/kkevsekk1/AutoX) / [LZX284](https://github.com/SuperMonster003/AutoJs6/pull/187/files#diff-d932ac49867d4610f8eeb21b59306e8e923d016cbca192b254caebd829198856R61)) _[`issue #176`](https://github.com/SuperMonster003/AutoJs6/issues/176)_
* `Corrección` Problema en el que el paquete de la aplicación no muestra o imprime ciertos mensajes de error
* `Corrección` Se corrigio un problema por el que podia mostrarse un icono vacio tras seleccionar el icono de la app en la pagina de configuracion de empaquetado
* `Corrección` Excepción de contexto sin inicializar al incluir ML Kit OCR en aplicaciones empaquetadas
* `Corrección` Problema de métodos inoperativos ocr.recognizeText/detect
* `Corrección` Problema en el que algunos textos (como la página de registros) no coinciden con el idioma de configuración de la aplicación
* `Corrección` Problema de desbordamiento de texto en el interruptor del cajón de la página de inicio en ciertos idiomas
* `Corrección` Problema de servicios de accesibilidad que se cierran inmediatamente sin ningún mensaje en ciertos dispositivos _[`issue #181`](https://github.com/SuperMonster003/AutoJs6/issues/181)_
* `Corrección` Problema de cierres inesperados al usar botones físicos en ciertos dispositivos después de activar el servicio de accesibilidad (solución tentativa) _[`issue #183`](https://github.com/SuperMonster003/AutoJs6/issues/183)_ _[`issue #186`](https://github.com/SuperMonster003/AutoJs6/issues/186#issuecomment-1817307790)_
* `Corrección` Problema de funcionalidad anormal de pickup después de reiniciar el servicio de accesibilidad con auto(true) (solución tentativa) _[`issue #184`](https://github.com/SuperMonster003/AutoJs6/issues/184)_
* `Corrección` Problema de uso inoperativo del servicio de accesibilidad en Android 7.x
* `Corrección` Problema de cierre inesperado de la aplicación al arrastrar la ventana flotante creada por el módulo floaty (solución tentativa)
* `Corrección` Problema de uso de parámetros abreviados en app.startActivity _[`issue #182`](https://github.com/SuperMonster003/AutoJs6/issues/182)_ _[`issue #188`](https://github.com/SuperMonster003/AutoJs6/issues/188)_
* `Corrección` Problema de conflicto de nombres con importClass que causa una excepción _[`issue #185`](https://github.com/SuperMonster003/AutoJs6/issues/185)_
* `Corrección` Problema de uso inoperativo de runtime.loadJar/loadDex en Android 14 (solución tentativa)
* `Corrección` Problema de inoperatibilidad de "análisis de rango de diseño" y "análisis de jerarquía de diseño" en el panel de configuraciones rápidas de Android _[`issue #193`](https://github.com/SuperMonster003/AutoJs6/issues/193)_
* `Corrección` Problema de potencial [ANR](https://developer.android.com/topic/performance/vitals/anr) causado por la función de comprobación automática de actualizaciones (solución tentativa) _[`issue #186`](https://github.com/SuperMonster003/AutoJs6/issues/186)_
* `Corrección` Problema en el gestor de archivos al regresar a la página de ruta de trabajo después de hacer clic en "hacia arriba" en la carpeta de ejemplo _[`issue #129`](https://github.com/SuperMonster003/AutoJs6/issues/129)_
* `Corrección` Problema de botón de reemplazo no visible en el editor de código al usar la función de reemplazo
* `Corrección` Problema de cierre inesperado de la aplicación al mantener presionado el botón de borrar en el editor de código (solución tentativa)
* `Corrección` Problema de panel de funciones rápidas del módulo que no se muestra correctamente al hacer clic en el botón fx en el editor de código
* `Corrección` Problema de nombres de funciones de botón de panel de funciones rápidas que se desbordan en el editor de código
* `Mejora` El panel rápido de funciones del módulo del editor de código se adapta al modo nocturno
* `Mejora` La página de inicio de la aplicación empaquetada se adapta al modo nocturno y se ajusta el diseño de los iconos de la aplicación
* `Mejora` La pagina de configuracion de empaquetado ahora admite usar la tecla ENTER del teclado virtual para mover el foco del cursor
* `Mejora` La pagina de configuracion de empaquetado ahora admite tocar los titulos de ABI y de bibliotecas para alternar el estado de seleccionar todo
* `Mejora` La pagina de configuracion de empaquetado ahora usa una seleccion predeterminada de ABI mas inteligente y agrega avisos para opciones no disponibles
* `Mejora` El menú de clic derecho en carpetas del administrador de archivos añade una opción para empaquetar aplicaciones
* `Mejora` El administrador ajusta los menús según el tipo y las características de archivos y carpetas
* `Mejora` Cuando los servicios de accesibilidad están habilitados pero funcionan incorrectamente, se refleja un estado de anomalía en el interruptor del cajón de la página de inicio de AutoJs6
* `Mejora` La consola adjunta trazas detalladas al imprimir errores
* `Dependencia` Versión ARSCLib 1.2.4 adjunta
* `Dependencia` Versión Flexbox 3.0.0 adjunta
* `Dependencia` Versión OpenCC para Android 1.2.0 adjunta
* `Dependencia` Actualización de versión de Gradle de 8.5-rc-1 a 8.5

# v6.4.2

###### 2023/11/15

* `Nuevo` El método dialogs.build admite el parámetro de opción inputSingleLine
* `Nuevo` Método console.setTouchable para configurar si la consola flotante acepta toques _[`issue #122`](https://github.com/SuperMonster003/AutoJs6/issues/122)_
* `Corrección` Algunos métodos ocr no reconocían el parámetro de región _[`issue #162`](https://github.com/SuperMonster003/AutoJs6/issues/162)_ _[`issue #175`](https://github.com/SuperMonster003/AutoJs6/issues/175)_
* `Corrección` Problema de no obtención de detalles de versión al encontrar una nueva versión en Android 7.x
* `Corrección` Problema de cierre inesperado de la aplicación al solicitar permisos de captura de pantalla en Android 14
* `Corrección` Problema de cierre inesperado de la aplicación al alternar rápidamente el interruptor de "botón flotante" en el cajón de la página principal
* `Corrección` Problema de botón flotante que todavía aparece después de reiniciar la aplicación tras cerrarlo con el menú
* `Corrección` En Android 13+, el cambio de idioma de AutoJs6 desde los ajustes no surtía efecto
* `Corrección` Problema de despliegue no automático de recursos de OpenCV al construir herramientas por primera vez
* `Mejora` Uso del módulo bridges nativo para mejorar la eficiencia de ejecución de scripts (Ref a [aiselp](https://github.com/aiselp/AutoX/commit/7c41af6d2b9b36d00440a9c8b7e971d025f98327))
* `Mejora` Reestructuración del código relacionado con el servicio de accesibilidad para mejorar su estabilidad (experimental) _[`issue #167`](https://github.com/SuperMonster003/AutoJs6/issues/167)_
* `Mejora` Formato de salida del print para UiObject y UiObjectCollection
* `Mejora` Sugerencias de actualización de versión en caso de requerimientos de versión no satisfechos en el entorno de construcción Gradle JDK
* `Dependencia` Actualización de versión de Gradle de 8.4 a 8.5-rc-1
* `Dependencia` Degradación de versión de Commons IO de 2.14.0 a 2.8.0
* `Dependencia` Degradación de versión de Jackson DataBind de 2.14.3 a 2.13.3

# v6.4.1

###### 2023/11/02

* `Corrección` Problema de no adaptación de herramientas de construcción a plataformas desconocidas (por [TonyJiangWJ](https://github.com/TonyJiangWJ)) _[`pr #158`](https://github.com/SuperMonster003/AutoJs6/pull/158)_
* `Corrección` Problema de cierre inesperado de la aplicación al salir del script _[`issue #159`](https://github.com/SuperMonster003/AutoJs6/issues/159)_
* `Corrección` Problema de tipo de retorno incorrecto de body.contentType en objeto de respuesta del módulo http _[`issue #142`](https://github.com/SuperMonster003/AutoJs6/issues/142)_
* `Corrección` Problema de datos incorrectos de device.width y device.height _[`issue #160`](https://github.com/SuperMonster003/AutoJs6/issues/160)_
* `Corrección` Problema de cierre inesperado de la aplicación al mantener presionado el botón de borrar en el editor de código (solución tentativa) _[`issue #156`](https://github.com/SuperMonster003/AutoJs6/issues/156)_
* `Corrección` Problema de cierre inesperado al realizar operaciones generales después de seleccionar texto en reversa en el editor de código
* `Corrección` Problema de no mostrarse atajos al mantener presionado el ícono de la aplicación AutoJs6 en ciertos dispositivos
* `Corrección` Problema de no respuesta al hacer clic en el botón de confirmación al empaquetar proyectos en ciertos dispositivos
* `Corrección` Problema de uso de parámetros abreviados en app.sendBroadcast y app.startActivity
* `Corrección` Problema de comportamiento anómalo en primeras invocaciones de métodos JsWindow#setPosition y similares del módulo floaty
* `Mejora` Permisos relacionados con Termux añadidos para soportar llamada de Intent para ejecutar comandos ADB _[`issue #136`](https://github.com/SuperMonster003/AutoJs6/issues/136)_
* `Mejora` Los objetos de respuesta http permiten llamar repetidamente a body.string/bytes
* `Mejora` Soporte de empaquetado automático con GitHub Actions (por [TonyJiangWJ](https://github.com/TonyJiangWJ)) _[`pr #158`](https://github.com/SuperMonster003/AutoJs6/pull/158)_
* `Mejora` Adaptación del entorno de construcción a la plataforma Temurin
* `Dependencia` Actualización de versión de Gradle de 8.4-rc-3 a 8.4
* `Dependencia` Actualización de versión de Android dx de 1.11 a 1.14

# v6.4.0

###### 2023/10/30

* `Nuevo` Soporte para Paddle Lite Engine en el módulo ocr (por [TonyJiangWJ](https://github.com/TonyJiangWJ)) _[`pr #120`](https://github.com/SuperMonster003/AutoJs6/pull/120)_
* `Nuevo` Soporte de empaquetado de aplicaciones con plugins embebidos y externos (por [LZX284](https://github.com/LZX284)) _[`pr #151`](https://github.com/SuperMonster003/AutoJs6/pull/151)_
* `Nuevo` Módulo WebSocket para comunicación WebSocket (consulta: Documentación del proyecto > [WebSocket](https://supermonster003.github.io/AutoJs6-Documentation/#/webSocketType))
* `Nuevo` Módulos barcode/qrcode para reconocer códigos de barras y QR (consulta: Documentación del proyecto > [Códigos de barras](https://supermonster003.github.io/AutoJs6-Documentation/#/barcode) / [Códigos QR](https://supermonster003.github.io/AutoJs6-Documentation/#/qrcode))
* `Nuevo` Módulo shizuku (Consulte Documentación del proyecto > [Shizuku](https://supermonster003.github.io/AutoJs6-Documentation/#/shizuku)) y permisos en el cajón de la página principal
* `Nuevo` Propiedades device.rotation/orientation y otras para obtener la orientación de pantalla
* `Nuevo` Soporte para acceso a propiedades estáticas en clases Java internas
* `Nuevo` Los ajustes del sistema Android permiten cambiar el idioma de la aplicación (Android 13+)
* `Nuevo` [Accesos directos de la aplicación](https://developer.android.com/guide/topics/ui/shortcuts?hl=zh-cn) que pueden añadirse en los ajustes o activarse manteniendo pulsado el icono, para abrir documentación, ajustes y otras páginas
* `Corrección` Reintegración de ciertos PR (por [aiselp](https://github.com/aiselp)) para resolver problemas de cierre anómalo de scripts _[`pr #75`](https://github.com/SuperMonster003/AutoJs6/pull/75)_ _[`pr #78`](https://github.com/SuperMonster003/AutoJs6/pull/78)_
* `Corrección` Problema de uso inoperativo de nuevas API de AutoJs6 en el paquete de la aplicación (por [LZX284](https://github.com/LZX284)) _[`pr #151`](https://github.com/SuperMonster003/AutoJs6/pull/151)_ _[`issue #149`](https://github.com/SuperMonster003/AutoJs6/issues/149)_
* `Corrección` Problema de estilo anómalo del paquete de la aplicación en modo noche del sistema
* `Corrección` Problema de pérdida de extensión de archivo al guardar archivo localmente con el plugin VSCode
* `Corrección` Problema de cierre inesperado al usar características de coroutines en el proyecto
* `Corrección` Problema de no registro del estado de posición del botón flotante al reiniciar o salir de la aplicación
* `Corrección` Problema de desbordamiento de botón flotante al rotar la pantalla múltiples veces _[`issue #90`](https://github.com/SuperMonster003/AutoJs6/issues/90)_
* `Corrección` Tras varias rotaciones no se recuperaban las coordenadas y el lado de pantalla del botón flotante
* `Corrección` Problema de no obtención de información de configuración actualizada del dispositivo al cambiar la orientación de pantalla _[`issue #153`](https://github.com/SuperMonster003/AutoJs6/issues/153)_
* `Corrección` Problema de fuente pequeña del título de la toolbar al rotar la pantalla a modo horizontal
* `Corrección` Problema de disposición apretada de pestañas en la página principal en modo horizontal
* `Corrección` Problema de visualización faltante o repetida de mensajes en el marco flotante en ciertos dispositivos
* `Corrección` Problema de mensajes flotantes ocultos cuando múltiples scripts se ejecutan simultáneamente _[`issue #67`](https://github.com/SuperMonster003/AutoJs6/issues/67)_
* `Corrección` Problema de cierre inesperado de la aplicación al hacer clic en el menú de análisis de diseño con broadcast
* `Corrección` Problema de segunda instancia y posteriores de WebSocket sin activar adecuadamente los listeners
* `Corrección` Reversión de redireccionamiento global de importPackage para evitar excepciones en algunos ámbitos específicos _[`issue #88`](https://github.com/SuperMonster003/AutoJs6/issues/88)_
* `Corrección` Copiar o exportar desde la página de registros podía bloquear la aplicación
* `Mejora` La exportación de registros pasa a llamarse Enviar y se implementa una verdadera función de exportación
* `Mejora` El envío de registros recorta automáticamente listas excesivas y muestra un aviso
* `Mejora` ocr es compatible con ML Kit y Paddle Lite (consulta: Documentación del proyecto > [Reconocimiento óptico de caracteres](https://supermonster003.github.io/AutoJs6-Documentation/#/ocr?id=p-mode))
* `Mejora` Mejorada la probabilidad de éxito de arranque automático del servicio de accesibilidad
* `Mejora` Migración de anotaciones de procesamiento de Kotlin desde kapt a KSP
* `Mejora` Las herramientas de construcción admiten IntelliJ IDEA EAP
* `Mejora` Adaptación de herramientas de construcción a la versión de Java para evitar problemas de "versión inválida"
* `Mejora` Optimización de lógica de downgrade de versión de IDE y plugins relacionados en herramientas de construcción, y aumento de capacidad de predicción de versiones
* `Mejora` Compatibilidad con plugin VSCode 1.0.7
* `Dependencia` Versión Rikka Shizuku 13.1.5 adjunta
* `Dependencia` Versión MLKit Barcode Scanning 17.2.0 adjunta
* `Dependencia` Actualización de versión de Android SDK de 33 a 34
* `Dependencia` Actualización de versión de OpenCV de 4.5.5 a 4.8.0 (Ref a [TonyJiangWJ](https://github.com/TonyJiangWJ))
* `Dependencia` Actualización de versión de Gradle de 8.3-rc-1 a 8.4-rc-3
* `Dependencia` Actualización de versión de Apache Commons Lang3 de 3.12.0 a 3.13.0
* `Dependencia` Actualización de versión de Glide de 4.15.1 a 4.16.0
* `Dependencia` Actualización de versión de Android Analytics de 14.3.0 a 14.4.0
* `Dependencia` Actualización de versión de AndroidX WebKit de 1.7.0 a 1.8.0
* `Dependencia` Actualización de versión de AndroidX Preference de 1.2.0 a 1.2.1
* `Dependencia` Actualización de versión de AndroidX Annotation de 1.6.0 a 1.7.0
* `Dependencia` Actualizado AndroidX RecyclerView versión 1.3.0 -> 1.3.2
* `Dependencia` Actualización de versión de Android Material de 1.9.0 a 1.10.0
* `Dependencia` Actualización de versión de AndroidX AppCompat de 1.4.2 a 1.6.1
* `Dependencia` Actualización de versión de Commons IO de 2.8.0 a 2.14.0
* `Dependencia` Actualización de versión de Jackson DataBind de 2.13.3 a 2.14.3
* `Dependencia` Remoción de Zeugma Solutions LocaleHelper versión 1.5.1

# v6.3.3

###### 2023/07/21

* `Nuevo` El editor de código admite comentarios (by [little-alei](https://github.com/little-alei)) _[`pr #98`](https://github.com/SuperMonster003/AutoJs6/pull/98)_
* `Nuevo` Propiedad auto.stateListener para escuchar el estado de conexión del servicio de accesibilidad (by [little-alei](https://github.com/little-alei)) _[`pr #98`](https://github.com/SuperMonster003/AutoJs6/pull/98)_
* `Nuevo` Métodos UiObject#nextSibling/lastChild/offset y otros para navegar entre controles (consulta: Documentación del proyecto > [Nodos de controles](https://supermonster003.github.io/AutoJs6-Documentation/#/uiObjectType))
* `Corrección` Problema con el plugin de VSCode que no puede analizar datos cuando el total de caracteres del script supera los cuatro dígitos decimales _[`issue #91`](https://github.com/SuperMonster003/AutoJs6/issues/91)_ _[`issue #93`](https://github.com/SuperMonster003/AutoJs6/issues/93)_ _[`issue #100`](https://github.com/SuperMonster003/AutoJs6/issues/100)_ _[`issue #109`](https://github.com/SuperMonster003/AutoJs6/issues/109)_
* `Corrección` El complemento VSCode no guardaba archivos correctamente _[`issue #92`](https://github.com/SuperMonster003/AutoJs6/issues/92)_ _[`issue #94`](https://github.com/SuperMonster003/AutoJs6/issues/94)_
* `Corrección` El problema de que el menú de botones flotantes "Gestionar servicios de accesibilidad" no redirige a la página correcta al hacer clic
* `Corrección` El problema de que el método runtime.requestPermissions se pierde _[`issue #104`](https://github.com/SuperMonster003/AutoJs6/issues/104)_
* `Corrección` El problema de que events.emitter no soporta parámetros de MainThreadProxy _[`issue #103`](https://github.com/SuperMonster003/AutoJs6/issues/103)_
* `Corrección` El problema de que el editor de código no puede formatear código en _[`pr #78`](https://github.com/SuperMonster003/AutoJs6/pull/78)_
* `Corrección` El problema de desbordamiento de la pila de llamadas del ClassLoader cuando se usa JavaAdapter _[`issue #99`](https://github.com/SuperMonster003/AutoJs6/issues/99)_ _[`issue #110`](https://github.com/SuperMonster003/AutoJs6/issues/110)_
* `Mejora` Ajuste del ámbito del módulo (por [aiselp](https://github.com/aiselp)) _[`pr #75`](https://github.com/SuperMonster003/AutoJs6/pull/75)_ _[`pr #78`](https://github.com/SuperMonster003/AutoJs6/pull/78)_
* `Mejora` Eliminación de la verificación de firma al iniciar la versión de lanzamiento de la aplicación (por [LZX284](https://github.com/LZX284)) _[`pr #81`](https://github.com/SuperMonster003/AutoJs6/pull/81)_
* `Mejora` Mejoras en la funcionalidad de comentarios en el editor de código basada en _[`pr #98`](https://github.com/SuperMonster003/AutoJs6/pull/98)_ manejando comportamiento, estilo y posición del cursor
* `Mejora` Adición del elemento de menú de comentarios de código basada en _[`pr #98`](https://github.com/SuperMonster003/AutoJs6/pull/98)_
* `Mejora` Compatibilidad con el plugin de VSCode 1.0.6
* `Mejora` Adición del soporte para el parámetro de grado en el método UiObject#parent (ver Documentos del Proyecto > [Nodos de Control](https://supermonster003.github.io/AutoJs6-Documentation/#/uiObjectType))
* `Dependencia` Actualización de la versión de Gradle 8.2 -> 8.3-rc-1

# v6.3.2

###### 2023/07/06

* `Nuevo` Módulo crypto para cifrar y descifrar datos (consulta: Documentación del proyecto > [Criptografía](https://supermonster003.github.io/AutoJs6-Documentation/#/crypto)) _[`issue #70`](https://github.com/SuperMonster003/AutoJs6/issues/70)_
* `Nuevo` Controles textswitcher/viewswitcher/viewflipper/numberpicker/video/search y otros en modo UI
* `Nuevo` Funciones para copiar y exportar registros en la página de registros _[`issue #76`](https://github.com/SuperMonster003/AutoJs6/issues/76)_
* `Nuevo` Adición de la funcionalidad de historial de direcciones IP en el modo cliente
* `Corrección` El problema de que la dirección IP no se muestra después de la conexión automática en modo cliente o la activación automática en modo servidor
* `Corrección` El problema de desconexión y la imposibilidad de volver a conectar después de cambiar el idioma o el modo nocturno en modo cliente y servidor
* `Corrección` El problema de que no se puede usar puertos personalizados al ingresar la dirección de destino en el modo cliente
* `Corrección` El problema de que ciertos caracteres pueden causar que AutoJs6 se bloquee al ingresar la dirección de destino en modo cliente
* `Corrección` El problema de falta de respuesta de los comandos remotos del plugin de VSCode debido a la falla en el análisis (intento de reparación)
* `Corrección` El problema de no poder obtener detalles de la versión en Android 7.x al descubrir una nueva versión
* `Corrección` El problema de que images.pixel no puede obtener el valor de color de píxel de la captura de pantalla del servicio de accesibilidad _[`issue #73`](https://github.com/SuperMonster003/AutoJs6/issues/73)_
* `Corrección` El problema de no poder usar atributos de control predefinidos en controles nativos de Android en el modo UI (con inicial mayúscula)
* `Corrección` El problema de que sólo el primer archivo es efectivo al cargar múltiples archivos con runtime.loadDex/loadJar _[`issue #88`](https://github.com/SuperMonster003/AutoJs6/issues/88)_
* `Corrección` El problema de que solo se muestra el icono de documentos en el lanzador en ciertos dispositivos después de instalar la aplicación (intento de reparación) _[`issue #85`](https://github.com/SuperMonster003/AutoJs6/issues/85)_
* `Mejora` Compatibilidad con el plugin de VSCode 1.0.5
* `Mejora` Muestra la dirección IP objetivo en la subtítulo del cajón principal durante la conexión en modo cliente
* `Mejora` Soporte para mostrar advertencias de entradas inválidas al ingresar la dirección de destino en el modo cliente
* `Mejora` Soporte para usar la tecla Enter del teclado suave para establecer la conexión en modo cliente
* `Mejora` Mantenimiento del estado activo del modo servidor después de activarlo a menos que sea cerrado manualmente o termine el proceso de la aplicación _[`issue #64`](https://github.com/SuperMonster003/AutoJs6/issues/64#issuecomment-1596990158)_
* `Mejora` Implementación de detección de versión bidireccional entre AutoJs6 y el plugin de VSCode con alertas de resultados anómalos _[`issue #89`](https://github.com/SuperMonster003/AutoJs6/issues/89)_
* `Mejora` Soporte para el módulo cheerio (Ref a [aiselp](https://github.com/aiselp/AutoX/commit/7176f5ad52d6904383024fb700bf19af75e22903)) _[`issue #65`](https://github.com/SuperMonster003/AutoJs6/issues/65)_
* `Mejora` Las instancias JsWebSocket permiten reconstruirse y conectarse mediante rebuild _[`issue #69`](https://github.com/SuperMonster003/AutoJs6/issues/69)_
* `Mejora` El soporte del módulo base64 para codificar y decodificar matrices numéricas y matrices de bytes Java
* `Mejora` Soporte para JavaMail for Android _[`issue #71`](https://github.com/SuperMonster003/AutoJs6/issues/71)_
* `Mejora` Uso del tipo de datos Blob para mejorar la adaptabilidad en entornos de red sin proxy al obtener información de actualización de versión
* `Mejora` Adición de permiso de lectura de SMS (android.permission.READ_SMS) (deshabilitado por defecto)
* `Mejora` Implementación del método findMultiColors internamente (por [LYS86](https://github.com/LYS86)) _[`pr #72`](https://github.com/SuperMonster003/AutoJs6/pull/72)_
* `Mejora` El soporte para runtime.loadDex/loadJar/load para cargar múltiples archivos o directorios a nivel del directorio
* `Dependencia` Actualización de la versión de LeakCanary 2.11 -> 2.12
* `Dependencia` Actualización de la versión de Android Analytics 14.2.0 -> 14.3.0
* `Dependencia` Actualización de la versión de Gradle 8.2-milestone-1 -> 8.2

# v6.3.1

###### 2023/05/26

* `Nuevo` Permiso de notificación de publicación y conmutador en el cajón principal _[`issue #55`](https://github.com/SuperMonster003/AutoJs6/issues/55)_
* `Nuevo` El soporte para el análisis de diseño simple de Android en el modo UI (ver Código de Ejemplo > Diseño > Diseño simple de Android)
* `Nuevo` Controles console/imagebutton/ratingbar/switch/textclock/togglebutton y otros en modo UI
* `Nuevo` El soporte para el tipo de color [OmniColor](https://supermonster003.github.io/AutoJs6-Documentation/#/omniTypes?id=omnicolor) en los controles del modo UI (por ejemplo, color="orange")
* `Nuevo` El soporte total del método attr para establecer propiedades de controles en el modo UI (por ejemplo, ui.text.attr('color', 'blue'))
* `Nuevo` Soporte para valores de tipo booleano en atributos de control del modo UI de forma abreviada (por ejemplo, clickable="true" se puede abrevinar como clickable o isClickable)
* `Nuevo` Soporte para los atributos booleanos isColored y isBorderless de controles button
* `Nuevo` Método console.resetGlobalLogConfig para restablecer la configuración global de registros
* `Nuevo` Método web.newWebSocket para crear instancias WebSocket (consulta: Documentación del proyecto > [Web](https://supermonster003.github.io/AutoJs6-Documentation/#/web?id=m-newwebsocket))
* `Corrección` Problema de ordenación de carpetas en el gestor de archivos
* `Corrección` El problema de no poder ajustar el estilo y la posición del cuadro flotante construido con el módulo floaty _[`issue #60`](https://github.com/SuperMonster003/AutoJs6/issues/60)_
* `Corrección` El problema de la superposición del cuadro flotante construido con el módulo floaty con la barra de estado del sistema
* `Corrección` El problema de que el método http.postMultipart no funciona correctamente _[`issue #56`](https://github.com/SuperMonster003/AutoJs6/issues/56)_
* `Corrección` El problema de que no se puede ejecutar ningún script en Android 7.x _[`issue #61`](https://github.com/SuperMonster003/AutoJs6/issues/61)_
* `Corrección` El problema de no poder construir el proyecto cuando no existe el archivo sign.property
* `Corrección` El problema de que la aplicación AutoJs6 falla al estar en segundo plano en sistemas con versiones altas debido a falta de permiso de notificación en primer plano (API >= 33)
* `Corrección` El problema de que el botón FAB no puede borrar el registro después de llamar al método console.show
* `Corrección` La excepción de puntero nulo en prototype durante la depuración en el editor de scripts
* `Corrección` Ejecución del script temporal en el directorio del caché durante la ejecución en el editor de scripts para evitar posibles pérdidas de contenido del script en lugar de guardar y ejecutar en la ubicación original
* `Corrección` Ajuste del ancho de la barra de color de nivel en el análisis de jerarquía de diseño para evitar que los nombres de los controles no se muestren cuando haya demasiados niveles _[`issue #46`](https://github.com/SuperMonster003/AutoJs6/issues/46)_
* `Mejora` Adición del botón de salida en la ventana flotante del análisis de diseño para cerrar la ventana _[`issue #63`](https://github.com/SuperMonster003/AutoJs6/issues/63)_
* `Mejora` Uso de rutas absolutas de scripts en forma abreviada para reducir la longitud del texto y mejorar la legibilidad
* `Mejora` Reemplazo de Error por Exception para evitar fallos de la aplicación AutoJs6 en caso de excepciones
* `Mejora` Migración del método de vínculo de vista de ButterKnife a View Binding _[`issue #48`](https://github.com/SuperMonster003/AutoJs6/issues/48)_
* `Mejora` Reactivación automática del modo servidor al iniciar AutoJs6 después de un cierre inesperado _[`issue #64`](https://github.com/SuperMonster003/AutoJs6/issues/64)_
* `Mejora` Reconexión automática al iniciar AutoJs6 después de un cierre inesperado en modo cliente usando la dirección de la última conexión histórica
* `Dependencia` Actualización de la versión de LeakCanary 2.10 -> 2.11
* `Dependencia` Actualización de la versión de Android Material 1.8.0 -> 1.9.0
* `Dependencia` Actualización de la versión de AndroidX WebKit 1.6.1 -> 1.7.0
* `Dependencia` Actualización de OkHttp3 3.10.0 -> 5.0.0-alpha.9 -> 5.0.0-alpha.11
* `Dependencia` Actualización de la versión de MLKit Text Recognition Chinese 16.0.0-beta6 -> 16.0.0

# v6.3.0

###### 2023/04/29

* `Nuevo` Módulo ocr para reconocimiento óptico de caracteres (consulta: Documentación del proyecto > [Reconocimiento óptico de caracteres](https://supermonster003.github.io/AutoJs6-Documentation/#/ocr)) _[`issue #8`](https://github.com/SuperMonster003/AutoJs6/issues/8)_
* `Nuevo` Módulo notice para enviar notificaciones (consulta: Documentación del proyecto > [Notificaciones](https://supermonster003.github.io/AutoJs6-Documentation/#/notice))
* `Nuevo` Módulo s13n para normalizar datos (consulta: Documentación del proyecto > [Normalización](https://supermonster003.github.io/AutoJs6-Documentation/#/s13n))
* `Nuevo` Clase Color para crear y manipular objetos de color (consulta: Documentación del proyecto > [Clase Color](https://supermonster003.github.io/AutoJs6-Documentation/#/colorType))
* `Nuevo` Método colors.setPaintColor para configurar el color de android.graphics.Paint (consulta: Documentación del proyecto > [Colores](https://supermonster003.github.io/AutoJs6-Documentation/#/color?id=m-setpaintcolor))
* `Nuevo` Función y ajuste para mantener la pantalla encendida mientras la aplicación está en primer plano
* `Nuevo` Lanzador independiente de documentación para leer la documentación de la aplicación (puede mostrarse u ocultarse en los ajustes)
* `Corrección` Problemas con la funcionalidad del método colors.toString
* `Corrección` Problemas de asignación incorrecta de los valores de color de colors.material
* `Corrección` Problemas con la funcionalidad de agregar automáticamente el prefijo de protocolo en el método app.openUrl
* `Corrección` Comportamiento anómalo de los métodos app.viewFile/editFile al no existir el archivo correspondiente en los parámetros
* `Corrección` Problema de que el callback de pickup no se llama
* `Corrección` Problemas con los selectores bounds/boundsInside/boundsContains al filtrar rectángulos nulos (por ejemplo, rectángulos con límites invertidos) _[`issue #49`](https://github.com/SuperMonster003/AutoJs6/issues/49)_
* `Corrección` Problema de que el servicio de accesibilidad tiende a fallar o tener errores de servicio (intento de reparación)
* `Corrección` Problema donde los valores negativos en la propiedad bounds mostrados en el análisis de diseño son reemplazados por comas
* `Corrección` Problema de que al cambiar el tema o el idioma al hacer clic o mantener presionado el tab de documentos de la página principal causa que la aplicación se bloquee
* `Corrección` Problema de temblor al ajustar el tamaño de la fuente con pellizco de dos dedos en el editor de texto
* `Corrección` Problemas para descargar algunas fuentes de dependencias en el script de construcción (integradas) _[`issue #40`](https://github.com/SuperMonster003/AutoJs6/issues/40)_
* `Corrección` Problema de que Tasker no puede agregar el plugin de acción de AutoJs6 (intento de reparación) _[`issue #41`](https://github.com/SuperMonster003/AutoJs6/issues/41)_
* `Corrección` Problema de que las anotaciones de ButterKnife no pueden resolver los ID de recursos en proyectos compilados con versiones JDK más altas _[`issue #48`](https://github.com/SuperMonster003/AutoJs6/issues/48)_
* `Corrección` Problemas con el uso del parámetro size en images.medianBlur según la documentación
* `Corrección` Problema de que al mostrar el nombre completo del script en el módulo engines se pierde el punto entre el nombre del archivo y su extensión
* `Corrección` Posibles errores de cálculo en la implementación interna del algoritmo de detección de distancia RGB ponderada (intento de reparación)
* `Corrección` Problemas con los métodos relacionados al flotante del módulo console antes de llamar al método show
* `Corrección` Problemas con la efectividad de los métodos como console.setSize _[`issue #50`](https://github.com/SuperMonster003/AutoJs6/issues/50)_
* `Corrección` Problemas de análisis del formato de fechas en los atributos minDate y maxDate de los controles de selección de fecha en el modo UI
* `Corrección` Problema de que aparecen dos tareas ejecutándose en el tab de "Tareas" de la página principal después de ejecutar un script rápidamente
* `Corrección` El estado del administrador de archivos podía restablecerse al volver desde otras páginas _[`issue #52`](https://github.com/SuperMonster003/AutoJs6/issues/52)_
* `Corrección` El estado de ordenación del administrador no coincidía con sus iconos
* `Mejora` El administrador muestra las fechas de modificación de archivos y carpetas
* `Mejora` El administrador recuerda el tipo de ordenación
* `Mejora` Añadir secciones de construcción del proyecto y ayuda para el desarrollo de scripts en el README.md _[`issue #33`](https://github.com/SuperMonster003/AutoJs6/issues/33)_
* `Mejora` Soporte para degradar la versión de JDK en el script de construcción de Gradle (fallback)
* `Mejora` Soporte para seleccionar automáticamente la versión adecuada de las herramientas de construcción según el tipo de plataforma y versión (limitado en cierto grado)
* `Mejora` Soporte para múltiples formas de pasar el parámetro de región en los métodos relacionados del módulo images (ver Documentos del Proyecto > [Tipos Omni](https://supermonster003.github.io/AutoJs6-Documentation/#/omniTypes?id=omniregion))
* `Mejora` Soporte para abreviaciones como pref/homepage/docs/about en los parámetros del método app.startActivity
* `Mejora` Montar métodos globales del módulo web dentro del mismo para mejorar la usabilidad (ver Documentos del Proyecto > [World Wide Web](https://supermonster003.github.io/AutoJs6-Documentation/#/web))
* `Mejora` Implementación predeterminada de algunas configuraciones comunes de WebView en el método web.newInjectableWebView
* `Mejora` Añadir métodos de conversión y herramientas en el módulo colors, junto con más constantes estáticas y nombres de colores utilizables directamente como parámetros
* `Mejora` console incorpora métodos de estilo para ventanas flotantes y configuración unificada mediante el constructor build
* `Mejora` La consola flotante permite mover la ventana arrastrando el título
* `Mejora` La consola flotante admite cierre automático con retardo al finalizar el script
* `Mejora` La consola flotante y su ventana Activity permiten ajustar el tamaño de fuente con dos dedos
* `Mejora` Soporte para parámetros de tiempo de espera (timeout) en los métodos relacionados con el módulo http
* `Dependencia` Versión localizada de Auto.js APK Builder 1.0.3
* `Dependencia` Versión localizada de MultiLevelListView 1.1
* `Dependencia` Versión localizada de Settings Compat 1.1.5
* `Dependencia` Versión localizada de Enhanced Floaty 0.31
* `Dependencia` Inclusión de MLKit Text Recognition Chinese versión 16.0.0-beta6
* `Dependencia` Actualización de Gradle 8.0-rc-1 -> 8.2-milestone-1
* `Dependencia` Actualización de Android Material 1.7.0 -> 1.8.0
* `Dependencia` Actualización de Glide 4.14.2 -> 4.15.1
* `Dependencia` Actualización de Joda Time 2.12.2 -> 2.12.5
* `Dependencia` Actualización de Android Analytics 14.0.0 -> 14.2.0
* `Dependencia` Actualización de AndroidX WebKit 1.5.0 -> 1.6.1
* `Dependencia` Actualizado AndroidX RecyclerView versión 1.2.1 -> 1.3.0
* `Dependencia` Actualización de Zip4j 2.11.2 -> 2.11.5
* `Dependencia` Actualizado JUnit Jupiter versión 5.9.2 -> 5.9.3
* `Dependencia` Actualización de AndroidX Annotation 1.5.0 -> 1.6.0
* `Dependencia` Actualización de Jackson DataBind 2.14.1 -> 2.14.2
* `Dependencia` Actualización de Desugar JDK Libs 2.0.0 -> 2.0.3

# v6.2.0

###### 2023/01/21

* `Nuevo` Rediseño y reescritura de la documentación del proyecto (parcialmente completado)
* `Nuevo` Adaptación a español, francés, ruso, árabe, japonés, coreano, inglés, chino tradicional y otros idiomas
* `Nuevo` Opciones de configuración de la ruta de trabajo con selección de ruta/historial de rutas/sugerencias inteligentes de valores predeterminados
* `Nuevo` El administrador permite ascender directorios sucesivamente hasta "Almacenamiento interno"
* `Nuevo` El administrador de archivos permite establecer cualquier directorio como ruta de trabajo rápidamente
* `Nuevo` Las actualizaciones pueden ignorarse y se gestionan los registros ignorados
* `Nuevo` El editor de texto admite ajuste de tamaño de fuente a través de pinch zoom
* `Nuevo` Selector UiSelector#idHex para filtrar por ID hexadecimal de controles (consulta: Documentación del proyecto > [Selectores](https://supermonster003.github.io/AutoJs6-Documentation/#/uiSelectorType))
* `Nuevo` Selector UiSelector#action para filtrar por acciones admitidas por controles (consulta: Documentación del proyecto > [Selectores](https://supermonster003.github.io/AutoJs6-Documentation/#/uiSelectorType))
* `Nuevo` Selectores Match como UiSelector#xxxMatch para coincidencias mediante expresiones regulares (consulta: Documentación del proyecto > [Selectores](https://supermonster003.github.io/AutoJs6-Documentation/#/uiSelectorType))
* `Nuevo` Selector UiSelector#pickup para obtener controles combinando condiciones (consulta: Documentación del proyecto > [Selectores](https://supermonster003.github.io/AutoJs6-Documentation/#/uiSelectorType)) _[`issue #22`](https://github.com/SuperMonster003/AutoJs6/issues/22)_
* `Nuevo` Método UiObject#detect para explorar controles (consulta: Documentación del proyecto > [Nodos de controles](https://supermonster003.github.io/AutoJs6-Documentation/#/uiObjectType))
* `Nuevo` Método UiObject#compass para navegar entre controles (consulta: Documentación del proyecto > [Nodos de controles](https://supermonster003.github.io/AutoJs6-Documentation/#/uiObjectType)) _[`issue #23`](https://github.com/SuperMonster003/AutoJs6/issues/23)_
* `Nuevo` Método global wait para esperar condiciones (consulta: Documentación del proyecto > [Objeto global](https://supermonster003.github.io/AutoJs6-Documentation/#/global?id=m-wait))
* `Nuevo` Métodos globales cX/cY/cYx para escalar coordenadas (consulta: Documentación del proyecto > [Objeto global](https://supermonster003.github.io/AutoJs6-Documentation/#/global?id=m-cx))
* `Nuevo` Tipo global App para enumerar aplicaciones (consulta: Documentación del proyecto > [Clase de enumeración de aplicaciones](https://supermonster003.github.io/AutoJs6-Documentation/#/appType))
* `Nuevo` Módulo i18n para gestionar varios idiomas en JavaScript (basado en banana-i18n) (consulta: Documentación del proyecto > Internacionalización)
* `Corrección` Problemas con el cambio de idioma de la aplicación que provocan parpadeo de texto y fallos de botones en algunas páginas
* `Corrección` Problema donde la barra de herramientas del proyecto no se mostraba al iniciar la aplicación con una ruta de trabajo establecida
* `Corrección` Problema donde la ruta de trabajo podría cambiar automáticamente al cambiar el idioma _[`issue #19`](https://github.com/SuperMonster003/AutoJs6/issues/19)_
* `Corrección` Retraso significativo al iniciar tareas programadas (intento de solución) _[`issue #21`](https://github.com/SuperMonster003/AutoJs6/issues/21)_
* `Corrección` Problema donde los módulos internos no funcionaban correctamente debido a la declaración de nombres de módulos JavaScript sobreescritos _[`issue #29`](https://github.com/SuperMonster003/AutoJs6/issues/29)_
* `Corrección` Problema en sistemas Android más recientes donde los iconos del panel de configuración rápida no se cerraban automáticamente al ser tocados (intento de solución) _[`issue #7`](https://github.com/SuperMonster003/AutoJs6/issues/7)_
* `Corrección` Problema de superposición de algunas páginas con la barra de notificaciones en sistemas Android más recientes
* `Corrección` En Android 10+ no funcionaban correctamente los ejemplos de configuración de color del pincel
* `Corrección` Corrección del nombre del archivo y funcionalidad de 'File Manager' en el ejemplo 'Music Manager'
* `Corrección` Problemas de desplazamiento al refrescar hacia abajo en el administrador de archivos
* `Corrección` Problemas con el módulo ui que ocasionaban errores de acceso a propiedades de componentes en scripts basados en UI
* `Corrección` Problema donde la grabación de scripts se perdía al hacer clic fuera del cuadro de diálogo de entrada de nombre de archivo
* `Corrección` Problemas con la capacidad de cambiar el tamaño del texto en documentos cuando los encabezados superaban el ancho de la pantalla
* `Corrección` Problemas con el desplazamiento horizontal en áreas de código de ejemplo dentro de la documentación
* `Corrección` Problemas con la funcionalidad de refrescar haciendo swipe down en la página de documentación (intento de solución)
* `Corrección` Problema donde la sincronización nocturna en el cajón de la página principal fallaba al inicializar la aplicación
* `Corrección` Problemas con el modo nocturno habilitado que causaba apertura forzada del modo nocturno al iniciar la aplicación
* `Corrección` Problema donde el color de tema predeterminado no aplicaba correctamente en modo nocturno
* `Corrección` Problema donde algunos textos en la configuración eran ilegibles en modo nocturno debido al color de fondo coincidente
* `Corrección` Problemas de reconocimiento de botones en la barra de navegación en sistemas Android 7.x con el modo nocturno deshabilitado
* `Corrección` Problemas con la longitud del texto del botón en la página 'Acerca de'
* `Corrección` Problemas con la superposición del texto y botones en el cajón de la página principal
* `Corrección` Problemas de sincronización en el cajón de la página principal después de cerrar los diálogos de permiso
* `Corrección` Problema donde no se mostraba el diálogo ADB Tools después de fallar al cambiar la configuración de permisos con root
* `Corrección` Problema donde la primera vez que se usa la opción de mostrar la posición del cursor con permisos root, mostraba un error de permisos
* `Corrección` Problemas con la disposición de los elementos de iconos en la página de selección de iconos
* `Corrección` Problemas de parpadeo en el editor de texto al iniciarse si el modo nocturno estaba habilitado (intento de arreglo)
* `Corrección` Problema con el valor máximo permitido al ajustar el tamaño de la fuente en el editor de texto
* `Corrección` Problemas con la incapacidad de mostrar la duración de ejecución en el registro de logs al finalizar el script en algunos sistemas Android
* `Corrección` Problemas con el botón de flotación que permanecía visible después de reiniciar la aplicación incluso después de cerrarlo
* `Corrección` Problemas con menúes desbordando la pantalla al mantener presionada una lista en el análisis de jerarquía de capas
* `Corrección` Problema de excepciones no cerradas en métodos como http.post
* `Corrección` Problema donde la información del canal Alpha se perdía en colores con canal Alpha de 0 en el método colors.toString
* `Mejora` Redireccionar clases públicas de Auto.js 4.x para lograr la máxima compatibilidad descendente posible (limitada)
* `Mejora` Fusionar todos los módulos del proyecto para evitar posibles problemas de referencia circular (eliminar temporalmente el módulo inrt)
* `Mejora` Migrar la configuración de construcción de Gradle de Groovy a KTS
* `Mejora` Agregar soporte multilingüe para mensajes de excepción de Rhino
* `Mejora` El interruptor de permisos del cajón de la página principal solo muestra mensajes cuando está activado
* `Mejora` La disposición del cajón de la página principal se adhiere directamente debajo de la barra de estado para evitar incompatibilidades de la barra de color en la parte superior
* `Mejora` Mostrar la dirección IP del dispositivo correspondiente en el cajón de la página principal después de que el cliente y servidor se conecten
* `Mejora` Compatibilidad de funciones de comprobación de actualizaciones, descarga y aviso de actualización con el sistema Android 7.x
* `Mejora` Rediseñar la página de configuración (migración a AndroidX)
* `Mejora` La página de configuración admite la presión prolongada sobre las opciones de configuración para obtener información detallada
* `Mejora` Opción "Seguir el sistema" en el modo nocturno (Android 9+)
* `Mejora` Compatibilidad de la pantalla de inicio de la aplicación con el modo nocturno
* `Mejora` Agregar más opciones de colores Material Design al tema de la aplicación
* `Mejora` Compatibilidad del color del texto de sugerencia en la caja de búsqueda de la página principal con el modo nocturno
* `Mejora` Adaptación de diálogos/texto/FAB/AppBar/elementos de listas al modo nocturno
* `Mejora` Agregar identificadores numéricos a los iconos de la aplicación para mejorar la experiencia del usuario con múltiples versiones de código abierto coexistentes
* `Mejora` Aligerar y adaptar los iconos de elementos de lista en el gestor de archivos/panel de tareas al color del tema
* `Mejora` Compatibilidad de páginas como documentos/configuración/sobre/colores del tema/análisis de diseño y menús de botones flotantes con el modo nocturno
* `Mejora` Hacer clic en el botón de análisis de diseño del botón flotante realiza directamente el análisis de rango de diseño
* `Mejora` El tema de análisis de diseño es adaptable (la ventana flotante sigue el tema de la aplicación, el panel de configuración rápida sigue el tema del sistema)
* `Mejora` Compatibilidad del diseño de páginas con la disposición RTL (Right-To-Left) en la medida de lo posible
* `Mejora` Agregar efectos de animación de iconos a la página sobre
* `Mejora` Actualización automática del año en el texto de la declaración de derechos de autor en la página sobre
* `Mejora` Después de la instalación inicial de la aplicación, determinar y establecer automáticamente un directorio de trabajo adecuado
* `Mejora` Desactivar la función de zoom a dos dedos en la página de documentos para evitar la visualización anormal del contenido
* `Mejora` Simplificar el nombre y la ruta de las tareas mostradas en los elementos de la lista del panel de tareas por ruta relativa
* `Mejora` Abreviar el texto de los botones del editor de texto para evitar desbordamiento del contenido
* `Mejora` Soporte para restaurar el tamaño de fuente predeterminado en la configuración del editor de textos
* `Mejora` Mejorar la velocidad de respuesta al hacer clic en el botón flotante
* `Mejora` Reordenar la lista de información de control de diseño según la posible frecuencia de uso
* `Mejora` Optimizar el formato de salida automáticamente al hacer clic y copiar sobre información de control de diseño según el tipo de selector
* `Mejora` ui.R y auto.R pueden obtener cómodamente el ID de recursos de AutoJs6
* `Mejora` Al seleccionar archivos usando la ventana flotante, presionar la tecla de retorno lleva al directorio superior en lugar de cerrar directamente la ventana
* `Mejora` Soporte para detección de validez numérica y conversión automática de símbolos punteados mientras se ingresa una dirección en modo cliente conectándose a la computadora
* `Mejora` Agregar protección contra sobrescritura a ciertos objetos globales y módulos integrados (consultar documentos del proyecto > Objetos globales > [Protección contra sobrescritura](https://supermonster003.github.io/AutoJs6-Documentation/#/global?id=%e8%a6%86%e5%86%99%e4%bf%9d%e6%8a%a4))
* `Mejora` importClass e importPackage admiten parámetros de cadena y parámetros de longitud variable
* `Mejora` ui.run admite la impresión de información de seguimiento de pila en caso de excepción
* `Mejora` Los métodos relacionados con el uso de aplicaciones en el módulo app admiten parámetros de tipo App y parámetros de alias de aplicación
* `Mejora` app.startActivity y otros admiten parámetros de opción de URL (ver código de ejemplo > Aplicaciones > Intención)
* `Mejora` Los métodos relacionados con la devolución de llamada asincrónica en el módulo dialogs admiten la omisión de parámetros pre-rellenos
* `Mejora` El módulo device devuelve null en lugar de lanzar una excepción cuando la obtención de IMEI o número de serie de hardware falla
* `Mejora` Aumentar el brillo del texto en el log de ventana flotante que muestra console.show para mejorar la legibilidad del contenido
* `Mejora` ImageWrapper#saveTo admite guardar archivos de imagen en rutas relativas
* `Mejora` Objeto global colors rediseñado con modos HSV/HSL y otros (consulta: Documentación del proyecto > [Colores](https://supermonster003.github.io/AutoJs6-Documentation/#/color))
* `Dependencia` Localización de la versión 1.4.3 de Android Job
* `Dependencia` Localizado Android Plugin Client SDK For Locale versión 9.0.0
* `Dependencia` Localización de GitHub API versión 1.306
* `Dependencia` Añadida la versión 1.0 de JCIP Annotations
* `Dependencia` Añadida la versión 1.5.0 de AndroidX WebKit
* `Dependencia` Añadida la versión 2.8.0 de Commons IO
* `Dependencia` Añadida la versión 2.0.0 de Desugar JDK Libs
* `Dependencia` Añadida la versión 2.13.3 de Jackson DataBind
* `Dependencia` Añadida la versión 2.1.0 de Jaredrummler Android Device Names
* `Dependencia` Añadida la versión 1.0.6 de Jaredrummler Animated SVG View
* `Dependencia` Sustitución de ColorPicker versión 2.1.7 de Jrummyapps por ColorPicker versión 1.1.0 de Jaredrummler
* `Dependencia` Actualización de Android SDK versión 32 a 33
* `Dependencia` Actualización de la versión de Gradle de 7.5-rc-1 a 8.0-rc-1
* `Dependencia` Actualización de la versión de las herramientas de construcción de Gradle de 7.4.0-alpha02 a 8.0.0-alpha09
* `Dependencia` Actualización de la versión de Kotlin Gradle Plugin de 1.6.10 a 1.8.0-RC2
* `Dependencia` Actualización de la versión de Android Material de 1.6.0 a 1.7.0
* `Dependencia` Actualización de la versión de AndroidX Annotation de 1.3.0 a 1.5.0
* `Dependencia` Actualización de la versión de AndroidX AppCompat de 1.4.1 a 1.4.2
* `Dependencia` Actualización de la versión de Android Analytics de 13.3.0 a 14.0.0
* `Dependencia` Actualización de la versión de Gson de 2.9.0 a 2.10
* `Dependencia` Actualización de la versión de Joda Time de 2.10.14 a 2.12.1
* `Dependencia` Actualización de la versión de Kotlinx Coroutines de 1.6.1-native-mt a 1.6.1
* `Dependencia` Actualización de la versión de OkHttp3 de 3.10.0 a 5.0.0-alpha.7 -> 5.0.0-alpha.9
* `Dependencia` Actualización de la versión de Zip4j de 2.10.0 a 2.11.2
* `Dependencia` Actualización de la versión de Glide de 4.13.2 a 4.14.2
* `Dependencia` Actualizado JUnit Jupiter versión 5.9.0 -> 5.9.1

# v6.1.1

###### 2022/05/31

* `Nuevo` Función de actualización de software (ver página de configuración) (no compatible con Android 7.x por el momento)
* `Corrección` Problema de lectura y escritura en almacenamiento externo en Android 10 _[`issue #17`](https://github.com/SuperMonster003/AutoJs6/issues/17)_
* `Corrección` Mantener pulsado en el editor podía bloquear la aplicación _[`issue #18`](https://github.com/SuperMonster003/AutoJs6/issues/18)_
* `Corrección` "Eliminar línea" y "Copiar línea" del menú de pulsación prolongada no funcionaban
* `Corrección` Faltaba "Pegar" en el menú de opciones del editor
* `Mejora` Algunos mensajes de excepción convertidos en recursos de cadena (en/zh)
* `Mejora` Ajuste de los botones y adición de diferenciación de color en el diálogo de contenido no guardado
* `Dependencia` Añadido GitHub API versión 1.306
* `Dependencia` Sustitución de retrofit2-rxjava2-adapter versión 1.0.0 por adapter-rxjava2 versión 2.9.0

# v6.1.0

###### 2022/05/26 - Cambio de nombre de paquete, actualiza con precaución

* `Sugerencia` Cambio del nombre del paquete de la aplicación a org.autojs.autojs6 para evitar conflictos con el nombre del paquete de la aplicación Auto.js de código abierto
* `Nuevo` Interruptor "Permiso de proyección multimedia" en el panel lateral (Root/ADB) (detección de estado experimental)
* `Nuevo` El administrador permite mostrar archivos y carpetas ocultos (consulta: Ajustes)
* `Nuevo` Función de comprobación forzada de Root (consulta: Ajustes y ejemplos)
* `Nuevo` Módulo autojs para obtener y manipular información de AutoJs6 (consulta: Ejemplos > AutoJs6)
* `Nuevo` Módulo tasks para gestionar tareas programadas (consulta: Ejemplos > Tareas)
* `Nuevo` Método console.launch para abrir la página de registros
* `Nuevo` Herramienta util.morseCode para procesar código Morse (consulta: Ejemplos > Herramientas > Código Morse)
* `Nuevo` Herramienta util.versionCodes para consultar versiones Android (consulta: Ejemplos > Herramientas > Consulta de versiones Android)
* `Nuevo` Métodos util.getClass y otros para obtener clases Java y sus nombres (consulta: Ejemplos > Herramientas > Obtener clases y nombres)
* `Nuevo` Método timers.setIntervalExt para ejecución periódica condicional (consulta: Ejemplos > Temporizadores > Ejecución periódica condicional)
* `Nuevo` Métodos colors.toInt/rgba y otros para convertir colores (consulta: Ejemplos > Imágenes y colores > Conversión básica de colores)
* `Nuevo` Métodos automator.isServiceRunning/ensureService para comprobar y garantizar la disponibilidad de la accesibilidad
* `Nuevo` Métodos automator.lockScreen y otros para las operaciones de accesibilidad incorporadas en Android 9 (consulta: Ejemplos > Accesibilidad > Novedades de Android 9)
* `Nuevo` Métodos automator.headsethook y otros para las operaciones de accesibilidad incorporadas en Android 11 (consulta: Ejemplos > Accesibilidad > Novedades de Android 11)
* `Nuevo` Método automator.captureScreen para obtener capturas mediante accesibilidad (consulta: Ejemplos > Accesibilidad > Obtener capturas de pantalla)
* `Nuevo` El método dialogs.build admite parámetros de opción como animation, linkify, etc. (ver Código de Ejemplo > Cuadros de diálogo > Personalización del cuadro de diálogo)
* `Corrección` Los parámetros de opción inputHint, itemsSelectedIndex, etc. de dialogs.build presentan un comportamiento anómalo
* `Corrección` Solución a problemas con el parámetro de callback de JsDialog#on('multi_choice')
* `Corrección` Corrección del problema donde UiObject#parent().indexInParent() siempre devolvía -1 _[`issue #16`](https://github.com/SuperMonster003/AutoJs6/issues/16)_
* `Corrección` Resolución del problema donde las promesas Thenable de Promise.resolve() podrían no ser llamadas cerca del final del script
* `Corrección` Posibles errores ortográficos en nombres de paquetes o clases (boardcast -> broadcast/auojs -> autojs)
* `Corrección` images.requestScreenCapture podía bloquear la aplicación en versiones nuevas de Android (API >= 31)
* `Corrección` Llamadas simultáneas a images.requestScreenCapture desde varias instancias de scripts podían bloquear la aplicación
* `Corrección` Solución al problema de posible congelación al llamar a new RootAutomator()
* `Mejora` RootAutomator no podrá ser instanciado sin permisos de Root
* `Mejora` Rediseño de la página 'Sobre la Aplicación y el Desarrollador'
* `Mejora` Refactorización de todos los módulos integrados de JavaScript
* `Mejora` Refactorización de todos los scripts de construcción de Gradle y adición de un script de configuración común (config.gradle)
* `Mejora` Soporte de las herramientas de construcción de Gradle para gestión automática de versiones y nombrado automático de archivos de construcción
* `Mejora` Las herramientas de construcción de Gradle ahora incluyen la tarea de agregar CRC32 al nombre de los archivos de construcción (appendDigestToReleasedFiles)
* `Mejora` shell incluye las excepciones de llamada en el resultado en lugar de lanzarlas directamente (no requiere try/catch)
* `Mejora` Reemplazo del módulo json2 por JSON integrado de Rhino
* `Mejora` auto.waitFor admite un parámetro de tiempo límite
* `Mejora` threads.start admite funciones flecha como parámetro
* `Mejora` console.trace admite un parámetro de nivel de registro (consulta: Ejemplos > Consola > Imprimir pila de llamadas)
* `Mejora` La fuente de la consola utiliza Material Color para mejorar la legibilidad en temas normales y nocturnos
* `Mejora` device.vibrate admite patrones y código Morse (consulta: Ejemplos > Dispositivo > Vibración por patrones/código Morse)
* `Mejora` Adaptación de permisos de lectura/escritura en almacenamiento externo para versiones recientes de Android (API >= 30)
* `Mejora` Guardar todas las instancias de ImageWrapper como referencias débiles y recolectarlas automáticamente al finalizar el script (experimental)
* `Dependencia` Añadida la versión 3.1.0 de CircleImageView
* `Dependencia` Actualización de Android Analytics de la versión 13.1.0 a 13.3.0
* `Dependencia` Actualización de las herramientas de construcción de Gradle de la versión 7.3.0-alpha06 a 7.4.0-alpha02
* `Dependencia` Actualización de Android Job de la versión 1.4.2 a 1.4.3
* `Dependencia` Actualización de Android Material de la versión 1.5.0 a 1.6.0
* `Dependencia` Actualización de CrashReport de la versión 2.6.6 a 4.0.4
* `Dependencia` Actualización de Glide de la versión 4.13.1 a 4.13.2
* `Dependencia` Actualización de Joda Time de la versión 2.10.13 a 2.10.14
* `Dependencia` Actualización del plugin de Gradle de Kotlin de la versión 1.6.10 a 1.6.21
* `Dependencia` Actualización de Kotlinx Coroutines de la versión 1.6.0 a 1.6.1-native-mt
* `Dependencia` Actualización de LeakCanary de la versión 2.8.1 a 2.9.1
* `Dependencia` Actualización de OkHttp3 de la versión 5.0.0-alpha.6 a 5.0.0-alpha.7
* `Dependencia` Actualización del motor Rhino de la versión 1.7.14 a 1.7.15-SNAPSHOT
* `Dependencia` Actualización de Zip4j de la versión 2.9.1 a 2.10.0
* `Dependencia` Eliminación de Groovy JSON versión 3.0.8
* `Dependencia` Eliminación de Kotlin Stdlib JDK7 versión 1.6.21

# v6.0.3

###### 2022/03/19

* `Nuevo` Soporte para cambio de idioma (aún en desarrollo)
* `Nuevo` Módulo recorder para medir tiempos (consulta: Ejemplos > Cronómetro)
* `Nuevo` La accesibilidad puede activarse automáticamente mediante "Modificar ajustes seguros", con el interruptor correspondiente en los ajustes
* `Corrección` Solución al problema del panel de configuración rápida que no se retraía automáticamente tras tocar los iconos relevantes (intento de solución) _[`issue #7`](https://github.com/SuperMonster003/AutoJs6/issues/7)_
* `Corrección` Solución al posible fallo de AutoJs6 al usar parámetros de "mostrar con fuerza" en toast
* `Corrección` Solución al posible fallo de AutoJs6 debido a información incompleta en los encabezados de datos de transmisión por Socket
* `Mejora` Activar automáticamente el servicio de accesibilidad según configuración al iniciar o reiniciar AutoJs6
* `Mejora` Intentar activar automáticamente el servicio de accesibilidad al activar el botón flotante
* `Mejora` Completar elementos de traducción al inglés en todos los archivos de recursos
* `Mejora` Ajustado el diseño del panel lateral y reducido el espacio entre entradas
* `Mejora` Añadido interruptor de estado del servicio en primer plano en el cajón de la página principal
* `Mejora` Sincronizar automáticamente el estado del interruptor cuando el cajón de la página principal se despliega
* `Mejora` Detección de estado y notificación de resultados al mostrar la posición del cursor
* `Mejora` Soporte para sistemas operativos de 64 bits (gracias a [TonyJiangWJ](https://github.com/TonyJiangWJ))
* `Mejora` Aplicar configuración de transparencia al inicializar el botón flotante (sin necesidad de clics adicionales)
* `Mejora` Detección y aviso al intentar reasignar contenido de archivos de ejemplos de código
* `Mejora` Cambio de dirección de descarga de plugins empaquetados de GitHub a JsDelivr
* `Dependencia` Añadida la versión 1.5.1 de Zeugma Solutions LocaleHelper
* `Dependencia` Actualización de las herramientas de Android SDK de la versión 31 a 32
* `Dependencia` Actualización de Kotlinx Coroutines de la versión 1.6.0-native-mt a 1.6.0
* `Dependencia` Actualización de OpenCV de la versión 3.4.3 a 4.5.4 y a 4.5.5 (gracias a [TonyJiangWJ](https://github.com/TonyJiangWJ))
* `Dependencia` Actualización de OkHttp3 de la versión 3.10.0 a 5.0.0-alpha.4 y a 5.0.0-alpha.6
* `Dependencia` Actualización de las herramientas de construcción de Gradle de la versión 7.2.0-beta01 a 7.3.0-alpha06
* `Dependencia` Actualización de Auto.js-ApkBuilder de la versión 1.0.1 a 1.0.3
* `Dependencia` Actualizado Glide Compiler versión 4.12.0 -> 4.13.1
* `Dependencia` Actualizado Gradle versión 7.4-rc-2 -> 7.4.1
* `Dependencia` Actualización de Gson de la versión 2.8.9 a 2.9.0
* `Dependencia` Degradación de la versión de Android Material de 1.6.0-alpha02 a 1.5.0

# v6.0.2

###### 2022/02/05

* `Nuevo` Método images.bilateralFilter para filtrado bilateral de imágenes
* `Corrección` Corrección del problema donde múltiples llamadas a toast solo aplicaban el último llamado
* `Corrección` toast.dismiss podía no funcionar
* `Corrección` Solución al problema donde los interruptores de modo cliente y servidor podrían no funcionar correctamente
* `Corrección` Solución al problema donde el estado de los interruptores de modo cliente y servidor no se actualizaba correctamente
* `Corrección` Corrección de la excepción de análisis del elemento text en el modo UI en Android 7.x (gracias a [TonyJiangWJ](https://github.com/TonyJiangWJ)) _[`issue #4`](https://github.com/SuperMonster003/AutoJs6/issues/4)_ _[`issue #9`](https://github.com/SuperMonster003/AutoJs6/issues/9)_
* `Mejora` Se ignoran excepciones ScriptInterruptedException lanzadas por sleep
* `Dependencia` Añadida compatibilidad con AndroidX AppCompat (Legacy) versión 1.0.2
* `Dependencia` Actualización de AndroidX AppCompat de la versión 1.4.0 a 1.4.1
* `Dependencia` Actualización de AndroidX Preference de la versión 1.1.1 a 1.2.0
* `Dependencia` Actualización del motor Rhino de la versión 1.7.14-SNAPSHOT a 1.7.14
* `Dependencia` Actualización de OkHttp3 de la versión 3.10.0 a 5.0.0-alpha.3 y a 5.0.0-alpha.4
* `Dependencia` Actualización de Android Material de la versión 1.6.0-alpha01 a 1.6.0-alpha02
* `Dependencia` Actualización de las herramientas de construcción de Gradle de la versión 7.2.0-alpha06 a 7.2.0-beta01
* `Dependencia` Actualizado Gradle versión 7.3.3 -> 7.4-rc-2

# v6.0.1

###### 2022/01/01

* `Nuevo` Soporte del complemento VSCode para clientes (LAN) y servidores (LAN/ADB) (Ref a [Auto.js Pro](https://g.pro.autojs.org/))
* `Nuevo` Módulo base64 para codificar y descodificar Base64 (Ref to [Auto.js Pro](https://g.pro.autojs.org/))
* `Nuevo` Métodos globales isInteger/isNullish/isObject/isPrimitive/isReference para comprobar tipos
* `Nuevo` Implementación de compatibilidad (polyfill) de Object.getOwnPropertyDescriptors
* `Nuevo` Implementación de compatibilidad (polyfill) de Array.prototype.flat
* `Mejora` global.sleep admite intervalos aleatorios y parámetros negativos
* `Mejora` global.toast admite duración, sustitución forzada y dismiss
* `Mejora` Globalización de objetos de paquetes (okhttp3/androidx/de)
* `Dependencia` Actualización de Android Material de la versión 1.5.0-beta01 -> 1.6.0-alpha01
* `Dependencia` Actualización de las herramientas de construcción de Gradle de la versión 7.2.0-alpha04 -> 7.2.0-alpha06
* `Dependencia` Actualización de Kotlinx Coroutines de la versión 1.5.2-native-mt -> 1.6.0-native-mt
* `Dependencia` Actualización del plugin de Gradle de Kotlin de la versión 1.6.0 -> 1.6.10
* `Dependencia` Actualizado Gradle versión 7.3 -> 7.3.3

# v6.0.0

###### 2021/12/01

* `Nuevo` Añadido botón de reinicio de la aplicación en la parte inferior del cajón de la página principal
* `Nuevo` Interruptores "Ignorar optimización de batería"/"Mostrar sobre otras aplicaciones" y otros en el panel lateral
* `Corrección` Corrección de problemas de renderizado del tema en algunos áreas después de la instalación inicial de la aplicación
* `Corrección` Corrección del problema que impide la construcción del proyecto cuando el archivo sign.property no existe
* `Corrección` Corrección de errores de almacenamiento de meses en tareas programadas únicas
* `Corrección` Corrección de problemas de color en los interruptores de la página de configuración de la aplicación que no cambian con el tema
* `Corrección` Corrección de problemas de reconocimiento del plugin de empaquetado y la URL de descarga del plugin
* `Corrección` Corrección del problema de sincronización del estado del interruptor de "ver permisos de uso" en el cajón de la página principal
* `Corrección` Corrección de fugas de memoria potenciales en TemplateMatching.fastTemplateMatching relacionadas con Mat
* `Mejora` Mejora de la compatibilidad de ViewUtil.getStatusBarHeight
* `Mejora` Eliminación del módulo de inicio de sesión de usuario del cajón de la página principal y eliminación del espacio ocupado en el diseño
* `Mejora` Eliminadas las pestañas Comunidad y Mercado y mejorada la alineación de la página principal
* `Mejora` Modificación del estado predeterminado de algunas opciones de configuración
* `Mejora` Añadido SinceDate en la página Sobre y optimización de la visualización de Copyright
* `Mejora` Actualización del módulo JSON a la versión del 12/06/2017 e integración con cycle.js
* `Mejora` Eliminación de la verificación automática de actualizaciones al iniciar la aplicación y eliminación del botón de verificación de actualizaciones
* `Mejora` Optimización del código lógico de AppOpsKt#isOpPermissionGranted
* `Mejora` Mejora de la seguridad en ResourceMonitor utilizando ReentrantLock (Ref a [TonyJiangWJ](https://github.com/TonyJiangWJ))
* `Mejora` Reemplazo de JCenter por Maven Central y otros repositorios
* `Mejora` Eliminación de archivos de biblioteca local duplicados
* `Dependencia` Localización de CrashReport versión 2.6.6
* `Dependencia` Localización de MutableTheme versión 1.0.0
* `Dependencia` Añadida AndroidX Preference versión 1.1.1
* `Dependencia` Añadido AndroidX SwipeRefreshLayout versión 1.1.0
* `Dependencia` Actualización de Android SDK de la versión 28 -> 30 -> 31
* `Dependencia` Actualización de Android Analytics de la versión 7.0.0 -> 13.1.0
* `Dependencia` Actualización de Android Annotations de la versión 4.5.2 -> 4.8.0
* `Dependencia` Actualización de las herramientas de construcción de Gradle de la versión 3.2.1 -> 4.1.0 -> 7.0.3 -> 7.2.0-alpha04
* `Dependencia` Actualización de Android Job de la versión 1.2.6 -> 1.4.2
* `Dependencia` Actualización de Android Material de la versión 1.1.0-alpha01 -> 1.5.0-beta01
* `Dependencia` Actualización de AndroidX MultiDex de la versión 2.0.0 -> 2.0.1
* `Dependencia` Actualización de Apache Commons Lang3 de la versión 3.6 -> 3.12.0
* `Dependencia` Actualizado AndroidX AppCompat versión 1.0.2 -> 1.4.0
* `Dependencia` Actualización del plugin de Gradle de ButterKnife de la versión 9.0.0-rc2 -> 10.2.1 -> 10.2.3
* `Dependencia` Actualización de ColorPicker de la versión 2.1.5 -> 2.1.7
* `Dependencia` Actualización de Espresso Core de la versión 3.1.1-alpha01 -> 3.5.0-alpha03
* `Dependencia` Actualizado EventBus versión 3.0.0 -> 3.2.0
* `Dependencia` Actualizado Glide Compiler versión 4.8.0 -> 4.12.0
* `Dependencia` Actualizado Gradle Build Tool versión 29.0.2 -> 30.0.2
* `Dependencia` Actualizado Gradle versión 4.10.2 -> 6.5 -> 7.0.2 -> 7.3
* `Dependencia` Actualización del plugin Groovy-Json de la versión 3.0.7 -> 3.0.8
* `Dependencia` Actualización de Gson de la versión 2.8.2 -> 2.8.9
* `Dependencia` Actualización de la versión de Java de 8 -> 11 -> 16
* `Dependencia` Actualización de Joda Time de la versión 2.9.9 -> 2.10.13
* `Dependencia` Actualizado JUnit versión 4.12 -> 4.13.2
* `Dependencia` Actualización del plugin de Gradle de Kotlin de la versión 1.3.10 -> 1.4.10 -> 1.6.0
* `Dependencia` Actualización de Kotlinx Coroutines de la versión 1.0.1 -> 1.5.2-native-mt
* `Dependencia` Actualización de LeakCanary de la versión 1.6.1 -> 2.7
* `Dependencia` Actualización de LicensesDialog de la versión 1.8.1 -> 2.2.0
* `Dependencia` Actualización de Material Dialogs de la versión 0.9.2.3 -> 0.9.6.0
* `Dependencia` Actualización de OkHttp3 de la versión 3.10.0 -> 5.0.0-alpha.2 -> 5.0.0-alpha.3
* `Dependencia` Actualizado ReactiveX RxJava2 RxAndroid versión 2.0.1 -> 2.1.1
* `Dependencia` Actualizado ReactiveX RxJava2 versión 2.1.2 -> 2.2.21
* `Dependencia` Actualización de Retrofit2 Converter Gson de la versión 2.3.0 -> 2.9.0
* `Dependencia` Actualización de Retrofit2 Retrofit de la versión 2.3.0 -> 2.9.0
* `Dependencia` Actualización de Zip4j de la versión 1.3.2 -> 2.9.1
* `Dependencia` Actualización de la versión del motor Rhino de 1.7.7.2 -> 1.7.13 -> 1.7.14-SNAPSHOT
* `Dependencia` Actualización de OpenCV de 3.4.3 -> 4.5.4