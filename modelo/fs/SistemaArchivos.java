package modelo.fs;

import modelo.almacenamiento.Bloques;
import modelo.almacenamiento.DiscoVirtual;
import modelo.almacenamiento.MapeoBits;
import utils.Texto;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import modelo.seguridad.Sesion;

public class SistemaArchivos {

    public static final int tamEntrada = 36;   // bytes por entrada de directorio (id + nombre)

    private int tamanoBloque;                  // ahora sale del format / del MBR
    private DiscoVirtual disco;
    private Bloques supBloques;
    private MapeoBits bitmap;
    private final Map<Sesion, Integer> archivosPorSesion = new LinkedHashMap<>();
    private final Set<Sesion> sesionesEditando = new HashSet<>();
    private final Set<Sesion> sesiones = new HashSet<>();

    public void registrarSesion(Sesion sesion) {
        sesiones.add(sesion);
    }

    public void cerrarSesion(Sesion sesion) throws IOException {
        registrarCierre(sesion);
        if (sesiones.size() == 1 && sesiones.contains(sesion)) {
            cerrar();
        }
        sesiones.remove(sesion);
    }

    public boolean directorioEnUso(int id) {
        for (Sesion sesion : sesiones) {
            if (sesion.idDirActual == id) {
                return true;
            }
        }
        return false;
    }

    // ----------------------- FORMAT / ABRIR ------------------------------

    public void format(String ruta, int tamanoBytes, int tamBloque, int totalFCB, int estrategia, String nombreVolumen) throws IOException {

        // Validaciones de lo que el usuario configura
        if (estrategia < Bloques.esSecuencial || estrategia > Bloques.esIndice) {
            throw new IOException("Estrategia invalida (1=secuencial, 2=lista, 3=indice)");
        }
        if (totalFCB < 16 || totalFCB > 1024) {
            throw new IOException("La cantidad de BCA debe estar entre 16 y 1024");
        }
        if (nombreVolumen.length() > Bloques.largoNombre) {
            throw new IOException("Nombre de volumen muy largo");
        }

        supBloques = distribuirBloques(tamanoBytes, tamBloque, totalFCB);
        tamanoBloque = tamBloque;
        supBloques.estrategia = estrategia;
        supBloques.fechaCreacion = System.currentTimeMillis();
        supBloques.nombreVolumen = nombreVolumen;

        disco = DiscoVirtual.crear(ruta, tamanoBytes, tamanoBloque);

        // Bitmap: los bloques del sistema quedan ocupados
        bitmap = new MapeoBits(supBloques.totalBloques);
        for (int i = 0; i < supBloques.inicioDatos; i++) {
            bitmap.ocupar(i);
        }
        supBloques.bloquesLibres = bitmap.contarLibres();

        // MBR: firma, tamano de bloque, total de bloques, donde esta el superbloque y nombre
        ByteBuffer mbr = ByteBuffer.allocate(tamanoBloque);
        mbr.putShort((short) 0x55AA);
        mbr.putInt(tamanoBloque);
        mbr.putInt(supBloques.totalBloques);
        mbr.putInt(1);
        mbr.put(Texto.aBytes(nombreVolumen, Bloques.largoNombre));
        disco.escribirBloque(0, mbr.array());

        // Tabla de BCA limpia (todos desocupados)
        for (int i = 0; i < supBloques.bloquesFCB; i++) {
            int numero = supBloques.inicioFCB + i;
            byte[] bloque = new byte[tamanoBloque];
            disco.escribirBloque(numero, bloque);
        }

        BCA raiz = crearBCA(BCA.directorio, "/", 0, 0, 7, 5);
        agregarDirectorio(raiz, raiz.id, ".");
        agregarDirectorio(raiz, raiz.id, "..");

        int userID = crearDirectorio("user", raiz.id, 0, 0, 7, 5);
        crearDirectorio("root", userID, 0, 0, 7, 0);

        guardarMetadatos();
    }

    public static void validarCapacidad(int capacidad, int bloque, int cantidadBCA) throws IOException {
        distribuirBloques(capacidad, bloque, cantidadBCA);
    }

