package modelo.fs;

import modelo.almacenamiento.*;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;


public class SistemaArchivos {

    public static final int tamanoBloque = 512;   // bytes por bloque
    public static final int tamEntrada = 36; // bytes por entrada de directorio (id + nombre)

    private DiscoVirtual disco;
    private Bloques supBloques;
    private MapeoBits bitmap;

    public void format(String ruta, int tamanoBytes) throws IOException {
        disco = DiscoVirtual.crear(ruta, tamanoBytes, tamanoBloque);
        supBloques = new Bloques();
        supBloques.tamanoBloque = tamanoBloque;
        supBloques.totalBloques = disco.getTotalBloques();
        supBloques.inicioBitmap = 2;
        supBloques.bloquesBitmap = (supBloques.totalBloques + tamanoBloque * 8 - 1) / (tamanoBloque * 8); 

        supBloques.inicioFCB = supBloques.inicioBitmap + supBloques.bloquesBitmap;

        supBloques.totalFCB = 128;
        supBloques.bloquesFCB = supBloques.totalFCB * BCA.tamano / tamanoBloque;
        supBloques.inicioDatos = supBloques.inicioFCB + supBloques.bloquesFCB;

        supBloques.estrategia = 1; // indexada
        supBloques.fechaCreacion = System.currentTimeMillis();

        // Inicializar bitmap
        bitmap = new MapeoBits(supBloques.totalBloques);
        for (int i = 0; i < supBloques.inicioDatos; i++) {
            bitmap.ocupar(i); // bloques reservados
        }
        supBloques.bloquesLibres = bitmap.contarLibres();

                
        byte[] mbr = new byte[tamanoBloque];
        ByteBuffer.wrap(mbr).putShort((short) 0x55AA);
        disco.escribirBloque(0, mbr);

        // Tabla de FCB limpia (todos LIBRE)
        for (int i = 0; i < supBloques.bloquesFCB; i++) {

            int numero = supBloques.inicioFCB + i;
            byte[] bloque = new byte[tamanoBloque];
            disco.escribirBloque(numero, bloque);
        }

        BCA raiz = crearBCA(BCA.directorio, "/", 0, 0, 7, 5);
        agregarDirectorio(raiz, raiz.id, "."); 
        agregarDirectorio(raiz, raiz.id, ".."); 

        int userID = crearDirectorio("user", raiz.id, 0,0, 7, 5);
        crearDirectorio("root", userID, 0, 0, 7, 0);

        guardarMetadatos();

    }
    

    public void abrir(String ruta) throws IOException {

        disco = DiscoVirtual.abrir(ruta, tamanoBloque);

        supBloques = Bloques.fromBytes(disco.leerBloque(1));

        byte[] todoslosDatos = new byte[supBloques.bloquesBitmap * tamanoBloque];

        for (int i = 0; i < supBloques.bloquesBitmap; i++) {
            byte[] bloque = disco.leerBloque(supBloques.inicioBitmap + i);
            for (int j = 0; j < tamanoBloque; j++) {
                todoslosDatos[i * tamanoBloque + j] = bloque[j];
            }
        }
        bitmap = MapeoBits.fromBytes(todoslosDatos, supBloques.totalBloques);
    }

    public void guardarMetadatos() throws IOException {
        disco.escribirBloque(1, supBloques.toBytes());

        byte[] todoslosDatos = bitmap.toBytes(supBloques.bloquesBitmap * tamanoBloque);

        for (int i = 0; i < supBloques.bloquesBitmap; i++) {
            byte[] bloque = new byte[tamanoBloque];
            for (int j = 0; j < tamanoBloque; j++) {
                bloque[j] = todoslosDatos[i * tamanoBloque + j];
            }
            disco.escribirBloque(supBloques.inicioBitmap + i, bloque);
        }
    }

    // ----------------------- SECCION DE BLOQUES ------------------------------

    public int reservarBloque() throws IOException {
        int libre = bitmap.buscarLibre();
        if (libre == -1) {
            throw new IOException("No hay bloques libres");
        }
        bitmap.ocupar(libre);
        supBloques.bloquesLibres--;
        disco.escribirBloque(libre, new byte[tamanoBloque]); // limpiar bloque
        return libre;
    }

    public void liberarBloque(int bloque) throws IOException {
        if (!bitmap.estaOcupado(bloque)) {
            throw new IOException("Bloque ya estaba libre");
        }
        bitmap.liberar(bloque);
        supBloques.bloquesLibres++;
    }


