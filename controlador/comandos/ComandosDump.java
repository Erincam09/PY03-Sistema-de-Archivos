package controlador.comandos;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.time.Instant;
import java.util.List;

import modelo.almacenamiento.Bloques;
import modelo.fs.BCA;
import modelo.fs.Directorios;
import modelo.fs.SistemaArchivos;
import modelo.seguridad.Sesion;
import utils.Texto;

public class ComandosDump {

    private static final String USO = "Uso: dump mbr | sb | bitmap | bloque <N> | bca <N>";

    private final SistemaArchivos fs;

    public ComandosDump(SistemaArchivos fs) {
        this.fs = fs;
    }

    public String dump(Sesion sesion, String[] partes) throws IOException {
        if (sesion.usuario.id != 0) {
            throw new IOException("Permiso denegado: solo root puede usar dump");
        }
        if (partes.length < 2) {
            throw new IOException(USO);
        }

        String que = partes[1];
        if (partes.length == 2 && que.equals("mbr")) {
            return mbr();
        }
        if (partes.length == 2 && que.equals("sb")) {
            return superbloque();
        }
        if (partes.length == 2 && que.equals("bitmap")) {
            return bitmap();
        }
        if (partes.length == 3 && que.equals("bloque")) {
            return bloque(numero(partes[2]));
        }
        if (partes.length == 3 && que.equals("bca")) {
            return bca(numero(partes[2]));
        }
        throw new IOException(USO);
    }

    // ----------------------- mbr y superbloque (se leen del disco) -----------------------

    private String mbr() throws IOException {
        byte[] bloque = fs.getDisco().leerBloque(0);
        ByteBuffer b = ByteBuffer.wrap(bloque);
        short firma = b.getShort();
        int tamanoBloque = b.getInt();
        int totalBloques = b.getInt();
        int bloqueSuper = b.getInt();
        byte[] nombre = new byte[Bloques.largoNombre];
        b.get(nombre);

        return "MBR (bloque 0)"
                + "\nFirma: 0x" + String.format("%04X", firma & 0xFFFF)
                + "\nTamaño de bloque: " + tamanoBloque
                + "\nTotal de bloques: " + totalBloques
                + "\nBloque del superbloque: " + bloqueSuper
                + "\nVolumen: " + Texto.aTexto(nombre)
                + "\n\n" + hexadecimal(bloque, 48);
    }

    private String superbloque() throws IOException {
        Bloques s = Bloques.fromBytes(fs.getDisco().leerBloque(1));
        return "Superbloque (bloque 1)"
                + "\nVolumen: " + s.nombreVolumen
                + "\nEstrategia: " + Bloques.nombreEstrategia(s.estrategia)
                + "\nCreación: " + Instant.ofEpochMilli(s.fechaCreacion)
                + "\nTamaño de bloque: " + s.tamanoBloque
                + "\nTotal de bloques: " + s.totalBloques
                + "\nBloques libres: " + s.bloquesLibres
                + "\nMapa de bits: bloque " + s.inicioBitmap + " (" + s.bloquesBitmap + " bloques)"
                + "\nTabla de BCA: bloque " + s.inicioFCB + " (" + s.bloquesFCB + " bloques, "
                + s.totalFCB + " BCA)"
                + "\nInicio de datos: bloque " + s.inicioDatos;
    }

    // ----------------------- bitmap -----------------------

    private String bitmap() {
        int total = fs.getSupBloques().totalBloques;
        int libres = fs.getBitmap().contarLibres();
        return "Mapa de bits (1 = ocupado, 0 = libre)"
                + "\nBloques libres: " + libres + " de " + total
                + "\n" + fs.getBitmap().comoTexto();
    }

    // ----------------------- bloque -----------------------

