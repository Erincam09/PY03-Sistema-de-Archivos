package controlador.comandos;

import modelo.fs.BCA;
import modelo.fs.Directorios;
import modelo.fs.SistemaArchivos;
import modelo.seguridad.Permisos;
import modelo.seguridad.Sesion;

import java.io.IOException;

public class ComandosNavegacion {

    private SistemaArchivos fs;

    public ComandosNavegacion(SistemaArchivos fs) {
        this.fs = fs;
    }

    // ----------------------- whoami -----------------------

    public String whoami(Sesion s) {
        return "username: " + s.usuario.nombreUsuario + "\n" + "Full name: " + s.usuario.nombreCompleto;
    }

    // ----------------------- pwd -----------------------

    // Arma la ruta subiendo por ".." hasta llegar a la raiz
    public String rutaCompleta(int id) throws IOException {
        String ruta = "";
        while (id != 0) {
            BCA dir = fs.leerBCA(id);
            ruta = "/" + dir.nombre + ruta;
            id = fs.buscarDirectorio(dir, "..");
        }
        if (ruta.isEmpty()) {
            return "/";
        }
        return ruta;
    }

    public String pwd(Sesion s) throws IOException {
        return rutaCompleta(s.idDirActual);
    }

    // ----------------------- cd -----------------------

    public void cd(Sesion s, String ruta) throws IOException {
        int id = fs.resolverRuta(ruta, s.idDirActual);
        if (id == -1) {
            throw new IOException("No existe: " + ruta);
        }
        BCA destino = fs.leerBCA(id);
        if (destino.tipo != BCA.directorio) {
            throw new IOException("No es un directorio: " + ruta);
        }
        if (!Permisos.puede(s.usuario, destino, Permisos.poderEjecutar)) {
            throw new IOException("Permiso denegado: " + ruta);
        }
        s.idDirActual = id;
    }

    // ----------------------- mkdir -----------------------

    public void mkdir(Sesion s, String[] nombres) throws IOException {
        BCA padre = fs.leerBCA(s.idDirActual);
        if (!Permisos.puede(s.usuario, padre, Permisos.poderEscribir)) {
            throw new IOException("Permiso denegado: no puedes escribir aqui");
        }

        for (String nombre : nombres) {
            if (nombre.contains("/")) {
                throw new IOException("Nombre invalido: " + nombre);
            }
            if (nombre.length() > BCA.largoNombre) {
                throw new IOException("Nombre muy largo: " + nombre);
            }
            if (fs.buscarDirectorio(padre, nombre) != -1) {
                throw new IOException("Ya existe: " + nombre);
            }
            fs.crearDirectorio(nombre, padre.id, s.usuario.id, s.usuario.idGrupo, 7, 5);
            padre = fs.leerBCA(s.idDirActual);   // el padre cambio, se vuelve a leer
        }
    }

    // ----------------------- ls -----------------------

    public String ls(Sesion s, String ruta, boolean recursivo) throws IOException {
        int id = fs.resolverRuta(ruta, s.idDirActual);
        if (id == -1) {
            throw new IOException("No existe: " + ruta);
        }
        BCA f = fs.leerBCA(id);

        if (f.tipo != BCA.directorio) {
            return "[A] " + f.nombre;
        }

        StringBuilder texto = new StringBuilder();
        listar(s, f, recursivo, texto);
        return texto.toString();
    }

    private void listar(Sesion s, BCA dir, boolean recursivo, StringBuilder texto) throws IOException {
        if (!Permisos.puede(s.usuario, dir, Permisos.poderLeer)) {
            throw new IOException("Permiso denegado: " + dir.nombre);
        }

        if (recursivo) {
            texto.append(rutaCompleta(dir.id)).append(":\n");
        }

        for (Directorios e : fs.listarDirectorios(dir)) {
            if (e.nombre.equals(".") || e.nombre.equals("..")) {
                continue;
            }
            BCA hijo = fs.leerBCA(e.id);
            if (hijo.tipo == BCA.directorio) {
                texto.append("[D] ");
            } else {
                texto.append("[A] ");
            }
            texto.append(e.nombre).append("\n");
        }

        if (recursivo) {
            texto.append("\n");
            for (Directorios e : fs.listarDirectorios(dir)) {
                if (e.nombre.equals(".") || e.nombre.equals("..")) {
                    continue;
                }
                BCA hijo = fs.leerBCA(e.id);
                if (hijo.tipo == BCA.directorio) {
                    listar(s, hijo, true, texto);
                }
            }
        }
    }
}