    // ----------------------- SECCION DE BCA ------------------------------

    public BCA leerBCA (int id) throws IOException {
        if (id < 0 || id >= supBloques.totalFCB) {
            throw new IOException("ID de BCA invalido");
        }
        
        int pos = id * BCA.tamano;
        int bloque = supBloques.inicioFCB + pos / tamanoBloque;
        int desp = pos % tamanoBloque;

        byte[] bloqueDatos = disco.leerBloque(bloque);
        byte[] bcaBytes = new byte[BCA.tamano];
        for (int i = 0; i < BCA.tamano; i++) {
            bcaBytes[i] = bloqueDatos[desp + i];
        }

        BCA bca = BCA.fromBytes(bcaBytes);
        return bca;
    }

    public void escribirBCA (BCA bca) throws IOException {
        if (bca.id < 0 || bca.id >= supBloques.totalFCB) {
            throw new IOException("ID de BCA invalido");
        }

        int pos = bca.id * BCA.tamano;
        int bloque = supBloques.inicioFCB + pos / tamanoBloque;
        int desp = pos % tamanoBloque;

        byte[] bloqueDatos = disco.leerBloque(bloque);
        byte[] bcaBytes = bca.toBytes();
        for (int i = 0; i < BCA.tamano; i++) {
            bloqueDatos[desp + i] = bcaBytes[i];
        }
        disco.escribirBloque(bloque, bloqueDatos);
    }

    // Busca un BCA libre y lo llena
    public BCA crearBCA(byte tipo, String nombre, int propietario, int grupo, int permDueno, int permGrupo) throws IOException {
        for (int id = 0; id < supBloques.totalFCB; id++) {
            BCA bca = leerBCA(id);
            if (bca.tipo == BCA.desocupado) {
                bca.id = id;
                bca.tipo = tipo;
                bca.nombre = nombre;
                bca.propietario = propietario;
                bca.grupo = grupo;
                bca.permDueno = (byte) permDueno;
                bca.permGrupo = (byte) permGrupo;
                bca.fechaCreacion = System.currentTimeMillis();
                bca.fechaModificacion = bca.fechaCreacion;
                bca.tamano2 = 0;
                bca.bloqueIndice = -1;
                bca.abierto = false;
                escribirBCA(bca);
                return bca;
            }
        }
        throw new IOException("No hay BCA libres");
    }


    // ------------------------------ Aca el contenido de forma indexada -----------------------------

    private void liberarContenidodelBCA (BCA bca) throws IOException {
        if (bca.bloqueIndice != -1) {
            byte[] bloqueIndice = disco.leerBloque(bca.bloqueIndice);
            ByteBuffer b = ByteBuffer.wrap(bloqueIndice);
            
            for (int i = 0; i < tamanoBloque / 4; i++) {
                int bloqueDatos = b.getInt();
                if (bloqueDatos != 0) {
                    liberarBloque(bloqueDatos);
                }
            }
            liberarBloque(bca.bloqueIndice);
            bca.bloqueIndice = -1;
        } 
        return;
    }

    public void escribirContenido (BCA bca, byte[] datos) throws IOException {
        liberarContenidodelBCA(bca);

        if (datos.length == 0) {
            bca.tamano2 = 0;
        } else {
            int bloquesNecesarios = (datos.length + tamanoBloque - 1) / tamanoBloque;
            if (bloquesNecesarios > tamanoBloque / 4) {
                throw new IOException("Archivo demasiado grande para estrategia indexada");
            }

            int bloqueIndice = reservarBloque();
            ByteBuffer b = ByteBuffer.allocate(tamanoBloque);

            for (int i = 0; i < bloquesNecesarios; i++) {
                int bloqueDatos = reservarBloque();
                b.putInt(bloqueDatos);

                byte[] bloque = new byte[tamanoBloque];
                
                for (int j = 0; j < tamanoBloque; j++) {
                    int pos = i * tamanoBloque + j;
                    if (pos < datos.length) {
                        bloque[j] = datos[pos];
                    }
                }
                disco.escribirBloque(bloqueDatos, bloque);
            }
            disco.escribirBloque(bloqueIndice, b.array());
            bca.bloqueIndice = bloqueIndice;
            bca.tamano2 = datos.length;
        }

        bca.fechaModificacion = System.currentTimeMillis();
        escribirBCA(bca);
        guardarMetadatos();
    }

