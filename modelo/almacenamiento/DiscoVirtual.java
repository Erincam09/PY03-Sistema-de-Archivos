package modelo.almacenamiento;

import java.io.IOException;
import java.io.RandomAccessFile;

public class DiscoVirtual {

    private RandomAccessFile archivo;
    private int tamanoBloque;   // ej. 512
    private int totalBloques;

    // Crea un disco nuevo (para el comando format)
    public static DiscoVirtual crear(String ruta, int tamanoBytes, int tamanoBloque) throws IOException {
        DiscoVirtual disco = new DiscoVirtual();
        disco.archivo = new RandomAccessFile(ruta, "rw");
        disco.archivo.setLength(tamanoBytes);          
        disco.tamanoBloque = tamanoBloque;
        disco.totalBloques = tamanoBytes / tamanoBloque;
        return disco;
    }

    // Abre un disco que ya existe (java myFileSystem miDisco.fs)
    public static DiscoVirtual abrir(String ruta, int tamanoBloque) throws IOException {
        DiscoVirtual disco = new DiscoVirtual();
        disco.archivo = new RandomAccessFile(ruta, "rw");
        disco.tamanoBloque = tamanoBloque;
        disco.totalBloques = (int) (disco.archivo.length() / tamanoBloque);
        return disco;
    }

    public byte[] leerBloque(int numero) throws IOException {
        byte[] datos = new byte[tamanoBloque];
        archivo.seek((long) numero * tamanoBloque);
        archivo.readFully(datos);
        return datos;
    }

    public void escribirBloque(int numero, byte[] datos) throws IOException {
        archivo.seek((long) numero * tamanoBloque);
        archivo.write(datos);
    }

    public int getTamanoBloque() {
         return tamanoBloque; 
    }
    public int getTotalBloques() { 
        return totalBloques; 
    }

    public void cerrar() throws IOException { 
        archivo.close(); 
    }
}