    private static Bloques distribuirBloques(int capacidad, int bloque, int cantidadBCA)
            throws IOException {
        if (bloque < BCA.tamano) {
            throw new IOException("El tamaño de bloque debe ser de al menos " + BCA.tamano + " bytes.");
        }
        Bloques distribucion = new Bloques();
        distribucion.tamanoBloque = bloque;
        distribucion.totalBloques = capacidad / bloque;
        distribucion.inicioBitmap = 2;
        long bitsPorBloque = (long) bloque * Byte.SIZE;
        distribucion.bloquesBitmap = (int) ((distribucion.totalBloques + bitsPorBloque - 1) / bitsPorBloque);
        distribucion.inicioFCB = distribucion.inicioBitmap + distribucion.bloquesBitmap;
        distribucion.totalFCB = cantidadBCA;
        distribucion.bloquesFCB = (int) ((cantidadBCA * (long) BCA.tamano + bloque - 1) / bloque);
        distribucion.inicioDatos = distribucion.inicioFCB + distribucion.bloquesFCB;
        if (distribucion.totalBloques < distribucion.inicioDatos + 20) {
            throw new IOException("La capacidad es insuficiente para esa configuración.");
        }
        return distribucion;
    }

    public void abrir(String ruta) throws IOException {

        // El tamano de bloque esta en el MBR, que siempre empieza en el byte 0.
        // Se lee con 512 (el minimo posible) y luego se abre con el tamano real.
        DiscoVirtual temporal = DiscoVirtual.abrir(ruta, 512);
        ByteBuffer mbr = ByteBuffer.wrap(temporal.leerBloque(0));
        temporal.cerrar();

        if (mbr.getShort() != (short) 0x55AA) {
            throw new IOException("El archivo no es un disco valido (MBR sin firma)");
        }
        tamanoBloque = mbr.getInt();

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
        limpiarAperturas();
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

    public String infoFS() {
        int usados = supBloques.totalBloques - supBloques.bloquesLibres;
        return "Nombre del FileSystem: " + supBloques.nombreVolumen + "\n" + "Estrategia: " + Bloques.nombreEstrategia(supBloques.estrategia) + "\n" + "Tamano de bloque: " + tamanoBloque + " bytes\n"
             + "Tamano: " + (supBloques.totalBloques * tamanoBloque / 1024) + " KB\n" + "Espacio utilizado: " + (usados * tamanoBloque / 1024) + " KB\n"   + "Disponible: " + (supBloques.bloquesLibres * tamanoBloque / 1024) + " KB";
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

    // Marca un bloque concreto como ocupado (para la asignacion secuencial)
    private void ocuparBloque(int bloque) {
        bitmap.ocupar(bloque);
        supBloques.bloquesLibres--;
    }

    public void liberarBloque(int bloque) throws IOException {
        if (!bitmap.estaOcupado(bloque)) {
            throw new IOException("Bloque ya estaba libre");
        }
        bitmap.liberar(bloque);
        supBloques.bloquesLibres++;
    }

    // ----------------------- SECCION DE BCA ------------------------------

    public boolean tieneArchivoAbierto(Sesion sesion) {
        return archivosPorSesion.containsKey(sesion);
    }

    public BCA leerArchivoAbierto(Sesion sesion) throws IOException {
        Integer id = archivosPorSesion.get(sesion);
        if (id == null) {
            throw new IOException("No hay un archivo abierto.");
        }
        return leerBCA(id);
    }

    public void registrarApertura(Sesion sesion, int id) throws IOException {
        if (tieneArchivoAbierto(sesion)) {
            throw new IOException("Cierra el archivo actual con q.");
        }
        BCA archivo = leerBCA(id);
        archivo.aperturas++;
        archivo.abierto = true;
        escribirBCA(archivo);
        archivosPorSesion.put(sesion, id);
    }

    public void registrarEdicion(Sesion sesion, int id) throws IOException {
        for (Sesion editando : sesionesEditando) {
            if (archivosPorSesion.get(editando) == id) {
                throw new IOException("El archivo ya está abierto en note.");
            }
        }
        registrarApertura(sesion, id);
        sesionesEditando.add(sesion);
    }

    public void registrarCierre(Sesion sesion) throws IOException {
        Integer id = archivosPorSesion.get(sesion);
        if (id != null) {
            BCA archivo = leerBCA(id);
            archivo.aperturas--;
            archivo.abierto = archivo.aperturas > 0;
            escribirBCA(archivo);
            archivosPorSesion.remove(sesion);
            sesionesEditando.remove(sesion);
        }
    }

    public int contarAperturas() throws IOException {
        int total = 0;
        for (int id = 0; id < supBloques.totalFCB; id++) {
            total += leerBCA(id).aperturas;
        }
        return total;
    }

    // Una fila por sesion con archivo abierto: usuario, id del BCA, archivo y modo (less o note)
    public String archivosAbiertos() throws IOException {
        StringBuilder texto = new StringBuilder();
        texto.append(String.format("%-16s %-5s %-32s %s", "Usuario", "BCA", "Archivo", "Modo"));
        for (Sesion sesion : archivosPorSesion.keySet()) {
            BCA archivo = leerBCA(archivosPorSesion.get(sesion));
            String modo = "less";
            if (sesionesEditando.contains(sesion)) {
                modo = "note";
            }
            texto.append("\n").append(String.format("%-16s %-5d %-32s %s",
                    sesion.usuario.nombreUsuario, archivo.id, archivo.nombre, modo));
        }
        return texto.toString();
    }

    private void limpiarAperturas() throws IOException {
        for (int id = 0; id < supBloques.totalFCB; id++) {
            BCA archivo = leerBCA(id);
            if (archivo.abierto || archivo.aperturas != 0) {
                archivo.abierto = false;
                archivo.aperturas = 0;
                escribirBCA(archivo);
            }
        }
        archivosPorSesion.clear();
        sesionesEditando.clear();
    }

    public BCA leerBCA(int id) throws IOException {
        if (id < 0 || id >= supBloques.totalFCB) {
            throw new IOException("ID de BCA invalido");
        }

        int pos = id * BCA.tamano;
        int bloque = supBloques.inicioFCB + pos / tamanoBloque;
        int desp = pos % tamanoBloque;

        byte[] bloqueDatos = disco.leerBloque(bloque);
        byte[] bcaBytes = new byte[BCA.tamano];
        int primeraParte = Math.min(BCA.tamano, tamanoBloque - desp);
        System.arraycopy(bloqueDatos, desp, bcaBytes, 0, primeraParte);
        if (primeraParte < BCA.tamano) {
            byte[] bloqueSiguiente = disco.leerBloque(bloque + 1);
            System.arraycopy(bloqueSiguiente, 0, bcaBytes, primeraParte, BCA.tamano - primeraParte);
        }
        return BCA.fromBytes(bcaBytes);
    }

    public void escribirBCA(BCA bca) throws IOException {
        if (bca.id < 0 || bca.id >= supBloques.totalFCB) {
            throw new IOException("ID de BCA invalido");
        }

        int pos = bca.id * BCA.tamano;
        int bloque = supBloques.inicioFCB + pos / tamanoBloque;
        int desp = pos % tamanoBloque;

        byte[] bloqueDatos = disco.leerBloque(bloque);
        byte[] bcaBytes = bca.toBytes();
        int primeraParte = Math.min(BCA.tamano, tamanoBloque - desp);
        System.arraycopy(bcaBytes, 0, bloqueDatos, desp, primeraParte);
        disco.escribirBloque(bloque, bloqueDatos);
        if (primeraParte < BCA.tamano) {
            byte[] bloqueSiguiente = disco.leerBloque(bloque + 1);
            System.arraycopy(bcaBytes, primeraParte, bloqueSiguiente, 0, BCA.tamano - primeraParte);
            disco.escribirBloque(bloque + 1, bloqueSiguiente);
        }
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
                bca.aperturas = 0;
                escribirBCA(bca);
                return bca;
            }
        }
        throw new IOException("No hay BCA libres");
    }

