import controlador.ControladorConsola;
import vista.VentanaConsola;

import javax.swing.SwingUtilities;

public class Main {

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            ControladorConsola controlador = new ControladorConsola();
            VentanaConsola ventana = new VentanaConsola(controlador);
            ventana.setVisible(true);
        });
    }
}