package modelo.seguridad;

import modelo.fs.BCA;

public class Permisos {

    public static final int poderLeer = 4;
    public static final int poderEscribir = 2;
    public static final int poderEjecutar = 1;

    // true si el usuario tiene ese permiso sobre el archivo o directorio
    public static boolean puede(Usuario usuario, BCA bca, int permiso) {
        if (usuario.id == 0) {
            return true;                 // root puede todo
        }

        int permisos = 0;                // si no es dueño ni del grupo, no tiene nada
        if (usuario.id == bca.propietario) {
            permisos = bca.permDueno;
        } else if (usuario.idGrupo == bca.grupo) {
            permisos = bca.permGrupo;
        }

        if ((permisos & permiso) != 0) {
            return true;
        } else {
            return false;
        }
    }
}