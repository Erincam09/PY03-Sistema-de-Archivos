package modelo.fs;

import java.nio.ByteBuffer;

public class BCA {

    public static final int tamano = 128;       // bytes por BCA
    public static final int largoNombre = 32;

    public static final byte desocupado = 0;
    public static final byte archivo = 1;
    public static final byte directorio = 2;
    public static final byte enlace = 3;

    public int id;
    public byte tipo = desocupado;
    public String nombre = "";
    public int propietario;      // id del usuario
    public int grupo;            // id del grupo
    public byte permDueno;       // 0 a 7
    public byte permGrupo;       // 0 a 7
    public long fechaCreacion;
    public long fechaModificacion;
    public int tamano2;           // en bytes
    public int bloqueIndice;     // bloque que lista los bloques de datos (-1 si no tiene)
    public boolean abierto;
    public int aperturas;        // cantidad de sesiones que tienen abierto el archivo

    public byte[] toBytes() {
        ByteBuffer b = ByteBuffer.allocate(tamano);
        b.putInt(id);
        b.put(tipo);

        byte[] n = new byte[largoNombre];
        byte[] origen = nombre.getBytes();
        for (int i = 0; i < origen.length && i < largoNombre; i++) {
            n[i] = origen[i];
        }
        b.put(n);

        b.putInt(propietario);
        b.putInt(grupo);
        b.put(permDueno);
        b.put(permGrupo);
        b.putLong(fechaCreacion);
        b.putLong(fechaModificacion);
        b.putInt(tamano2);
        b.putInt(bloqueIndice);
        if(abierto) {
            b.put((byte) 1);
        } else {
            b.put((byte) 0);
        }
        b.putInt(aperturas);
        return b.array();
    }

    public static BCA fromBytes(byte[] datos) {
        ByteBuffer b = ByteBuffer.wrap(datos);
        BCA f = new BCA();
        f.id = b.getInt();
        f.tipo = b.get();

        byte[] n = new byte[largoNombre];
        b.get(n);
        f.nombre = new String(n).trim();   // trim quita los ceros de relleno

        f.propietario = b.getInt();
        f.grupo = b.getInt();
        f.permDueno = b.get();
        f.permGrupo = b.get();
        f.fechaCreacion = b.getLong();
        f.fechaModificacion = b.getLong();
        f.tamano2 = b.getInt();
        f.bloqueIndice = b.getInt();
        f.abierto = b.get() == 1;
        f.aperturas = b.getInt();
        return f;
    }

    
    public String toString() {
        return "BCA{id=" + id + ", tipo=" + tipo + ", nombre=" + nombre
             + ", dueno=" + propietario + ", perm=" + permDueno + permGrupo
             + ", tamano=" + tamano2 + ", bloqueIndice=" + bloqueIndice + "}";
    }
}
