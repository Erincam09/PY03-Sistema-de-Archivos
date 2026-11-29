package modelo.almacenamiento;

import java.nio.ByteBuffer;

public class Bloques {

    public static final int MAGIC = 0x4D465321; // "MFS!"

    public int tamanoBloque;
    public int totalBloques;
    public int bloquesLibres;
    public int inicioBitmap;
    public int bloquesBitmap;
    public int inicioFCB;
    public int bloquesFCB;
    public int totalFCB;
    public int inicioDatos;
    public int estrategia;      // 1 = indexada
    public long fechaCreacion;

    public byte[] toBytes() {
        ByteBuffer b = ByteBuffer.allocate(tamanoBloque);
        b.putInt(MAGIC);
        b.putInt(tamanoBloque);
        b.putInt(totalBloques);
        b.putInt(bloquesLibres);
        b.putInt(inicioBitmap);
        b.putInt(bloquesBitmap);
        b.putInt(inicioFCB);
        b.putInt(bloquesFCB);
        b.putInt(totalFCB);
        b.putInt(inicioDatos);
        b.putInt(estrategia);
        b.putLong(fechaCreacion);
        return b.array();
    }

    public static Bloques fromBytes(byte[] datos) {
        ByteBuffer b = ByteBuffer.wrap(datos);
        if (b.getInt() != MAGIC) {
            throw new IllegalArgumentException("Disco sin formato valido");
        }
        Bloques supBloques = new Bloques();
        supBloques.tamanoBloque = b.getInt();
        supBloques.totalBloques = b.getInt();
        supBloques.bloquesLibres = b.getInt();
        supBloques.inicioBitmap = b.getInt();
        supBloques.bloquesBitmap = b.getInt();
        supBloques.inicioFCB = b.getInt();
        supBloques.bloquesFCB = b.getInt();
        supBloques.totalFCB = b.getInt();
        supBloques.inicioDatos = b.getInt();
        supBloques.estrategia = b.getInt();
        supBloques.fechaCreacion = b.getLong();
        return supBloques;
    }
}