    // ----------------------- las 3 estrategias ------------------
    //    En las tres, bca.bloqueIndice guarda:
    //   la indexada  el bloque que lista los bloques de datos
    //   en la secuencial  el primer bloque del archivo (los demas van seguidos)
    //   en la lista (encadenada)  el primer bloque de la cadena

    // Copia datos[desde...] a un bloque completo (lo que sobre queda en ceros)
    private byte[] armarBloque(byte[] datos, int desde) {
        byte[] bloque = new byte[tamanoBloque];
        for (int j = 0; j < tamanoBloque; j++) {
            if (desde + j < datos.length) {
                bloque[j] = datos[desde + j];
            }
        }
        return bloque;
    }


    private void liberarContenidodelBCA(BCA bca) throws IOException {
        if (bca.bloqueIndice == -1) {
            return;
        }

        if (supBloques.estrategia == Bloques.esSecuencial) {
            int cantidad = (bca.tamano2 + tamanoBloque - 1) / tamanoBloque;
            for (int i = 0; i < cantidad; i++) {
                liberarBloque(bca.bloqueIndice + i);
            }

        } else if (supBloques.estrategia == Bloques.esLista) {
            int bloque = bca.bloqueIndice;
            while (bloque != 0) {                       // 0 = fin de la cadena

                byte[] contenido = disco.leerBloque(bloque);
                int siguiente = ByteBuffer.wrap(contenido).getInt();
                liberarBloque(bloque);
                bloque = siguiente;
            }

        } else {
            ByteBuffer b = ByteBuffer.wrap(disco.leerBloque(bca.bloqueIndice));
            for (int i = 0; i < tamanoBloque / 4; i++) {
                int bloqueDatos = b.getInt();
                if (bloqueDatos != 0) {
                    liberarBloque(bloqueDatos);
                }
            }
            liberarBloque(bca.bloqueIndice);
        }
        bca.bloqueIndice = -1;
    }

    

