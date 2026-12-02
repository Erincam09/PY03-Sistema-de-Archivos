package controlador.comandos;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import modelo.fs.BCA;
import modelo.fs.Directorios;
import modelo.fs.SistemaArchivos;
import modelo.seguridad.Permisos;
import modelo.seguridad.Sesion;

public class ComandosArchivos {

    private static final byte ENLACE_SIMBOLICO = 3;
    private static final int MAX_ENLACES = 32;

    private final SistemaArchivos fs;
    private final ComandosNavegacion navegacion;
    private final Map<Sesion, Integer> archivosEnLess = new HashMap<>();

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
        if (archivosEnLess.containsKey(sesion)) {
            throw new IOException("Cierra el archivo actual con q.");
        }

        BCA archivo = archivoLegible(sesion, ruta);
        String contenido = leerTexto(archivo);
        archivosEnLess.put(sesion, archivo.id);
        return contenido;
    }

    public void cerrarLess(Sesion sesion) {
        archivosEnLess.remove(sesion);
    }

    // ----------------------- whereis -----------------------

    public List<String> whereis(Sesion sesion, String nombre, String rutaInicio)
            throws IOException {
        validarNombre(nombre);
        BCA inicio = resolver(sesion, rutaInicio, true);

        if (inicio.tipo != BCA.directorio) {
            throw new IOException("No es un directorio: " + rutaInicio);
        }

        verificarPermiso(sesion, inicio, Permisos.poderLeer);
        verificarPermiso(sesion, inicio, Permisos.poderEjecutar);

        List<String> resultados = new ArrayList<>();
        buscarEnArbol(sesion, inicio, navegacion.rutaCompleta(inicio.id),
                nombre, resultados);
        return resultados;
    }

    private void buscarEnArbol(Sesion sesion, BCA directorio, String ruta,
            String nombre, List<String> resultados)
            throws IOException {
        if (!Permisos.puede(sesion.usuario, directorio, Permisos.poderLeer)
                || !Permisos.puede(sesion.usuario, directorio,
                        Permisos.poderEjecutar)) {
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

    public void rm(Sesion sesion, String rutaOPatron, boolean recursivo)
            throws IOException {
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
            borrarEntrada(fs.leerBCA(padre.id), entrada);
        }
    }

    private void revisarBorrado(Sesion sesion, BCA entrada, boolean recursivo)
            throws IOException {
        if (entrada.id == 0 || entrada.id == sesion.idDirActual) {
            throw new IOException("No se puede borrar la raíz ni el directorio actual.");
        }

        if (archivoAbiertoEnLess(entrada.id)) {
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

    private void borrarEntrada(BCA padre, Directorios referencia)
            throws IOException {
        BCA entrada = fs.leerBCA(referencia.id);

        if (entrada.tipo == BCA.directorio) {
            for (Directorios hijo : fs.listarDirectorios(entrada)) {
                if (!esEntradaEspecial(hijo.nombre)) {
                    borrarEntrada(fs.leerBCA(entrada.id), hijo);
                }
            }
        }

        quitarEntrada(padre, referencia.nombre);
        liberarEntrada(fs.leerBCA(entrada.id));
    }

    // ----------------------- mv -----------------------

    public void mv(Sesion sesion, String origen, String destino)
            throws IOException {
        Destino entradaOrigen = separarRuta(sesion, origen);
        Destino entradaDestino = separarRuta(sesion, destino);
        validarNombre(entradaOrigen.nombre());
        validarNombre(entradaDestino.nombre());

        BCA padreOrigen = entradaOrigen.padre();
        verificarEscrituraEnDirectorio(sesion, padreOrigen);

        int idOrigen = buscarId(padreOrigen, entradaOrigen.nombre());
        BCA entrada = fs.leerBCA(idOrigen);

        BCA padreDestino = entradaDestino.padre();
        String nombreDestino = entradaDestino.nombre();
        int idDestino = fs.buscarDirectorio(padreDestino, nombreDestino);
        if (idDestino != -1
                && fs.leerBCA(idDestino).tipo == BCA.directorio) {
            padreDestino = fs.leerBCA(idDestino);
            nombreDestino = entradaOrigen.nombre();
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

        if (padreOrigen.id == padreDestino.id) {
            List<Directorios> entradas = fs.listarDirectorios(padreOrigen);
            for (Directorios referencia : entradas) {
                if (referencia.nombre.equals(entradaOrigen.nombre())) {
                    referencia.nombre = nombreDestino;
                    break;
                }
            }
            fs.guardarDirectorios(padreOrigen, entradas);
        } else {
            moverEntreDirectorios(entrada, entradaOrigen, padreDestino, nombreDestino);
        }

        entrada = fs.leerBCA(idOrigen);
        entrada.nombre = nombreDestino;
        entrada.fechaModificacion = System.currentTimeMillis();
        fs.escribirBCA(entrada);
    }

    private void moverEntreDirectorios(BCA entrada, Destino origen, BCA padreDestino, String nombreDestino)
            throws IOException {
        fs.agregarDirectorio(padreDestino, entrada.id, nombreDestino);
        boolean cambioPadre = false;
        try {
            if (entrada.tipo == BCA.directorio) {
                cambiarPadre(entrada, padreDestino.id);
                cambioPadre = true;
            }
            quitarEntrada(origen.padre(), origen.nombre());
        } catch (IOException error) {
            try {
                if (cambioPadre) {
                    cambiarPadre(fs.leerBCA(entrada.id), origen.padre().id);
                }
            } catch (IOException errorAlRestaurar) {
                error.addSuppressed(errorAlRestaurar);
            }

            try {
                quitarEntrada(fs.leerBCA(padreDestino.id), nombreDestino);
            } catch (IOException errorAlRestaurar) {
                error.addSuppressed(errorAlRestaurar);
            }
            throw error;
        }
    }

    private void cambiarPadre(BCA directorio, int nuevoPadre) throws IOException {
        List<Directorios> entradas = fs.listarDirectorios(directorio);
        for (Directorios entrada : entradas) {
            if (entrada.nombre.equals("..")) {
                entrada.id = nuevoPadre;
                fs.guardarDirectorios(directorio, entradas);
                return;
            }
        }
        throw new IOException("El directorio no tiene entrada para su padre.");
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

    public void ln(Sesion sesion, String rutaArchivo, String rutaEnlace) throws IOException {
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
                liberarEntrada(fs.leerBCA(entrada.id));
            } catch (IOException errorAlLiberar) {
                error.addSuppressed(errorAlLiberar);
            }
            throw error;
        }
    }

    private void quitarEntrada(BCA padre, String nombre) throws IOException {
        List<Directorios> entradas = fs.listarDirectorios(padre);
        if (!entradas.removeIf(entrada -> entrada.nombre.equals(nombre))) {
            throw new IOException("No existe: " + nombre);
        }
        fs.guardarDirectorios(padre, entradas);
    }

    private void liberarEntrada(BCA entrada) throws IOException {
        fs.escribirContenido(entrada, new byte[0]);
        entrada.tipo = BCA.desocupado;
        entrada.abierto = false;
        fs.escribirBCA(entrada);
    }

    private BCA archivoLegible(Sesion sesion, String ruta) throws IOException {
        BCA archivo = resolver(sesion, ruta, true);
        if (archivo.tipo != BCA.archivo) {
            throw new IOException("No es un archivo: " + ruta);
        }
        verificarPermiso(sesion, archivo, Permisos.poderLeer);
        return archivo;
    }

    private String leerTexto(BCA entrada) throws IOException {
        return new String(fs.leerContenidodelBCA(entrada), StandardCharsets.UTF_8);
    }

    private boolean archivoAbiertoEnLess(int id) {
        return archivosEnLess.containsValue(id);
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
        BCA padre = resolver(sesion, rutaPadre, true);
        if (padre.tipo != BCA.directorio) {
            throw new IOException("No es un directorio: " + rutaPadre);
        }
        return new Destino(padre, nombre);
    }

    private BCA resolver(Sesion sesion, String ruta, boolean seguirUltimoEnlace) throws IOException {
        if (ruta.isBlank()) {
            throw new IOException("La ruta está vacía.");
        }
        return resolver(sesion, ruta, seguirUltimoEnlace, MAX_ENLACES);
    }

    private BCA resolver(Sesion sesion, String ruta, boolean seguirUltimoEnlace, int enlacesRestantes)
            throws IOException {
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
            if (hijo.tipo == ENLACE_SIMBOLICO && (i < partes.length - 1 || seguirUltimoEnlace)) {
                if (enlacesRestantes == 0) {
                    throw new IOException("Demasiados enlaces al resolver: " + ruta);
                }

                verificarPermiso(sesion, hijo, Permisos.poderLeer);
                String destino = leerTexto(hijo);
                for (int siguiente = i + 1; siguiente < partes.length; siguiente++) {
                    destino = unirRuta(destino, partes[siguiente]);
                }
                return resolver(sesion, destino, seguirUltimoEnlace, enlacesRestantes - 1);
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