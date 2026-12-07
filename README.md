# Proyecto 3 · Sistema de archivos

Simulador de un sistema de archivos para el curso de Principios de Sistemas Operativos. Está desarrollado en Java y utiliza un archivo `.fs` como disco virtual.

![Captura de la consola del sistema de archivos](img/consola.png)

## Integrantes:

### 2024073710 | Erin Camacho González
### 2024122451 | David Calvo Garcia

## Estado del proyecto: [1]

## Compilación y ejecución

Desde la raíz del repositorio, con un JDK instalado y un entorno gráfico disponible hacemos:

```powershell
javac -encoding UTF-8 -d out myFileSystem.java
```

Para iniciar sin un disco, ejecuta lo siguiente y escribe `format` en la consola de la aplicación.

```powershell
java -cp out myFileSystem
```

El format permite elegir la ruta del disco, su capacidad, el tamaño de bloque, la cantidad de BCA, el nombre del volumen y la estrategia de asignación (secuencial, enlazada o indexada). Al finalizar, solicita la contraseña de `root` y crea su directorio personal.

Para abrir un disco existente e iniciar sesión, pasa la ruta del archivo como argumento.

```powershell
java -cp out myFileSystem [nombreArchivo.js]
```

## Comandos

| Área | Comandos |
| --- | --- |
| Navegación | `pwd`, `cd`, `mkdir`, `ls [-R]`, `whereis <nombre> [ruta]` |
| Archivos | `touch`, `cat`, `less` (se cierra con `q`), `note`, `mv`, `rm [-R]`, `ln <enlace> <archivo_existente>` |
| Usuarios y grupos | `whoami`, `useradd`, `groupadd`, `passwd`, `su [usuario]` |
| Permisos | `chmod <permisos> <ruta>`, `chown [-R]`, `chgrp [-R]` |
| Inspección | `infoFS`, `viewFCB <ruta>`, `viewFilesOpen`, `dump` |
| Consola | `clear`, `exit` |

Para editar un archivo, créalo con `touch ejemplo.txt` y ábrelo con `note ejemplo.txt`. Usa **Ctrl+X** para salir del editor y elige si quieres guardar los cambios.

## Inspección del disco

El usuario `root` puede usar `dump` para examinar las estructuras internas del sistema de archivos.

| Comando | Información |
| --- | --- |
| `dump mbr` | Firma y campos de la cabecera del disco virtual. |
| `dump sb` | Superbloque, estrategia de asignación y ubicación de las estructuras. |
| `dump bitmap` | Mapa de bloques libres y ocupados. |
| `dump bloque <N>` | Contenido del bloque en hexadecimal y ASCII. |
| `dump bca <N>` | Atributos, bloques asignados y, si es un directorio, sus entradas. |

Para seguir un archivo desde sus metadatos hasta su contenido en el disco, consulta su número con `viewFCB ejemplo.txt`, revisa los bloques en `dump bca <N>` y examina uno con `dump bloque <N>`.