    public void escribirContenido(BCA bca, byte[] datos) throws IOException {
        liberarContenidodelBCA(bca);
        asignarContenido(bca, datos);
        escribirBCA(bca);
        guardarMetadatos();
    }

    public void guardarEdicion(BCA original, byte[] datos) throws IOException {
        BCA editado = BCA.fromBytes(original.toBytes());
        editado.bloqueIndice = -1;
        byte[] mapaAnterior = bitmap.toBytes(supBloques.bloquesBitmap * tamanoBloque);
        int libresAntes = supBloques.bloquesLibres;

        // El contenido anterior queda intacto mientras se escriben los bloques nuevos.
        try {
            asignarContenido(editado, datos);
            escribirBCA(editado);
        } catch (IOException error) {
            bitmap = MapeoBits.fromBytes(mapaAnterior, supBloques.totalBloques);
            supBloques.bloquesLibres = libresAntes;
            throw error;
        }

        liberarContenidodelBCA(original);
        guardarMetadatos();
    }

    private void asignarContenido(BCA bca, byte[] datos) throws IOException {
        if (datos.length == 0) {
            bca.tamano2 = 0;
        } else if (supBloques.estrategia == Bloques.esSecuencial) {
            escribirSecuencial(bca, datos);
        } else if (supBloques.estrategia == Bloques.esLista) {
            escribirLista(bca, datos);
        } else {
            escribirIndexado(bca, datos);
        }

        bca.fechaModificacion = System.currentTimeMillis();
    }

    private void escribirSecuencial(BCA bca, byte[] datos) throws IOException {
        int cantidad = (datos.length + tamanoBloque - 1) / tamanoBloque;
        int inicio = bitmap.buscarLibres(cantidad);
        if (inicio == -1) {
            throw new IOException("No hay " + cantidad + " bloques libres seguidos");
        }

        for (int i = 0; i < cantidad; i++) {
            ocuparBloque(inicio + i);
            disco.escribirBloque(inicio + i, armarBloque(datos, i * tamanoBloque));
        }
        bca.bloqueIndice = inicio;
        bca.tamano2 = datos.length;
    }

