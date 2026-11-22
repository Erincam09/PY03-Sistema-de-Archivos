import controlador.controladorConsola;
import vista.VentanaConsola;

import javax.swing.SwingUtilities;

public class Main {

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            controladorConsola controlador = new controladorConsola();
            VentanaConsola ventana = new VentanaConsola(controlador);
            ventana.setVisible(true);
        });
    }
}