package controlador;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.BiFunction;

import controlador.comandos.ComandosArchivos;
import controlador.comandos.ComandosDump;
import controlador.comandos.ComandosNavegacion;
import modelo.fs.SistemaArchivos;
import modelo.seguridad.ComandosSeguridad;
import modelo.seguridad.Sesion;
import modelo.seguridad.TablaUsuarios;

public class ControladorConsola {
    private SistemaArchivos fs;
    private ComandosArchivos archivos;
    private ComandosNavegacion navegacion;
    private ComandosSeguridad seguridad;
    private ComandosDump dump;
    private TablaUsuarios usuarios;
    private Sesion sesion;
    private FormatoTerminal formato;

    public ControladorConsola() {
    }

    public ControladorConsola(SistemaArchivos fs, TablaUsuarios usuarios, Sesion sesion) {
        montar(fs, usuarios, sesion);
    }

    public String prompt() {
        if (configurandoDisco()) {
            return "format: ";
        }
        if (fs == null) {
            return "fs: ";
        }
        return sesion.usuario.nombreUsuario + "@" + fs.getSupBloques().nombreVolumen + ": ";
    }

    public boolean configurandoDisco() {
        return formato != null;
    }

    public boolean pideClaveFormato() {
        return formato != null && formato.pideClave();
    }

    public List<String> opcionesFormato() {
        return formato == null ? List.of() : formato.opciones();
    }

    public int opcionInicialFormato() {
        return formato.predeterminada() - 1;
    }

    public ControladorConsola nuevaTerminal() throws IOException {
        if (fs == null) {
            throw new IOException("Crea o abre un disco antes de agregar otra terminal.");
        }
        return new ControladorConsola(fs, usuarios, new Sesion(sesion.usuario));
    }

    public String abrirNota(String ruta) throws IOException {
        if (fs == null) {
            throw new IOException("Escribe format para crear un disco.");
        }
        if (ruta.isBlank()) {
            throw new IOException("Uso: note <archivo>");
        }
        return archivos.abrirNota(sesion, ruta);
    }

    public void cerrarNota(String contenido, boolean guardar) throws IOException {
        archivos.cerrarNota(sesion, contenido, guardar);
    }

