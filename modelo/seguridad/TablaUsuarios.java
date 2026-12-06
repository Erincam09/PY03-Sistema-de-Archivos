package modelo.seguridad;

import modelo.fs.BCA;
import modelo.fs.SistemaArchivos;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;

public class TablaUsuarios {

    private SistemaArchivos sistemaArchivos;
    private int idArchivoUsuarios;
    private int idArchivoGrupos;
    private List<Usuario> usuarios = new ArrayList<>();
    private List<Grupo> grupos = new ArrayList<>();

    public TablaUsuarios(SistemaArchivos sistemaArchivos) {
        this.sistemaArchivos = sistemaArchivos;
    }

    // Se llama justo despues del format: crea /etc, los archivos y el root
    public void iniciar(String claveRoot) throws IOException {
        int idEtc = sistemaArchivos.crearDirectorio("etc", 0, 0, 0, 7, 5);
        BCA archUsuarios = sistemaArchivos.crearBCA(BCA.archivo, "usuarios", 0, 0, 7, 0);
        BCA archGrupos = sistemaArchivos.crearBCA(BCA.archivo, "grupos", 0, 0, 7, 0);

        BCA etc = sistemaArchivos.leerBCA(idEtc);
        sistemaArchivos.agregarDirectorio(etc, archUsuarios.id, "usuarios");
        sistemaArchivos.agregarDirectorio(etc, archGrupos.id, "grupos");

        idArchivoUsuarios = archUsuarios.id;
        idArchivoGrupos = archGrupos.id;

        grupos.add(new Grupo(0, "root"));
        agregarUsuario("root", "Administrador", claveRoot, 0);
    }

    // Se llama despues de abrir un disco que ya existe
    public void cargar() throws IOException {
        idArchivoUsuarios = sistemaArchivos.resolverRuta("/etc/usuarios", 0);
        idArchivoGrupos = sistemaArchivos.resolverRuta("/etc/grupos", 0);
        usuarios.clear();
        grupos.clear();

        BCA archUsuarios = sistemaArchivos.leerBCA(idArchivoUsuarios);
        byte[] contenidoUsuarios = sistemaArchivos.leerContenidodelBCA(archUsuarios);
        ByteBuffer bu = ByteBuffer.wrap(contenidoUsuarios);

        int cantidadU = archUsuarios.tamano2 / Usuario.tamano;
        for (int i = 0; i < cantidadU; i++) {
            Usuario u = Usuario.leerDe(bu);
            usuarios.add(u);
        }

        BCA archGrupos = sistemaArchivos.leerBCA(idArchivoGrupos);
        byte[] contenidoGrupos = sistemaArchivos.leerContenidodelBCA(archGrupos);
        ByteBuffer bg = ByteBuffer.wrap(contenidoGrupos);
        int cantidadG = archGrupos.tamano2 / Grupo.tamano;
        for (int i = 0; i < cantidadG; i++) {
            Grupo g = Grupo.leerDe(bg);
            grupos.add(g);
        }
    }

    private void guardar() throws IOException {
        int tamanoUsuarios = usuarios.size() * Usuario.tamano;
        ByteBuffer bu = ByteBuffer.allocate(tamanoUsuarios);
        for (Usuario u : usuarios) {
            u.escribirEn(bu);
        }

        BCA archUsuarios = sistemaArchivos.leerBCA(idArchivoUsuarios);
        sistemaArchivos.escribirContenido(archUsuarios, bu.array());

        int tamanoGrupos = grupos.size() * Grupo.tamano;
        ByteBuffer bg = ByteBuffer.allocate(tamanoGrupos);
        for (Grupo g : grupos) {
            g.escribirEn(bg);
        }
        BCA archGrupos = sistemaArchivos.leerBCA(idArchivoGrupos);
        sistemaArchivos.escribirContenido(archGrupos, bg.array());
    }

    private byte[] hacerHash(String clave) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest(clave.getBytes());
            return hash;
        } catch (Exception e) {
            throw new RuntimeException("No se pudo calcular el hash");
        }
    }

    // ----------------------- Busquedas -----------------------

    public Usuario buscarUsuario(String nombre) {
        for (Usuario u : usuarios) {
            if (u.nombreUsuario.equals(nombre)) {
                return u;
            }
        }
        return null;
    }

    public Grupo buscarGrupo(String nombre) {
        for (Grupo g : grupos) {
            if (g.nombre.equals(nombre)) {
                return g;
            }
        }
        return null;
    }

    public String nombreUsuario(int id) {
        for (Usuario u : usuarios) {
            if (u.id == id) {
                return u.nombreUsuario;
            }
        }
        return "desconocido";
    }

    public String nombreGrupo(int id) {
        for (Grupo g : grupos) {
            if (g.id == id) {
                return g.nombre;
            }
        }
        return "desconocido";
    }

    public void validarNombreUsuario(String nombre) throws IOException {
        if (nombre.isEmpty() || nombre.equals(".") || nombre.equals("..")) {
            throw new IOException("Nombre de usuario inválido");
        }
        for (int i = 0; i < nombre.length(); i++) {
            char c = nombre.charAt(i);
            if (c == '/' || Character.isWhitespace(c)) {
                throw new IOException("El nombre de usuario no puede tener espacios ni /");
            }
        }
        if (nombre.getBytes().length > Usuario.largoUsuario) {
            throw new IOException("Nombre de usuario muy largo (máximo " + Usuario.largoUsuario + " caracteres)");
        }
    }

    // ----------------------- Operaciones -----------------------

    public void agregarGrupo(String nombre) throws IOException {
        if (nombre.length() > Grupo.largoNombre) {
            throw new IOException("Nombre de grupo muy largo");
        }
        if (buscarGrupo(nombre) != null) {
            throw new IOException("El grupo ya existe");
        }
        Grupo g = new Grupo(grupos.size(), nombre);
        grupos.add(g);
        guardar();
    }

    public void agregarUsuario(String nombre, String nombreCompleto, String clave, int idGrupo) throws IOException {
        validarNombreUsuario(nombre);
        if (buscarUsuario(nombre) != null) {
            throw new IOException("El usuario ya existe");
        }

        Usuario u = new Usuario();
        u.id = usuarios.size();
        u.nombreUsuario = nombre;
        u.nombreCompleto = nombreCompleto;
        u.hash = hacerHash(clave);
        u.idGrupo = idGrupo;

        // Crea su HOME en /user/nombre (el de root ya lo creo el format)
        int idHome = sistemaArchivos.resolverRuta("/user/" + nombre, 0);
        if (idHome == -1) {
            int idUser = sistemaArchivos.resolverRuta("/user", 0);
            idHome = sistemaArchivos.crearDirectorio(nombre, idUser, u.id, idGrupo, 7, 5);
        }
        u.idHome = idHome;

        usuarios.add(u);
        guardar();
    }

    public void cambiarClave(String nombre, String claveNueva) throws IOException {
        Usuario u = buscarUsuario(nombre);
        if (u == null) {
            throw new IOException("El usuario no existe");
        }
        u.hash = hacerHash(claveNueva);
        guardar();
    }

    // Devuelve el usuario si la clave es correcta, o null si no
    public Usuario autenticar(String nombre, String clave) {
        Usuario u = buscarUsuario(nombre);
        if (u == null) {
            return null;
        }
        byte[] intento = hacerHash(clave);
        for (int i = 0; i < intento.length; i++) {
            if (intento[i] != u.hash[i]) {
                return null;
            }
        }
        return u;
    }

}