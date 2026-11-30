package utils;

public class Texto {

    // Convierte un texto a un arreglo de largo fijo (rellena con ceros)
    public static byte[] aBytes(String texto, int largo) {
        byte[] resultado = new byte[largo];
        byte[] origen = texto.getBytes();
        for (int i = 0; i < origen.length && i < largo; i++) {
            resultado[i] = origen[i];
        }
        return resultado;
    }

    // Convierte de vuelta quitando los ceros de relleno
    public static String aTexto(byte[] bytes) {
        return new String(bytes).trim();
    }
}