    public String ejecutar(String linea, BiFunction<String, Boolean, String> pedir) {
        String entrada = linea.strip();
        if (configurandoDisco()) {
            return continuarFormato(entrada, pedir);
        }
        if (entrada.isEmpty()) {
            return "";
        }

        String[] partes = entrada.split("\\s+");
        String comando = partes[0];

        try {
            if (comando.equals("format")) {
                validarCantidad(partes, 1, "format");
                if (fs != null) {
                    return "Ya hay un disco abierto. Inicia otra consola para crear un disco.";
                }
                formato = new FormatoTerminal();
                return "Crear disco. Pulsa Esc para cancelar.\n" + formato.pregunta();
            }
            if (fs == null) {
                return "Escribe format para crear un disco.";
            }

            if (fs.tieneArchivoAbierto(sesion)
                    && !comando.equals("q") && !comando.equals("viewFilesOpen")
                    && !comando.equals("viewFCB") && !comando.equals("infoFS")) {
                return "Escribe q para cerrar el archivo.";
            }

            return switch (comando) {
                case "whoami" -> {
                    validarCantidad(partes, 1, "whoami");
                    yield navegacion.whoami(sesion);
                }
                case "useradd" -> {
                    validarCantidad(partes, 2, "useradd <usuario>");
                    usuarios.validarNombreUsuario(partes[1]);
                    String nombre = solicitar(pedir, "Nombre completo", false);
                    seguridad.useradd(sesion, partes[1], nombre, claveNueva(pedir));
                    yield "Usuario creado: " + partes[1];
                }
                case "groupadd" -> {
                    validarCantidad(partes, 2, "groupadd <grupo>");
                    seguridad.groupadd(sesion, partes[1]);
                    yield "Grupo creado: " + partes[1];
                }
                case "passwd" -> {
                    validarCantidad(partes, 2, "passwd <usuario>");
                    seguridad.passwd(sesion, partes[1], claveNueva(pedir));
                    yield "Contraseña actualizada.";
                }
                case "su" -> {
                    if (partes.length > 2) {
                        throw new IllegalArgumentException("Uso: su [usuario]");
                    }
                    String usuario = partes.length == 2 ? partes[1] : "root";
                    Sesion nueva = seguridad.su(usuario, solicitar(pedir, "Contraseña de " + usuario, true));
                    if (nueva == null) {
                        yield "Usuario o contraseña incorrectos.";
                    }
                    sesion.usuario = nueva.usuario;
                    sesion.idDirActual = nueva.idDirActual;
                    yield navegacion.whoami(sesion);
                }
                case "chmod" -> {
                    validarCantidad(partes, 3, "chmod <permisos> <ruta>");
                    seguridad.chmod(sesion, partes[1], partes[2]);
                    yield "Permisos actualizados.";
                }
                case "chown", "chgrp" -> {
                    boolean recursivo = partes.length > 1 && partes[1].equals("-R");
                    int indice = recursivo ? 2 : 1;
                    validarCantidad(partes, indice + 2, comando + " [-R] <nombre> <ruta>");
                    if (comando.equals("chown")) {
                        seguridad.chown(sesion, partes[indice], partes[indice + 1], recursivo);
                    } else {
                        seguridad.chgrp(sesion, partes[indice], partes[indice + 1], recursivo);
                    }
                    yield "Datos actualizados.";
                }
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
                    yield "Total de archivos abiertos: " + fs.contarAperturas()
                            + "\n" + fs.archivosAbiertos();
                }
                case "viewFCB" -> {
                    validarCantidad(partes, 2, "viewFCB <ruta>");
                    yield archivos.viewFCB(sesion, partes[1], usuarios);
                }
                case "infoFS" -> {
                    validarCantidad(partes, 1, "infoFS");
                    yield fs.infoFS();
                }
                case "dump" -> dump.dump(sesion, partes);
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
                    validarCantidad(partes, 3, "ln <nombre_enlace> <archivo_existente>");
                    archivos.ln(sesion, partes[1], partes[2]);
                    yield "Enlace creado: " + partes[1] + " -> " + partes[2];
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

    private String continuarFormato(String entrada, BiFunction<String, Boolean, String> pedir) {
        if (entrada.equals("cancelar")) {
            formato = null;
            return "Formato cancelado.";
        }
        try {
            formato.aceptar(entrada);
            if (!formato.pideClave()) {
                return formato.pregunta();
            }

            String clave = claveNueva(pedir);
            var datos = formato.configuracion();
            formato = null;
            return formatear(datos, clave);
        } catch (IOException | IllegalArgumentException error) {
            String pregunta = formato == null ? "" : "\n" + formato.pregunta();
            return "Error: " + error.getMessage() + pregunta;
        }
    }

    private String formatear(FormatoTerminal.Configuracion datos, String clave) throws IOException {
        Path ruta = datos.ruta();
        Files.createFile(ruta);
        SistemaArchivos nuevo = new SistemaArchivos();
        try {
            nuevo.format(ruta.toString(), datos.capacidad(), datos.bloque(), datos.cantidadBCA(),
                    datos.estrategia(), datos.volumen());
            TablaUsuarios usuarios = new TablaUsuarios(nuevo);
            usuarios.iniciar(clave);
            montar(nuevo, usuarios, new Sesion(usuarios.buscarUsuario("root")));
            return "Disco creado: " + ruta.toAbsolutePath();
        } catch (IOException | RuntimeException error) {
            cerrarDiscoFallido(nuevo, error);
            try {
                Files.deleteIfExists(ruta);
            } catch (IOException limpieza) {
                error.addSuppressed(limpieza);
            }
            throw error;
        }
    }

    public void abrir(Path ruta, BiFunction<String, Boolean, String> pedir) throws IOException {
        if (fs != null || !Files.isRegularFile(ruta)) {
            throw new IOException("No se puede abrir el disco: " + ruta);
        }
        String usuario = solicitar(pedir, "Usuario", false);
        String clave = solicitar(pedir, "Contraseña", true);
        SistemaArchivos existente = new SistemaArchivos();
        try {
            existente.abrir(ruta.toString());
            TablaUsuarios usuarios = new TablaUsuarios(existente);
            usuarios.cargar();
            Sesion inicio = new ComandosSeguridad(existente, usuarios).su(usuario, clave);
            if (inicio == null) {
                throw new IOException("Usuario o contraseña incorrectos.");
            }
            montar(existente, usuarios, inicio);
        } catch (IOException | RuntimeException error) {
            cerrarDiscoFallido(existente, error);
            throw error;
        }
    }

    private void montar(SistemaArchivos sistema, TablaUsuarios usuarios, Sesion inicio) {
        fs = sistema;
        this.usuarios = usuarios;
        archivos = new ComandosArchivos(sistema);
        navegacion = new ComandosNavegacion(sistema);
        seguridad = new ComandosSeguridad(sistema, usuarios);
        dump = new ComandosDump(sistema);
        sesion = inicio;
        fs.registrarSesion(sesion);
    }

    public void cerrar() throws IOException {
        if (fs != null) {
            fs.cerrarSesion(sesion);
            fs = null;
        }
    }

    private void cerrarDiscoFallido(SistemaArchivos sistema, Exception error) {
        if (sistema.getDisco() != null) {
            try {
                sistema.getDisco().cerrar();
            } catch (IOException cierre) {
                error.addSuppressed(cierre);
            }
        }
    }

    private String claveNueva(BiFunction<String, Boolean, String> pedir) {
        String clave = solicitar(pedir, "Nueva contraseña", true);
        if (!clave.equals(solicitar(pedir, "Confirma la contraseña", true))) {
            throw new IllegalArgumentException("Las contraseñas no coinciden.");
        }
        return clave;
    }

    private String solicitar(BiFunction<String, Boolean, String> pedir, String mensaje, boolean oculta) {
        String valor = pedir.apply(mensaje, oculta);
        if (valor == null) {
            throw new IllegalArgumentException("Operación cancelada.");
        }
        if (valor.isBlank()) {
            throw new IllegalArgumentException("Completa el campo: " + mensaje);
        }
        return oculta ? valor : valor.strip();
    }

    private void validarCantidad(String[] partes, int cantidad, String uso) {
        if (partes.length != cantidad) {
            throw new IllegalArgumentException("Uso: " + uso);
        }
    }
}
