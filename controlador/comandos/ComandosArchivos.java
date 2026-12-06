package controlador.comandos;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.time.Instant;
import java.util.List;
import java.util.regex.Pattern;

import modelo.fs.BCA;
import modelo.almacenamiento.Bloques;
import modelo.fs.Directorios;
import modelo.fs.SistemaArchivos;
import modelo.seguridad.Permisos;
import modelo.seguridad.Sesion;
import modelo.seguridad.TablaUsuarios;

public class ComandosArchivos {

    private static final byte ENLACE_SIMBOLICO = BCA.enlace;
    private static final int MAX_ENLACES = 32;

    private final SistemaArchivos fs;
    private final ComandosNavegacion navegacion;

    public ComandosArchivos(SistemaArchivos fs) {
        this.fs = fs;
        this.navegacion = new ComandosNavegacion(fs);
    }

    // ----------------------- touch y cat -----------------------

    public void touch(Sesion sesion, String ruta) throws IOException {
        Destino destino = separarRuta(sesion, ruta);
        crearEntrada(sesion, destino, BCA.archivo, new byte[0]);
    }

    public String cat(Sesion sesion, String ruta) throws IOException {
        return leerTexto(archivoLegible(sesion, ruta));
    }

    // ----------------------- less -----------------------

    public String less(Sesion sesion, String ruta) throws IOException {
        if (fs.tieneArchivoAbierto(sesion)) {
            throw new IOException("Cierra el archivo actual con q.");
        }
        BCA archivo = archivoLegible(sesion, ruta);
        String contenido = leerTexto(archivo);
        fs.registrarApertura(sesion, archivo.id);
        return contenido;
    }

    public void cerrarLess(Sesion sesion) throws IOException {
        fs.registrarCierre(sesion);
    }

    public String abrirNota(Sesion sesion, String ruta) throws IOException {
        if (fs.tieneArchivoAbierto(sesion)) {
            throw new IOException("Cierra el archivo actual con q.");
        }
        BCA archivo = archivoLegible(sesion, ruta);
        verificarPermiso(sesion, archivo, Permisos.poderEscribir);
        String contenido = leerTexto(archivo);
        fs.registrarEdicion(sesion, archivo.id);
        return contenido;
    }

    public void cerrarNota(Sesion sesion, String contenido, boolean guardar) throws IOException {
        if (guardar) {
            BCA archivo = fs.leerArchivoAbierto(sesion);
            verificarPermiso(sesion, archivo, Permisos.poderEscribir);
            byte[] datos = contenido.getBytes(StandardCharsets.UTF_8);
            if (!java.util.Arrays.equals(datos, fs.leerContenidodelBCA(archivo))) {
                fs.guardarEdicion(archivo, datos);
            }
        }
        fs.registrarCierre(sesion);
    }

    public String viewFCB(Sesion sesion, String ruta, TablaUsuarios tabla) throws IOException {
        BCA entrada = resolverSinSeguirEnlace(sesion, ruta);
        verificarPermiso(sesion, entrada, Permisos.poderLeer);

        String tipo = "archivo";
        if (entrada.tipo == BCA.directorio) {
            tipo = "directorio";
        } else if (entrada.tipo == BCA.enlace) {
            tipo = "enlace";
        }

        int estrategia = fs.getSupBloques().estrategia;
        String ubicacion = "Sin bloques asignados";
        if (entrada.bloqueIndice != -1) {
            String etiqueta = estrategia == Bloques.esIndice
                    ? "Bloque índice" : "Primer bloque de datos";
            ubicacion = etiqueta + " " + entrada.bloqueIndice;
        }

        List<Integer> bloques = fs.bloquesDelBCA(entrada);
        String nota = estrategia == Bloques.esIndice ? ", el primero es el bloque índice" : "";

        String texto = "BCA: " + entrada.id
                + "\nNombre: " + entrada.nombre
                + "\nTipo: " + tipo
                + "\nPropietario: " + tabla.nombreUsuario(entrada.propietario) + " (" + entrada.propietario + ")"
                + "\nGrupo: " + tabla.nombreGrupo(entrada.grupo) + " (" + entrada.grupo + ")"
                + "\nPermisos de dueño y grupo: " + entrada.permDueno + entrada.permGrupo
                + "\nCreación: " + Instant.ofEpochMilli(entrada.fechaCreacion)
                + "\nModificación: " + Instant.ofEpochMilli(entrada.fechaModificacion)
                + "\nTamaño: " + entrada.tamano2 + " bytes"
                + "\nEstrategia de asignación: " + Bloques.nombreEstrategia(estrategia)
                + "\nUbicación: " + ubicacion
                + "\nBloques (" + bloques.size() + nota + "): " + bloques
                + "\nEstado: " + (entrada.abierto ? "Abierto" : "Cerrado");
        if (entrada.tipo == BCA.enlace) {
            texto += "\nApunta a: " + leerTexto(entrada);
        }
        return texto;
    }

