import controlador.ControladorConsola;
import modelo.almacenamiento.Bloques;
import modelo.fs.SistemaArchivos;
import modelo.seguridad.Sesion;
import modelo.seguridad.TablaUsuarios;
import vista.VentanaConsola;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;

public class myFileSystem {

    public static void main(String[] args) throws IOException {
        if (args.length > 1) {
            System.out.println("Uso: java -cp out myFileSystem [ruta.fs | --prueba]");
            return;
        }

        boolean prueba = args.length == 1 && args[0].equals("--prueba");
        ControladorConsola controlador = prueba ? crearPrueba() : new ControladorConsola();
        SwingUtilities.invokeLater(() -> {
            VentanaConsola ventana = new VentanaConsola(controlador);
            ventana.setVisible(true);
            if (args.length == 1 && !prueba) {
                try {
                    controlador.abrir(Path.of(args[0]), ventana::pedirDato);
                } catch (IOException | IllegalArgumentException error) {
                    JOptionPane.showMessageDialog(ventana, error.getMessage(),
                            "Error al abrir el disco", JOptionPane.ERROR_MESSAGE);
                }
            }
        });
    }

    private static ControladorConsola crearPrueba() throws IOException {
        Path carpeta = Files.createTempDirectory("py03-");
        Path ruta = carpeta.resolve("prueba.fs");
        carpeta.toFile().deleteOnExit();
        ruta.toFile().deleteOnExit();

        SistemaArchivos fs = new SistemaArchivos();
        fs.format(ruta.toString(), 1_048_576, 512, 64, Bloques.esIndice, "Prueba");
        TablaUsuarios usuarios = new TablaUsuarios(fs);
        usuarios.iniciar(UUID.randomUUID().toString());
        Sesion sesion = new Sesion(usuarios.buscarUsuario("root"));

        fs.crearArchivo("ejemplo.txt", fs.leerBCA(sesion.idDirActual), 0, 0, 6, 4);
        int idEjemplo = fs.resolverRuta("ejemplo.txt", sesion.idDirActual);
        fs.escribirContenido(fs.leerBCA(idEjemplo),
                "Hola desde el disco virtual.".getBytes(StandardCharsets.UTF_8));

        return new ControladorConsola(fs, usuarios, sesion);
    }
}
