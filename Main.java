import controlador.ControladorConsola;
import modelo.almacenamiento.Bloques;
import modelo.fs.SistemaArchivos;
import modelo.seguridad.Sesion;
import modelo.seguridad.TablaUsuarios;
import vista.VentanaConsola;

import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import javax.swing.SwingUtilities;

public class Main {

    public static void main(String[] args) throws IOException {
        if (args.length != 1 || !args[0].equals("--prueba")) {
            System.out.println("Para abrir la consola de prueba: java -cp out Main --prueba");
            return;
        }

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

        SwingUtilities.invokeLater(() -> {
            ControladorConsola controlador = new ControladorConsola(fs, sesion);
            VentanaConsola ventana = new VentanaConsola(controlador);
            ventana.addWindowListener(new WindowAdapter() {
                @Override
                public void windowClosing(WindowEvent evento) {
                    try {
                        fs.cerrar();
                    } catch (IOException error) {
                        System.err.println("Error al cerrar el disco de prueba: " + error.getMessage());
                    }
                }
            });
            ventana.setVisible(true);
        });
    }
}