    // ----------------------- whereis -----------------------

    public List<String> whereis(Sesion sesion, String nombre, String rutaInicio)
            throws IOException {
        validarNombre(nombre);
        BCA inicio = resolver(sesion, rutaInicio);

        if (inicio.tipo != BCA.directorio) {
            throw new IOException("No es un directorio: " + rutaInicio);
        }
        verificarPermiso(sesion, inicio, Permisos.poderLeer);
        verificarPermiso(sesion, inicio, Permisos.poderEjecutar);
        List<String> resultados = new ArrayList<>();
        buscarEnArbol(sesion, inicio, navegacion.rutaCompleta(inicio.id), nombre, resultados);
        return resultados;
    }

    private void buscarEnArbol(Sesion sesion, BCA directorio, String ruta, String nombre, List<String> resultados) throws IOException {
        if (!Permisos.puede(sesion.usuario, directorio, Permisos.poderLeer) || !Permisos.puede(sesion.usuario, directorio, Permisos.poderEjecutar)) {
            return;
        }

        for (Directorios entrada : fs.listarDirectorios(directorio)) {
            if (esEntradaEspecial(entrada.nombre)) {
                continue;
            }

            String rutaHijo = unirRuta(ruta, entrada.nombre);
            if (entrada.nombre.equals(nombre)) {
                resultados.add(rutaHijo);
            }

            BCA hijo = fs.leerBCA(entrada.id);
            if (hijo.tipo == BCA.directorio) {
                buscarEnArbol(sesion, hijo, rutaHijo, nombre, resultados);
            }
        }
    }

    // ----------------------- rm y rm -R -----------------------

    public void rm(Sesion sesion, String rutaOPatron, boolean recursivo) throws IOException {
        Destino destino = separarRuta(sesion, rutaOPatron);
        BCA padre = destino.padre();
        verificarEscrituraEnDirectorio(sesion, padre);
        String nombre = destino.nombre();
        List<Directorios> coincidencias = new ArrayList<>();

        if (nombre.contains("*") || nombre.contains("?")) {
            verificarPermiso(sesion, padre, Permisos.poderLeer);
            Pattern patron = compilarPatron(nombre);

            for (Directorios entrada : fs.listarDirectorios(padre)) {
                if (!esEntradaEspecial(entrada.nombre)
                        && patron.matcher(entrada.nombre).matches()) {
                    coincidencias.add(entrada);
                }
            }
        } else {
            validarNombre(nombre);
            int id = fs.buscarDirectorio(padre, nombre);
            if (id != -1) {
                coincidencias.add(new Directorios(id, nombre));
            }
        }

        if (coincidencias.isEmpty()) {
            throw new IOException("No hay coincidencias: " + rutaOPatron);
        }

        for (Directorios entrada : coincidencias) {
            revisarBorrado(sesion, fs.leerBCA(entrada.id), recursivo);
        }

        for (Directorios entrada : coincidencias) {
            fs.borrarEntrada(fs.leerBCA(padre.id), entrada);
        }
    }

    private void revisarBorrado(Sesion sesion, BCA entrada, boolean recursivo)
            throws IOException {
        if (entrada.id == 0 || entrada.id == sesion.idDirActual || fs.directorioEnUso(entrada.id)) {
            throw new IOException("No se puede borrar la raíz ni un directorio en uso.");
        }

        if (entrada.abierto) {
            throw new IOException("El archivo está abierto: " + entrada.nombre);
        }

        if (entrada.tipo != BCA.directorio) {
            return;
        }
        verificarEscrituraEnDirectorio(sesion, entrada);
        verificarPermiso(sesion, entrada, Permisos.poderLeer);

        for (Directorios hijo : fs.listarDirectorios(entrada)) {
            if (esEntradaEspecial(hijo.nombre)) {
                continue;
            }
            if (!recursivo) {
                throw new IOException("El directorio tiene contenido. Usa rm -R.");
            }

            revisarBorrado(sesion, fs.leerBCA(hijo.id), true);
        }
    }

    // ----------------------- mv -----------------------