    public byte[] leerContenidodelBCA (BCA bca) throws IOException {
        byte[] datos = new byte[bca.tamano2];
        if (bca.bloqueIndice == -1) {
            return datos;
        }
        byte[] bloqueIndice = disco.leerBloque(bca.bloqueIndice);
        ByteBuffer b = ByteBuffer.wrap(bloqueIndice);
        
        int bloquesNecesarios = (bca.tamano2 + tamanoBloque - 1) / tamanoBloque;

        for (int i = 0; i < bloquesNecesarios; i++) {
            int bloqueDatos = b.getInt();
            byte[] bloque = disco.leerBloque(bloqueDatos);
            for (int j = 0; j < tamanoBloque; j++) {
                int pos = i * tamanoBloque + j;
                if (pos < bca.tamano2) {
                    datos[pos] = bloque[j];
                }
            }
        }
        return datos;
    }

    // ------------------------------ SECCION DE DIRECTORIOS -----------------------------

    public List<Directorios> listarDirectorios (BCA dir) throws IOException {

        ByteBuffer b = ByteBuffer.wrap(leerContenidodelBCA(dir));
        List<Directorios> lista = new ArrayList<>();
        int cantidad = dir.tamano2 / tamEntrada;

        for (int i = 0; i < cantidad; i++) {
            int id = b.getInt();
            byte[] nombreBytes = new byte[BCA.largoNombre];
            b.get(nombreBytes);
            String nombre = new String(nombreBytes).trim();
            lista.add(new Directorios(id, nombre));
        }
        return lista;
    }

    public void guardarDirectorios (BCA dir, List<Directorios> lista) throws IOException {
        ByteBuffer b = ByteBuffer.allocate(lista.size() * tamEntrada);
        for (Directorios entrada : lista) {
            b.putInt(entrada.id);
            byte[] nombreBytes = new byte[BCA.largoNombre];
            byte[] origen = entrada.nombre.getBytes();
            for (int i = 0; i < origen.length && i < BCA.largoNombre; i++) {
                nombreBytes[i] = origen[i];
            }
            b.put(nombreBytes);
        }
        escribirContenido(dir, b.array());
    }

    public void agregarDirectorio (BCA dir, int idHijo, String nombre) throws IOException {
        List<Directorios> lista = listarDirectorios(dir);
        for (Directorios entrada : lista) {
            if (entrada.nombre.equals(nombre)) {
                throw new IOException("Nombre de directorio ya existe");
            }
        }
        lista.add(new Directorios(idHijo, nombre));
        guardarDirectorios(dir, lista);
    }

    public int buscarDirectorio (BCA dir, String nombre) throws IOException {
        List<Directorios> lista = listarDirectorios(dir);
        for (Directorios entrada : lista) {
            if (entrada.nombre.equals(nombre)) {
                return entrada.id;
            }
        }
        return -1;
    }

    public int crearDirectorio (String nombre, int idPadre, int propietario, int grupo, int permDueno, int permGrupo) throws IOException {
        BCA nuevo = crearBCA(BCA.directorio, nombre, propietario, grupo, permDueno, permGrupo);
        agregarDirectorio(nuevo, nuevo.id, ".");
        agregarDirectorio(nuevo, idPadre, "..");

        BCA padre = leerBCA(idPadre);
        agregarDirectorio(padre, nuevo.id, nombre);
        return nuevo.id;
    }


    // ------------------------------ Van rutas -----------------------------

    public int resolverRuta (String ruta, int idDireccionActual) throws IOException {
        int actual = 0;
        if (ruta.startsWith("/")) {
            actual = 0; // raiz
        } else {
            actual = idDireccionActual;
        }

        for (String parte : ruta.split("/")) {
            if (parte.isEmpty() || parte.equals(".")) {
                continue;
            } 
            BCA dir = leerBCA(actual);
            if (dir.tipo != BCA.directorio) {
                return -1;
            }

            actual = buscarDirectorio(dir, parte);
            if (actual == -1) {
                return -1;
            }
        }
        return actual;
    }


    // ------------------------------ por si las moscas -----------------------------

    public Bloques getSupBloques() {
        return supBloques;
    }

    public MapeoBits getBitmap() {
        return bitmap;
    }

    public DiscoVirtual getDisco() {
        return disco;
    }


    public void cerrar() throws IOException {
        guardarMetadatos();
        disco.cerrar();
    }
}
