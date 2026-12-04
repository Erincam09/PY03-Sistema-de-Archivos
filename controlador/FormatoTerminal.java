package controlador;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import modelo.almacenamiento.Bloques;
import modelo.fs.BCA;
import modelo.fs.SistemaArchivos;

final class FormatoTerminal {
    private enum Paso { RUTA, CAPACIDAD, OTRA_CAPACIDAD, BLOQUE, OTRO_BLOQUE, BCA, OTROS_BCA, ESTRATEGIA, VOLUMEN, CLAVE }

    private Paso paso = Paso.RUTA;
    private Path ruta;
    private int capacidad;
    private int bloque;
    private int cantidadBCA;
    private int estrategia;
    private String volumen;

    record Configuracion(Path ruta, int capacidad, int bloque, int cantidadBCA,
                         int estrategia, String volumen) {
    }

    String pregunta() {
        return switch (paso) {
            case RUTA -> "Ruta del nuevo disco (.fs)";
            case CAPACIDAD -> "Capacidad";
            case OTRA_CAPACIDAD -> "Capacidad personalizada en bytes";
            case BLOQUE -> "Tamaño de bloque";
            case OTRO_BLOQUE -> "Tamaño de bloque personalizado en bytes (mínimo 128)";
            case BCA -> "Cantidad de BCA";
            case OTROS_BCA -> "Cantidad personalizada de BCA (16 a 1024)";
            case ESTRATEGIA -> "Asignación";
            case VOLUMEN -> "Nombre del volumen";
            case CLAVE -> "Pulsa Enter para introducir la contraseña de root.";
        };
    }

    List<String> opciones() {
        return switch (paso) {
            case CAPACIDAD -> List.of("1 MiB", "5 MiB", "10 MiB", "Otra capacidad");
            case BLOQUE -> List.of("512 bytes", "1024 bytes", "2048 bytes", "Otro tamaño");
            case BCA -> List.of("64", "128", "256", "Otra cantidad");
            case ESTRATEGIA -> List.of("Secuencial", "Lista", "Indexada");
            default -> List.of();
        };
    }

    int predeterminada() {
        return paso == Paso.ESTRATEGIA ? 3 : 1;
    }

    void aceptar(String entrada) throws IOException {
        switch (paso) {
            case RUTA -> {
                if (entrada.isBlank()) {
                    throw new IOException("Escribe la ruta del disco.");
                }
                Path candidata = Path.of(entrada.toLowerCase(java.util.Locale.ROOT).endsWith(".fs")
                        ? entrada : entrada + ".fs").toAbsolutePath();
                if (Files.exists(candidata, java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
                    throw new IOException("Ya existe un archivo con esa ruta.");
                }
                if (!Files.isDirectory(candidata.getParent()) || !Files.isWritable(candidata.getParent())) {
                    throw new IOException("La carpeta debe existir y permitir escritura.");
                }
                ruta = candidata;
                paso = Paso.CAPACIDAD;
            }
            case CAPACIDAD -> {
                int opcion = opcion(entrada);
                if (opcion == 4) {
                    paso = Paso.OTRA_CAPACIDAD;
                } else {
                    int[] capacidades = {1, 5, 10};
                    aceptarCapacidad(capacidades[opcion - 1] * 1_048_576);
                }
            }
            case OTRA_CAPACIDAD -> aceptarCapacidad(numero(entrada, "capacidad"));
            case BLOQUE -> {
                int opcion = opcion(entrada);
                if (opcion == 4) {
                    paso = Paso.OTRO_BLOQUE;
                } else {
                    aceptarBloque(512 << (opcion - 1));
                }
            }
            case OTRO_BLOQUE -> aceptarBloque(numero(entrada, "tamaño de bloque"));
            case BCA -> {
                int opcion = opcion(entrada);
                if (opcion == 4) {
                    paso = Paso.OTROS_BCA;
                } else {
                    aceptarCantidadBCA(64 << (opcion - 1));
                }
            }
            case OTROS_BCA -> aceptarCantidadBCA(numero(entrada, "cantidad de BCA"));
            case ESTRATEGIA -> {
                estrategia = opcion(entrada);
                paso = Paso.VOLUMEN;
            }
            case VOLUMEN -> {
                if (entrada.isBlank() || entrada.getBytes().length > Bloques.largoNombre) {
                    throw new IOException("El nombre debe ocupar entre 1 y " + Bloques.largoNombre + " bytes.");
                }
                volumen = entrada;
                paso = Paso.CLAVE;
            }
            case CLAVE -> {
                if (!entrada.isEmpty()) {
                    throw new IOException("Pulsa Enter. La contraseña se pide en un campo oculto.");
                }
            }
        }
    }

    boolean pideClave() {
        return paso == Paso.CLAVE;
    }

    Configuracion configuracion() {
        return new Configuracion(ruta, capacidad, bloque, cantidadBCA, estrategia, volumen);
    }

    private void aceptarCapacidad(int elegida) throws IOException {
        SistemaArchivos.validarCapacidad(elegida, BCA.tamano, 16);
        capacidad = elegida;
        paso = Paso.BLOQUE;
    }

    private void aceptarBloque(int elegido) throws IOException {
        SistemaArchivos.validarCapacidad(capacidad, elegido, 16);
        bloque = elegido;
        paso = Paso.BCA;
    }

    private void aceptarCantidadBCA(int elegida) throws IOException {
        if (elegida < 16 || elegida > 1024) {
            throw new IOException("La cantidad de BCA debe estar entre 16 y 1024.");
        }
        SistemaArchivos.validarCapacidad(capacidad, bloque, elegida);
        cantidadBCA = elegida;
        paso = Paso.ESTRATEGIA;
    }

    private int opcion(String entrada) throws IOException {
        int maxima = opciones().size();
        int elegida = entrada.isEmpty() ? predeterminada() : numero(entrada, "opción");
        if (elegida < 1 || elegida > maxima) {
            throw new IOException("Elige una opción del 1 al " + maxima + ".");
        }
        return elegida;
    }

    private int numero(String entrada, String campo) throws IOException {
        try {
            return Integer.parseInt(entrada);
        } catch (NumberFormatException error) {
            throw new IOException("Escribe un número entero válido para " + campo + ".");
        }
    }
}
