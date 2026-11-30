package modelo.seguridad;

import java.nio.ByteBuffer;
import utils.Texto;

public class Grupo {

    public static final int largoNombre = 16;
    public static final int tamano = 20;          // 4 + 16

    public int id;
    public String nombre;

    public Grupo(int id, String nombre) {
        this.id = id;
        this.nombre = nombre;
    }

    public void escribirEn(ByteBuffer b) {
        b.putInt(id);
        b.put(Texto.aBytes(nombre, largoNombre));
    }

    public static Grupo leerDe(ByteBuffer b) {
        int id = b.getInt();
        byte[] n = new byte[largoNombre];
        b.get(n);
        String nombre = Texto.aTexto(n);
        return new Grupo(id, nombre);
    }

    public String toString() {
        return "Grupo{id=" + id + ", nombre=" + nombre + "}";
    }
}