    public void mv(Sesion sesion, String origen, String destino) throws IOException {
        Destino entradaOrigen = separarRuta(sesion, quitarBarraFinal(origen));
        validarNombre(entradaOrigen.nombre());

        BCA padreOrigen = entradaOrigen.padre();
        verificarEscrituraEnDirectorio(sesion, padreOrigen);

        int idOrigen = buscarId(padreOrigen, entradaOrigen.nombre());
        BCA entrada = fs.leerBCA(idOrigen);

        // Si el destino ya es un directorio (.., /, dir/) se mueve adentro; si no, se renombra
        BCA padreDestino;
        String nombreDestino;
        int idDestino = fs.resolverRuta(quitarBarraFinal(destino), sesion.idDirActual);
        if (idDestino != -1 && fs.leerBCA(idDestino).tipo == BCA.directorio) {
            padreDestino = fs.leerBCA(idDestino);
            nombreDestino = entradaOrigen.nombre();
        } else {
            Destino entradaDestino = separarRuta(sesion, destino);
            validarNombre(entradaDestino.nombre());
            padreDestino = entradaDestino.padre();
            nombreDestino = entradaDestino.nombre();
        }

        verificarEscrituraEnDirectorio(sesion, padreDestino);

        if (padreOrigen.id == padreDestino.id
                && entradaOrigen.nombre().equals(nombreDestino)) {
            return;
        }

        if (fs.buscarDirectorio(padreDestino, nombreDestino) != -1) {
            throw new IOException("Ya existe en el destino: " + nombreDestino);
        }

        if (entrada.tipo == BCA.directorio) {
            verificarDestinoDeDirectorio(entrada, padreDestino);
        }

        fs.moverEntrada(entrada, padreOrigen, entradaOrigen.nombre(), padreDestino, nombreDestino);
    }

    private void verificarDestinoDeDirectorio(BCA origen, BCA destino) throws IOException {
        int actual = destino.id;
        while (actual != 0) {
            if (actual == origen.id) {
                throw new IOException("El destino está dentro del directorio de origen.");
            }
            actual = buscarId(fs.leerBCA(actual), "..");
        }
    }

    // ----------------------- ln -----------------------

    // ln <nombre_enlace> <archivo_existente>: solo funciona si el usuario puede leer el archivo existente
    public void ln(Sesion sesion, String rutaEnlace, String rutaArchivo) throws IOException {
        archivoLegible(sesion, rutaArchivo);
        String rutaAbsoluta = rutaArchivo.startsWith("/") ? rutaArchivo
                : unirRuta(navegacion.rutaCompleta(sesion.idDirActual), rutaArchivo);

        Destino enlace = separarRuta(sesion, rutaEnlace);
        crearEntrada(sesion, enlace, ENLACE_SIMBOLICO, rutaAbsoluta.getBytes(StandardCharsets.UTF_8));
    }

    // ----------------------- Operaciones compartidas -----------------------

    private void crearEntrada(Sesion sesion, Destino destino, byte tipo, byte[] contenido) throws IOException {
        validarNombre(destino.nombre());
        BCA padre = destino.padre();
        verificarEscrituraEnDirectorio(sesion, padre);

        if (fs.buscarDirectorio(padre, destino.nombre()) != -1) {
            throw new IOException("Ya existe: " + destino.nombre());
        }
        BCA entrada = fs.crearBCA(tipo, destino.nombre(), sesion.usuario.id, sesion.usuario.idGrupo, 6, 4);

        try {
            if (contenido.length > 0) {
                fs.escribirContenido(entrada, contenido);
            }
            fs.agregarDirectorio(padre, entrada.id, destino.nombre());
        } catch (IOException error) {
            try {
                fs.liberarEntrada(fs.leerBCA(entrada.id));
            } catch (IOException errorAlLiberar) {
                error.addSuppressed(errorAlLiberar);
            }
            throw error;
        }
    }

    private BCA archivoLegible(Sesion sesion, String ruta) throws IOException {
        BCA archivo = resolver(sesion, ruta);
        if (archivo.tipo != BCA.archivo) {
            throw new IOException("No es un archivo: " + ruta);
        }
        verificarPermiso(sesion, archivo, Permisos.poderLeer);
        return archivo;
    }

    private String leerTexto(BCA entrada) throws IOException {
        return new String(fs.leerContenidodelBCA(entrada), StandardCharsets.UTF_8);
    }

    private int buscarId(BCA padre, String nombre) throws IOException {
        int id = fs.buscarDirectorio(padre, nombre);
        if (id == -1) {
            throw new IOException("No existe: " + nombre);
        }
        return id;
    }

    // ----------------------- Rutas y permisos -----------------------

    private record Destino(BCA padre, String nombre) {
    }

