package controlador;

import java.io.IOException;

import controlador.comandos.ComandosArchivos;
import controlador.comandos.ComandosNavegacion;
import modelo.fs.SistemaArchivos;
import modelo.seguridad.Sesion;

public class ControladorConsola {
    private final SistemaArchivos fs;
    private final ComandosArchivos archivos;
    private final ComandosNavegacion navegacion;
    private final Sesion sesion;

    public ControladorConsola(SistemaArchivos fs, Sesion sesion) {
        this.fs = fs;
        this.archivos = new ComandosArchivos(fs);
        this.navegacion = new ComandosNavegacion(fs);
        this.sesion = sesion;
    }

    public String ejecutar(String linea) {
        String entrada = linea.strip();
        if (entrada.isEmpty()) {
            return "";
        }

        String[] partes = entrada.split("\\s+");
        String comando = partes[0];

        try {
            if (fs.tieneArchivoAbierto(sesion)
                    && !comando.equals("q") && !comando.equals("viewFilesOpen")
                    && !comando.equals("viewFCB") && !comando.equals("infoFS")) {
                return "Escribe q para cerrar el archivo.";
            }

            return switch (comando) {
                case "touch" -> {
                    validarCantidad(partes, 2, "touch <archivo>");
                    archivos.touch(sesion, partes[1]);
                    yield "Archivo creado: " + partes[1];
                }
                case "cat" -> {
                    validarCantidad(partes, 2, "cat <archivo>");
                    yield archivos.cat(sesion, partes[1]);
                }
                case "less" -> {
                    validarCantidad(partes, 2, "less <archivo>");
                    String contenido = archivos.less(sesion, partes[1]);
                    yield contenido + "\nEscribe q para cerrar.";
                }
                case "q" -> {
                    validarCantidad(partes, 1, "q");
                    if (!fs.tieneArchivoAbierto(sesion)) {
                        yield "No hay un archivo abierto con less.";
                    }
                    archivos.cerrarLess(sesion);
                    yield "Archivo cerrado.";
                }
                case "viewFilesOpen" -> {
                    validarCantidad(partes, 1, "viewFilesOpen");
                    yield "Total de aperturas: " + fs.contarAperturas();
                }
                case "viewFCB" -> {
                    validarCantidad(partes, 2, "viewFCB <ruta>");
                    yield archivos.viewFCB(sesion, partes[1]);
                }
                case "infoFS" -> {
                    validarCantidad(partes, 1, "infoFS");
                    yield fs.infoFS();
                }
                case "rm" -> {
                    boolean recursivo = partes.length > 1 && partes[1].equals("-R");
                    validarCantidad(partes, recursivo ? 3 : 2, "rm [-R] <ruta o patrón>");
                    archivos.rm(sesion, partes[recursivo ? 2 : 1], recursivo);
                    yield "Borrado completado.";
                }
                case "mv" -> {
                    validarCantidad(partes, 3, "mv <origen> <destino>");
                    archivos.mv(sesion, partes[1], partes[2]);
                    yield "Movimiento completado.";
                }
                case "whereis" -> {
                    if (partes.length != 2 && partes.length != 3) {
                        throw new IllegalArgumentException("Uso: whereis <nombre> [ruta]");
                    }
                    var rutas = archivos.whereis(sesion, partes[1],
                            partes.length == 3 ? partes[2] : ".");
                    yield rutas.isEmpty() ? "Sin coincidencias." : String.join("\n", rutas);
                }
                case "ln" -> {
                    validarCantidad(partes, 3, "ln <archivo> <enlace>");
                    archivos.ln(sesion, partes[1], partes[2]);
                    yield "Enlace creado: " + partes[2];
                }
                case "pwd" -> {
                    validarCantidad(partes, 1, "pwd");
                    yield navegacion.pwd(sesion);
                }
                case "cd" -> {
                    validarCantidad(partes, 2, "cd <ruta>");
                    navegacion.cd(sesion, partes[1]);
                    yield navegacion.pwd(sesion);
                }
                case "mkdir" -> {
                    if (partes.length < 2) {
                        throw new IllegalArgumentException("Uso: mkdir <nombre> [nombre...]");
                    }
                    navegacion.mkdir(sesion, java.util.Arrays.copyOfRange(partes, 1, partes.length));
                    yield "Directorio creado.";
                }
                case "ls" -> {
                    boolean recursivo = partes.length > 1 && partes[1].equals("-R");
                    int indiceRuta = recursivo ? 2 : 1;
                    if (partes.length > indiceRuta + 1) {
                        throw new IllegalArgumentException("Uso: ls [-R] [ruta]");
                    }
                    yield navegacion.ls(sesion,
                            partes.length > indiceRuta ? partes[indiceRuta] : ".", recursivo);
                }
                default -> "Comando desconocido: " + comando;
            };
        } catch (IOException | IllegalArgumentException error) {
            return "Error: " + error.getMessage();
        }
    }

    private void validarCantidad(String[] partes, int cantidad, String uso) {
        if (partes.length != cantidad) {
            throw new IllegalArgumentException("Uso: " + uso);
        }
    }
}
