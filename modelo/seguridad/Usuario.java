package modelo.seguridad;

import java.nio.ByteBuffer;
import utils.Texto;

public class Usuario {

    public static final int largoUsuario = 16;
    public static final int largoNombreCompleto = 32;
    public static final int largoHash = 32;       // da 32 bytes
    public static final int tamano = 92;          // 4 + 16 + 32 + 32 + 4 + 4

    public int id;
    public String nombreUsuario;
    public String nombreCompleto;
    public byte[] hash = new byte[largoHash];     // contraseña, nunca en texto plano
    public int idGrupo;
    public int idHome;                            // id del BCA de su carpeta HOME

    public void escribirEn(ByteBuffer b) {
        b.putInt(id);
        b.put(Texto.aBytes(nombreUsuario, largoUsuario));
        b.put(Texto.aBytes(nombreCompleto, largoNombreCompleto));
        b.put(hash);
        b.putInt(idGrupo);
        b.putInt(idHome);
    }

    public static Usuario leerDe(ByteBuffer b) {
        Usuario u = new Usuario();
        u.id = b.getInt();

        byte[] nombre = new byte[largoUsuario];
        b.get(nombre);
        u.nombreUsuario = Texto.aTexto(nombre);

        byte[] completo = new byte[largoNombreCompleto];
        b.get(completo);
        u.nombreCompleto = Texto.aTexto(completo);

        b.get(u.hash);
        u.idGrupo = b.getInt();
        u.idHome = b.getInt();
        return u;
    }

    public String toString() {
        return "Usuario{id=" + id + ", usuario=" + nombreUsuario + ", nombre=" + nombreCompleto + ", grupo=" + idGrupo + ", home=" + idHome + "}";
    }
}