    private String bloque(int numero) throws IOException {
        Bloques s = fs.getSupBloques();
        if (numero < 0 || numero >= s.totalBloques) {
            throw new IOException("Bloque fuera de rango (0 a " + (s.totalBloques - 1) + ")");
        }

        String zona = "datos";
        if (numero == 0) {
            zona = "MBR";
        } else if (numero == 1) {
            zona = "superbloque";
        } else if (numero < s.inicioFCB) {
            zona = "mapa de bits";
        } else if (numero < s.inicioDatos) {
            zona = "tabla de BCA";
        }

        String estado = fs.getBitmap().estaOcupado(numero) ? "ocupado" : "libre";
        byte[] datos = fs.getDisco().leerBloque(numero);
        return "Bloque " + numero + " (" + zona + ", " + estado + ", " + datos.length + " bytes)\n\n"
                + hexadecimal(datos, datos.length);
    }

    // ----------------------- bca -----------------------

    private String bca(int id) throws IOException {
        Bloques s = fs.getSupBloques();
        if (id < 0 || id >= s.totalFCB) {
            throw new IOException("BCA fuera de rango (0 a " + (s.totalFCB - 1) + ")");
        }

        BCA entrada = fs.leerBCA(id);
        int posicion = id * BCA.tamano;
        String texto = "BCA " + id + " (bloque " + (s.inicioFCB + posicion / s.tamanoBloque)
                + ", desplazamiento " + (posicion % s.tamanoBloque) + ")";
        if (entrada.tipo == BCA.desocupado) {
            return texto + "\nTipo: desocupado";
        }

        String tipo = "archivo";
        if (entrada.tipo == BCA.directorio) {
            tipo = "directorio";
        } else if (entrada.tipo == BCA.enlace) {
            tipo = "enlace";
        }

        texto += "\nTipo: " + tipo
                + "\nNombre: " + entrada.nombre
                + "\nPropietario (ID): " + entrada.propietario
                + "\nGrupo (ID): " + entrada.grupo
                + "\nPermisos de dueño y grupo: " + entrada.permDueno + entrada.permGrupo
                + "\nCreación: " + Instant.ofEpochMilli(entrada.fechaCreacion)
                + "\nModificación: " + Instant.ofEpochMilli(entrada.fechaModificacion)
                + "\nTamaño: " + entrada.tamano2 + " bytes"
                + "\nBloque índice / primer bloque: " + entrada.bloqueIndice
                + "\nAbierto: " + entrada.abierto + " (aperturas: " + entrada.aperturas + ")";

        List<Integer> bloques = fs.bloquesDelBCA(entrada);
        texto += "\nBloques usados (" + bloques.size() + "): " + bloques;

        if (entrada.tipo == BCA.directorio) {
            texto += "\nEntradas del directorio:";
            for (Directorios e : fs.listarDirectorios(entrada)) {
                texto += "\n  " + e.nombre + " -> BCA " + e.id;
            }
        }
        return texto;
    }

    // ----------------------- utilidades -----------------------

    private int numero(String texto) throws IOException {
        try {
            return Integer.parseInt(texto);
        } catch (NumberFormatException error) {
            throw new IOException("Número inválido: " + texto);
        }
    }

    // 16 bytes por fila: desplazamiento, hexadecimal y ASCII
    private String hexadecimal(byte[] datos, int largo) {
        StringBuilder texto = new StringBuilder();
        for (int i = 0; i < largo; i += 16) {
            StringBuilder ascii = new StringBuilder();
            texto.append(String.format("%06X  ", i));
            for (int j = 0; j < 16; j++) {
                if (i + j < largo) {
                    int valor = datos[i + j] & 0xFF;
                    texto.append(String.format("%02X ", valor));
                    if (valor >= 32 && valor < 127) {
                        ascii.append((char) valor);
                    } else {
                        ascii.append('.');
                    }
                } else {
                    texto.append("   ");
                }
            }
            texto.append(" |").append(ascii).append("|\n");
        }
        return texto.toString().stripTrailing();
    }
}