    private void escribirLista(BCA bca, byte[] datos) throws IOException {
        int capacidad = tamanoBloque - 4;       // los primeros 4 bytes son el "siguiente"
        int cantidad = (datos.length + capacidad - 1) / capacidad;
        if (cantidad > supBloques.bloquesLibres) {
            throw new IOException("No hay espacio suficiente");
        }

        int[] bloques = new int[cantidad];
        for (int i = 0; i < cantidad; i++) {
            bloques[i] = reservarBloque();
        }

        for (int i = 0; i < cantidad; i++) {
            int siguiente = 0;                  // 0 = ultimo bloque
            if (i < cantidad - 1) {
                siguiente = bloques[i + 1];
            }

            byte[] bloque = new byte[tamanoBloque];
            ByteBuffer.wrap(bloque).putInt(siguiente);
            for (int j = 0; j < capacidad; j++) {
                int pos = i * capacidad + j;
                if (pos < datos.length) {
                    bloque[4 + j] = datos[pos];
                }
            }
            disco.escribirBloque(bloques[i], bloque);
        }
        bca.bloqueIndice = bloques[0];
        bca.tamano2 = datos.length;
    }

    private void escribirIndexado(BCA bca, byte[] datos) throws IOException {
        int cantidad = (datos.length + tamanoBloque - 1) / tamanoBloque;
        if (cantidad > tamanoBloque / 4) {
            throw new IOException("Archivo demasiado grande para estrategia indexada");
        }
        if (cantidad + 1 > supBloques.bloquesLibres) {
            throw new IOException("No hay espacio suficiente");
        }

        int bloqueIndice = reservarBloque();
        ByteBuffer b = ByteBuffer.allocate(tamanoBloque);

        for (int i = 0; i < cantidad; i++) {
            int bloqueDatos = reservarBloque();
            b.putInt(bloqueDatos);
            disco.escribirBloque(bloqueDatos, armarBloque(datos, i * tamanoBloque));
        }
        disco.escribirBloque(bloqueIndice, b.array());
        bca.bloqueIndice = bloqueIndice;
        bca.tamano2 = datos.length;
    }

    
    // Numeros de bloque que usa el BCA (en indexada el primero es el bloque indice)
    public List<Integer> bloquesDelBCA(BCA bca) throws IOException {
        List<Integer> lista = new ArrayList<>();
        if (bca.bloqueIndice == -1) {
            return lista;
        }

        if (supBloques.estrategia == Bloques.esSecuencial) {
            int cantidad = (bca.tamano2 + tamanoBloque - 1) / tamanoBloque;
            for (int i = 0; i < cantidad; i++) {
                lista.add(bca.bloqueIndice + i);
            }

        } else if (supBloques.estrategia == Bloques.esLista) {
            int bloque = bca.bloqueIndice;
            while (bloque != 0) {
                lista.add(bloque);
                bloque = ByteBuffer.wrap(disco.leerBloque(bloque)).getInt();
            }

        } else {
            lista.add(bca.bloqueIndice);
            ByteBuffer b = ByteBuffer.wrap(disco.leerBloque(bca.bloqueIndice));
            for (int i = 0; i < tamanoBloque / 4; i++) {
                int bloqueDatos = b.getInt();
                if (bloqueDatos != 0) {
                    lista.add(bloqueDatos);
                }
            }
        }
        return lista;
    }

