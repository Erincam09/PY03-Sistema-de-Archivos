package modelo.seguridad;

import modelo.fs.BCA;
import modelo.fs.Directorios;
import modelo.fs.SistemaArchivos;

import java.io.IOException;
import java.util.List;

public class ComandosSeguridad {

    private SistemaArchivos sistemaArchivos;
    private TablaUsuarios tabla;

    public ComandosSeguridad(SistemaArchivos sistemaArchivos, TablaUsuarios tabla) {
        this.sistemaArchivos = sistemaArchivos;
        this.tabla = tabla;
    }

    private void soloRoot(Sesion s) throws IOException {
        if (s.usuario.id != 0) {
            throw new IOException("Permiso denegado: solo root puede hacer esto");
        }
    }

    // Busca el BCA de una ruta o lanza error si no existe
    private BCA buscar(Sesion s, String ruta) throws IOException {
        int id = sistemaArchivos.resolverRuta(ruta, s.idDirActual);
        if (id == -1) {
            throw new IOException("No existe: " + ruta);
        }
        return sistemaArchivos.leerBCA(id);
    }

    private void soloRootODueno(Sesion s, BCA f) throws IOException {
        if (s.usuario.id != 0 && s.usuario.id != f.propietario) {
            throw new IOException("Permiso denegado: no eres el dueño");
        }
    }

    // ----------------------- Usuarios -----------------------

    public void useradd(Sesion s, String nombre, String nombreCompleto, String clave) throws IOException {
        soloRoot(s);
        tabla.agregarUsuario(nombre, nombreCompleto, clave, 0);   // grupo root por defecto
    }

    public void groupadd(Sesion s, String nombre) throws IOException {
        soloRoot(s);
        tabla.agregarGrupo(nombre);
    }

    public void passwd(Sesion s, String nombre, String claveNueva) throws IOException {
        if (s.usuario.id != 0 && !s.usuario.nombreUsuario.equals(nombre)) {
            throw new IOException("Permiso denegado: solo puedes cambiar tu propia clave");
        }
        tabla.cambiarClave(nombre, claveNueva);
    }

    // Devuelve la nueva sesion, o null si la clave es incorrecta
    public Sesion su(String nombre, String clave) {
        Usuario u = tabla.autenticar(nombre, clave);
        if (u == null) {
            return null;
        }
        return new Sesion(u);
    }

    // ----------------------- Permisos -----------------------

    // permisos viene como "75": primer digito dueño, segundo grupo
    public void chmod(Sesion s, String permisos, String ruta) throws IOException {
        if (permisos.length() != 2) {
            throw new IOException("Use dos digitos, por ejemplo 75");
        }
        int dueno = Character.getNumericValue(permisos.charAt(0));  // esto me sirvio para convertir char a int
        int grupo = Character.getNumericValue(permisos.charAt(1));  // esto me sirvio para convertir char a int
        if (dueno < 0 || dueno > 7 || grupo < 0 || grupo > 7) {
            throw new IOException("Cada digito debe estar entre 0 y 7");
        }

        BCA f = buscar(s, ruta);
        soloRootODueno(s, f);
        f.permDueno = (byte) dueno;
        f.permGrupo = (byte) grupo;
        sistemaArchivos.escribirBCA(f);
    }

    public void chown(Sesion s, String usuario, String ruta, boolean recursivo) throws IOException {
        soloRoot(s);
        Usuario nuevo = tabla.buscarUsuario(usuario);
        if (nuevo == null) {
            throw new IOException("El usuario no existe");
        }
        BCA f = buscar(s, ruta);
        cambiarDueno(f, nuevo.id, recursivo);
    }

    public void chgrp(Sesion s, String grupo, String ruta, boolean recursivo) throws IOException {
        Grupo nuevo = tabla.buscarGrupo(grupo);
        if (nuevo == null) {
            throw new IOException("El grupo no existe");
        }
        BCA f = buscar(s, ruta);
        soloRootODueno(s, f);
        cambiarGrupo(f, nuevo.id, recursivo);
    }

    // ----------------------- Recursivos -----------------------

    private void cambiarDueno(BCA f, int idUsuario, boolean recursivo) throws IOException {
        f.propietario = idUsuario;
        sistemaArchivos.escribirBCA(f);

        if (recursivo && f.tipo == BCA.directorio) {

            List<Directorios> directorios = sistemaArchivos.listarDirectorios(f);

            for (Directorios e : directorios) {
                if (e.nombre.equals(".") || e.nombre.equals("..")) {
                    continue;                       // esto aca me sirvio para evitar dar vueltas en circulo por ejemplo en /user/ccampos/.. que es /user
                }
                BCA subf = sistemaArchivos.leerBCA(e.id);
                cambiarDueno(subf, idUsuario, true);
            }
        }
    }

    private void cambiarGrupo(BCA f, int idGrupo, boolean recursivo) throws IOException {
        f.grupo = idGrupo;
        sistemaArchivos.escribirBCA(f);

        if (recursivo && f.tipo == BCA.directorio) {
            List<Directorios> directorios = sistemaArchivos.listarDirectorios(f);
            for (Directorios e : directorios) {
                if (e.nombre.equals(".") || e.nombre.equals("..")) {
                    continue;               // esto aca me sirvio para evitar dar vueltas en circulo igual
                }
                BCA subf = sistemaArchivos.leerBCA(e.id);
                cambiarGrupo(subf, idGrupo, true);
            }
        }
    }
}