    private Destino separarRuta(Sesion sesion, String ruta) throws IOException {
        if (ruta.isBlank() || ruta.endsWith("/")) {
            throw new IOException("Ruta inválida: " + ruta);
        }

        int separador = ruta.lastIndexOf('/');
        String nombre = ruta.substring(separador + 1);
        String rutaPadre = separador < 0 ? "." : separador == 0 ? "/" : ruta.substring(0, separador);
        BCA padre = resolver(sesion, rutaPadre);
        if (padre.tipo != BCA.directorio) {
            throw new IOException("No es un directorio: " + rutaPadre);
        }
        return new Destino(padre, nombre);
    }

    private BCA resolver(Sesion sesion, String ruta) throws IOException {
        if (ruta.isBlank()) {
            throw new IOException("La ruta está vacía.");
        }
        return resolver(sesion, ruta, MAX_ENLACES);
    }

    // Igual que resolver, pero si el ultimo nombre es un enlace devuelve el enlace y no su destino
    private BCA resolverSinSeguirEnlace(Sesion sesion, String ruta) throws IOException {
        if (!ruta.isBlank() && !ruta.endsWith("/")) {
            Destino destino = separarRuta(sesion, ruta);
            verificarPermiso(sesion, destino.padre(), Permisos.poderEjecutar);
            int id = fs.buscarDirectorio(destino.padre(), destino.nombre());
            if (id != -1 && fs.leerBCA(id).tipo == ENLACE_SIMBOLICO) {
                return fs.leerBCA(id);
            }
        }
        return resolver(sesion, ruta);
    }

    private String quitarBarraFinal(String ruta) {
        while (ruta.length() > 1 && ruta.endsWith("/")) {
            ruta = ruta.substring(0, ruta.length() - 1);
        }
        return ruta;
    }

    private BCA resolver(Sesion sesion, String ruta, int enlacesRestantes) throws IOException {
        int idInicial = ruta.startsWith("/") ? 0 : sesion.idDirActual;
        BCA actual = fs.leerBCA(idInicial);
        String[] partes = ruta.split("/");

        for (int i = 0; i < partes.length; i++) {
            String parte = partes[i];
            if (parte.isEmpty()) {
                continue;
            }

            if (actual.tipo != BCA.directorio) {
                throw new IOException("No es un directorio: " + actual.nombre);
            }

            verificarPermiso(sesion, actual, Permisos.poderEjecutar);
            if (parte.equals(".")) {
                continue;
            }

            BCA hijo = fs.leerBCA(buscarId(actual, parte));
            if (hijo.tipo == ENLACE_SIMBOLICO) {
                if (enlacesRestantes == 0) {
                    throw new IOException("Demasiados enlaces al resolver: " + ruta);
                }

                verificarPermiso(sesion, hijo, Permisos.poderLeer);
                String destino = leerTexto(hijo);
                for (int siguiente = i + 1; siguiente < partes.length; siguiente++) {
                    destino = unirRuta(destino, partes[siguiente]);
                }
                return resolver(sesion, destino, enlacesRestantes - 1);
            }
            actual = hijo;
        }
        return actual;
    }

    private void verificarEscrituraEnDirectorio(Sesion sesion, BCA directorio) throws IOException {
        if (directorio.tipo != BCA.directorio) {
            throw new IOException("No es un directorio: " + directorio.nombre);
        }
        verificarPermiso(sesion, directorio, Permisos.poderEjecutar);
        verificarPermiso(sesion, directorio, Permisos.poderEscribir);
    }

    private void verificarPermiso(Sesion sesion, BCA entrada, int permiso) throws IOException {
        if (!Permisos.puede(sesion.usuario, entrada, permiso)) {
            throw new IOException("Permiso denegado: " + entrada.nombre);
        }
    }

    private void validarNombre(String nombre) throws IOException {
        if (nombre.isBlank() || !nombre.equals(nombre.trim()) || nombre.contains("/") || nombre.indexOf('\0') >= 0
                || esEntradaEspecial(nombre) || nombre.getBytes().length > BCA.largoNombre) {
            throw new IOException("Nombre inválido: " + nombre);
        }
    }

    private boolean esEntradaEspecial(String nombre) {
        return nombre.equals(".") || nombre.equals("..");
    }

    private String unirRuta(String padre, String nombre) {
        return padre.endsWith("/") ? padre + nombre : padre + "/" + nombre;
    }

    private Pattern compilarPatron(String patron) {
        StringBuilder expresion = new StringBuilder();
        for (int i = 0; i < patron.length(); i++) {
            char caracter = patron.charAt(i);
            if (caracter == '*') {
                expresion.append(".*");
            } else if (caracter == '?') {
                expresion.append('.');
            } else {
                expresion.append(Pattern.quote(String.valueOf(caracter)));
            }
        }
        return Pattern.compile(expresion.toString());
    }
}