    public byte[] leerContenidodelBCA(BCA bca) throws IOException {
        byte[] datos = new byte[bca.tamano2];
        if (bca.bloqueIndice == -1) {
            return datos;
        }

        if (supBloques.estrategia == Bloques.esSecuencial) {
            int cantidad = (bca.tamano2 + tamanoBloque - 1) / tamanoBloque;
            for (int i = 0; i < cantidad; i++) {
                byte[] bloque = disco.leerBloque(bca.bloqueIndice + i);
                for (int j = 0; j < tamanoBloque; j++) {
                    int pos = i * tamanoBloque + j;
                    if (pos < bca.tamano2) {
                        datos[pos] = bloque[j];
                    }
                }
            }

        } else if (supBloques.estrategia == Bloques.esLista) {
            int capacidad = tamanoBloque - 4;
            int bloque = bca.bloqueIndice;
            int copiados = 0;
            while (bloque != 0 && copiados < bca.tamano2) {
                byte[] contenido = disco.leerBloque(bloque);
                int siguiente = ByteBuffer.wrap(contenido).getInt();
                for (int j = 0; j < capacidad && copiados < bca.tamano2; j++) {
                    datos[copiados] = contenido[4 + j];
                    copiados++;
                }
                bloque = siguiente;
            }

        } else {
            ByteBuffer b = ByteBuffer.wrap(disco.leerBloque(bca.bloqueIndice));
            int cantidad = (bca.tamano2 + tamanoBloque - 1) / tamanoBloque;
            for (int i = 0; i < cantidad; i++) {
                byte[] bloque = disco.leerBloque(b.getInt());
                for (int j = 0; j < tamanoBloque; j++) {
                    int pos = i * tamanoBloque + j;
                    if (pos < bca.tamano2) {
                        datos[pos] = bloque[j];
                    }
                }
            }
        }
        return datos;
    }

    // ----------------------- SECCION DE DIRECTORIOS ------------------------

    public List<Directorios> listarDirectorios(BCA dir) throws IOException {
        ByteBuffer b = ByteBuffer.wrap(leerContenidodelBCA(dir));
        List<Directorios> lista = new ArrayList<>();
        int cantidad = dir.tamano2 / tamEntrada;

        for (int i = 0; i < cantidad; i++) {
            int id = b.getInt();
            byte[] nombreBytes = new byte[BCA.largoNombre];
            b.get(nombreBytes);
            String nombre = Texto.aTexto(nombreBytes);
            Directorios entrada = new Directorios(id, nombre);
            lista.add(entrada);
        }
        return lista;
    }

    public void guardarDirectorios(BCA dir, List<Directorios> lista) throws IOException {
        ByteBuffer b = ByteBuffer.allocate(lista.size() * tamEntrada);
        for (Directorios entrada : lista) {
            b.putInt(entrada.id);
            byte[] nombreBytes = Texto.aBytes(entrada.nombre, BCA.largoNombre);
            b.put(nombreBytes);
        }
        escribirContenido(dir, b.array());
    }

    public void agregarDirectorio(BCA dir, int idHijo, String nombre) throws IOException {
        List<Directorios> lista = listarDirectorios(dir);
        for (Directorios entrada : lista) {
            if (entrada.nombre.equals(nombre)) {
                throw new IOException("Nombre de directorio ya existe");
            }
        }
        Directorios nuevaEntrada = new Directorios(idHijo, nombre);
        lista.add(nuevaEntrada);
        guardarDirectorios(dir, lista);
    }

    public int buscarDirectorio(BCA dir, String nombre) throws IOException {
        for (Directorios entrada : listarDirectorios(dir)) {
            if (entrada.nombre.equals(nombre)) {
                return entrada.id;
            }
        }
        return -1;
    }

    public int crearDirectorio(String nombre, int idPadre, int propietario, int grupo, int permDueno, int permGrupo) throws IOException {
        BCA nuevo = crearBCA(BCA.directorio, nombre, propietario, grupo, permDueno, permGrupo);
        agregarDirectorio(nuevo, nuevo.id, ".");
        agregarDirectorio(nuevo, idPadre, "..");

        BCA padre = leerBCA(idPadre);
        agregarDirectorio(padre, nuevo.id, nombre);
        return nuevo.id;
    }

    public void crearArchivo(String nombre, BCA padre, int propietario, int grupo,
                             int permDueno, int permGrupo) throws IOException {
        if (buscarDirectorio(padre, nombre) != -1) {
            throw new IOException("Ya existe: " + nombre);
        }

        BCA archivo = crearBCA(BCA.archivo, nombre, propietario, grupo, permDueno, permGrupo);
        try {
            agregarDirectorio(padre, archivo.id, nombre);
        } catch (IOException error) {
            try {
                archivo.tipo = BCA.desocupado;
                escribirBCA(archivo);
            } catch (IOException errorAlLiberar) {
                error.addSuppressed(errorAlLiberar);
            }
            throw error;
        }
    }

