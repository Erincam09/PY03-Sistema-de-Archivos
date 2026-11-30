import modelo.fs.*;
import modelo.seguridad.*;

public class Main {

    public static void main(String[] args) throws Exception {
        String ruta = "prueba.fs";

        // ---- FORMAT + usuarios ----
        SistemaArchivos fs = new SistemaArchivos();
        fs.format(ruta, 1024 * 1024);

        TablaUsuarios tabla = new TablaUsuarios(fs);
        tabla.iniciar("root123");
        tabla.agregarGrupo("estudiantes");
        tabla.agregarUsuario("ccampos", "Cristian Campos", "clave1", 1);
        fs.cerrar();

        // ---- REABRIR ----
        SistemaArchivos fs2 = new SistemaArchivos();
        fs2.abrir(ruta);
        TablaUsuarios tabla2 = new TablaUsuarios(fs2);
        tabla2.cargar();

        System.out.println("Usuarios:");
        for (Usuario u : tabla2.getUsuarios()) {
            System.out.println("  " + u);
        }
        System.out.println("Grupos:");
        for (Grupo g : tabla2.getGrupos()) {
            System.out.println("  " + g);
        }

        // ---- Hash guardado (no es la clave en texto) ----
        Usuario ccampos = tabla2.buscarUsuario("ccampos");
        String hex = "";
        for (int i = 0; i < ccampos.hash.length; i++) {
            hex += String.format("%02x", ccampos.hash[i]);
        }
        System.out.println("\nHash de ccampos: " + hex);

        // ---- Login ----
        System.out.println("\nClave correcta: " + (tabla2.autenticar("ccampos", "clave1") != null));
        System.out.println("Clave mala:     " + (tabla2.autenticar("ccampos", "otra") != null));

        // ---- Cambiar clave ----
        tabla2.cambiarClave("ccampos", "nueva");
        System.out.println("Clave nueva:    " + (tabla2.autenticar("ccampos", "nueva") != null));

        // ---- Permisos ----
        BCA homeRoot = fs2.leerBCA(fs2.resolverRuta("/user/root", 0));
        BCA homeCcampos = fs2.leerBCA(fs2.resolverRuta("/user/ccampos", 0));
        Usuario root = tabla2.buscarUsuario("root");

        System.out.println("\nccampos escribe en su home: "
                + Permisos.puede(ccampos, homeCcampos, Permisos.poderEscribir));
        System.out.println("ccampos lee el home de root: "
                + Permisos.puede(ccampos, homeRoot, Permisos.poderLeer));
        System.out.println("root lee el home de ccampos: "
                + Permisos.puede(root, homeCcampos, Permisos.poderLeer));

        // ---- Sesion ----
        Sesion s = new Sesion(ccampos);
        System.out.println("\nSesion de " + s.usuario.nombreUsuario
                + " empieza en BCA " + s.idDirActual);

        fs2.cerrar();
    }
}