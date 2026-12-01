package modelo.almacenamiento;

import java.util.BitSet;

public class MapeoBits {

    private BitSet bits;
    private int total;

    public MapeoBits(int totalBloques) {
        this.total = totalBloques;
        this.bits = new BitSet(totalBloques);
    }

    public void ocupar(int bloque)  { 
        bits.set(bloque); 
    }
    public void liberar(int bloque) { 
        bits.clear(bloque); 
    }
    public boolean estaOcupado(int bloque) { 
        return bits.get(bloque); 
    }

    // Devuelve el primer bloque libre, o -1 si no hay
    public int buscarLibre() {
        int libre = bits.nextClearBit(0);
        if(libre < total) {
            return libre;
        }
        return -1;
    }

    public int contarLibres() { 
        return total - bits.cardinality(); 
    }

    // Convierte a bytes con el tamano exacto que ocupa en disco
    public byte[] toBytes(int tamanoBytes) {
        byte[] resultado = new byte[tamanoBytes];
        byte[] actuales = bits.toByteArray();
        for (int i = 0; i < actuales.length; i++) { // copia bytes que existen
            resultado[i] = actuales[i];
        }
        return resultado;
    }

    public static MapeoBits fromBytes(byte[] datos, int totalBloques) {
        MapeoBits bm = new MapeoBits(totalBloques);
        bm.bits = BitSet.valueOf(datos);
        return bm;
    }

    // Para depurar: muestra 0 y 1
    public String comoTexto() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < total; i++) {
            sb.append(bits.get(i) ? '1' : '0');
        }
        return sb.toString();
    }

    // Busca "cantidad" bloques libres seguidos, devuelve el primero o -1
    public int buscarLibres(int cantidad) {
        int inicio = bits.nextClearBit(0);
        while (inicio + cantidad <= total) {
            int ocupado = bits.nextSetBit(inicio);   // proximo bloque ocupado
            if (ocupado == -1 || ocupado >= inicio + cantidad) {
                return inicio;                       // cabe antes del ocupado
            }
            inicio = bits.nextClearBit(ocupado);     // salta al siguiente hueco
        }
        return -1;
    }
}