    public void borrarEntrada(BCA padre, Directorios referencia)
            throws IOException {
        BCA entrada = leerBCA(referencia.id);

        if (entrada.tipo == BCA.directorio) {
            for (Directorios hijo : listarDirectorios(entrada)) {
                if (!hijo.nombre.equals(".") && !hijo.nombre.equals("..")) {
                    borrarEntrada(leerBCA(entrada.id), hijo);
                }
            }
        }

        quitarEntrada(padre, referencia.nombre);
        liberarEntrada(leerBCA(entrada.id));
    }

    public void moverEntrada(BCA entrada, BCA padreOrigen, String nombreOrigen,
                             BCA padreDestino, String nombreDestino) throws IOException {
        if (padreOrigen.id == padreDestino.id) {
            List<Directorios> entradas = listarDirectorios(padreOrigen);
            for (Directorios referencia : entradas) {
                if (referencia.nombre.equals(nombreOrigen)) {
                    referencia.nombre = nombreDestino;
                    break;
                }
            }
            guardarDirectorios(padreOrigen, entradas);
        } else {
            moverEntreDirectorios(entrada, padreOrigen, nombreOrigen, padreDestino, nombreDestino);
        }

        entrada = leerBCA(entrada.id);
        entrada.nombre = nombreDestino;
        entrada.fechaModificacion = System.currentTimeMillis();
        escribirBCA(entrada);
    }

    private void moverEntreDirectorios(BCA entrada, BCA padreOrigen, String nombreOrigen,
                                         BCA padreDestino, String nombreDestino)
            throws IOException {
        agregarDirectorio(padreDestino, entrada.id, nombreDestino);
        boolean cambioPadre = false;
        try {
            if (entrada.tipo == BCA.directorio) {
                cambiarPadre(entrada, padreDestino.id);
                cambioPadre = true;
            }
            quitarEntrada(padreOrigen, nombreOrigen);
        } catch (IOException error) {
            try {
                if (cambioPadre) {
                    cambiarPadre(leerBCA(entrada.id), padreOrigen.id);
                }
            } catch (IOException errorAlRestaurar) {
                error.addSuppressed(errorAlRestaurar);
            }

            try {
                quitarEntrada(leerBCA(padreDestino.id), nombreDestino);
            } catch (IOException errorAlRestaurar) {
                error.addSuppressed(errorAlRestaurar);
            }
            throw error;
        }
    }

    private void cambiarPadre(BCA directorio, int nuevoPadre) throws IOException {
        List<Directorios> entradas = listarDirectorios(directorio);
        for (Directorios entrada : entradas) {
            if (entrada.nombre.equals("..")) {
                entrada.id = nuevoPadre;
                guardarDirectorios(directorio, entradas);
                return;
            }
        }
        throw new IOException("El directorio no tiene entrada para su padre.");
    }

    private void quitarEntrada(BCA padre, String nombre) throws IOException {
        List<Directorios> entradas = listarDirectorios(padre);
        if (!entradas.removeIf(entrada -> entrada.nombre.equals(nombre))) {
            throw new IOException("No existe: " + nombre);
        }
        guardarDirectorios(padre, entradas);
    }

    public void liberarEntrada(BCA entrada) throws IOException {
        escribirContenido(entrada, new byte[0]);
        entrada.tipo = BCA.desocupado;
        entrada.abierto = false;
        entrada.aperturas = 0;
        escribirBCA(entrada);
    }

    // ----------------------- RUTAS ------------------------

    public int resolverRuta(String ruta, int idDireccionActual) throws IOException {
        int actual = idDireccionActual;
        if (ruta.startsWith("/")) {
            actual = 0; // raiz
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

    
    // ----------------------- por si las moscas ------------------------
    public Bloques getSupBloques() {
        return supBloques;
    }

    public DiscoVirtual getDisco() {
        return disco;
    }

    public MapeoBits getBitmap() {
        return bitmap;
    }

    public void cerrar() throws IOException {
        limpiarAperturas();
        guardarMetadatos();
        disco.cerrar();
    }
}
